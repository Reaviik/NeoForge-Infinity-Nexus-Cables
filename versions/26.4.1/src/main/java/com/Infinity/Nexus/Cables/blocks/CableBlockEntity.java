package com.Infinity.Nexus.Cables.blocks;

import com.Infinity.Nexus.Cables.components.CableTier;
import com.Infinity.Nexus.Cables.components.CableType;
import com.Infinity.Nexus.Cables.components.FaceConfig;
import com.Infinity.Nexus.Cables.components.FacadeData;
import com.Infinity.Nexus.Cables.config.CableConfig;
import com.Infinity.Nexus.Cables.network.CableNetwork;
import com.Infinity.Nexus.Cables.network.CableNetworkTransfer;
import com.Infinity.Nexus.Cables.network.RedstoneNetworkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

public class CableBlockEntity extends BlockEntity {
    private static final String FACE_CONFIG_PREFIX = "face_";
    private static final String FACADE_PREFIX = "facade_";
    private static final int RECONNECT_RETRY_TICKS = 20;
    private static final int RECONNECT_RETRY_MAX_TICKS = 200;

    private final CableType cableType;
    private final CableTier cableTier;
    private final Map<Direction, FaceConfig> faceConfigs = new EnumMap<>(Direction.class);
    private final Map<Direction, EnumMap<CableType, Integer>> roundRobinCursors = new EnumMap<>(Direction.class);
    private final Map<Direction, EnumMap<CableType, SleepState>> transferSleep = new EnumMap<>(Direction.class);
    private final Map<Direction, Integer> redstoneFaceOutput = new EnumMap<>(Direction.class);
    private final Map<Direction, RedstoneFaceState> redstoneStates = new EnumMap<>(Direction.class);
    private final BlockState[] facades = new BlockState[6];
    private final EnumSet<Direction> reconnectFaces = EnumSet.noneOf(Direction.class);
    private final long[] reconnectAt = new long[6];
    private final int[] reconnectFailures = new int[6];

    private CableNetwork cachedNetwork;
    private long cachedNetworkVersion = -1L;
    private final Map<CableType, Integer> transferTimers = new EnumMap<>(CableType.class);
    private int redstoneTimer = 0;
    private long extractPulseRefresh;
    private boolean connectionsDirty = true;
    private long neighborFingerprint = -1L;
    private boolean transferExtract = false;
    private int forcedConnections = 0;
    private int disabledConnections = 0;

    public CableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CABLE.get(), pos, state);

        if (state.getBlock() instanceof CableBlock block) {
            this.cableType = block.getCableType();
            this.cableTier = block.getCableTier();
        } else {
            this.cableType = CableType.ITEM;
            this.cableTier = CableTier.T1;
        }
    }

    public CableType getCableType() {
        return cableType;
    }

    public CableTier getCableTier() {
        return cableTier;
    }

    public @Nullable BlockState getFacade(Direction face) {
        return facades[face.ordinal()];
    }

    public boolean hasFacade() {
        for (BlockState facade : facades) {
            if (facade != null) {
                return true;
            }
        }
        return false;
    }

    public List<BlockState> coveredFaces() {
        List<BlockState> covered = new ArrayList<>(6);
        for (BlockState facade : facades) {
            if (facade != null) {
                covered.add(facade);
            }
        }
        return covered;
    }

    public void setFacadeAll(@Nullable BlockState facade) {
        Arrays.fill(facades, facade);
        onFacadesChanged();
    }

    private void normalizeFacades() {
        BlockState facade = null;
        for (BlockState state : facades) {
            if (state != null) {
                facade = state;
                break;
            }
        }
        Arrays.fill(facades, facade);
    }

    public boolean isFullFacade() {
        BlockState first = facades[0];
        if (first == null) {
            return false;
        }
        for (int i = 1; i < facades.length; i++) {
            if (!first.equals(facades[i])) {
                return false;
            }
        }
        return true;
    }

    private void onFacadesChanged() {
        setChanged();
        refreshModelData();
    }

    private void refreshModelData() {
        requestModelDataUpdate();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public ModelData getModelData() {
        return hasFacade() ? ModelData.of(CableModelData.FACADES, FacadeData.from(facades)) : ModelData.EMPTY;
    }

    @Override
    public void onDataPacket(Connection net, ValueInput input) {
        loadWithComponents(input);
        refreshModelData();
    }

    @Override
    public void handleUpdateTag(ValueInput input) {
        loadWithComponents(input);
        refreshModelData();
    }

    private static int connectionBit(Direction direction) {
        return 1 << direction.ordinal();
    }

    public boolean isManuallyForced(Direction face) {
        return (forcedConnections & connectionBit(face)) != 0;
    }

    public boolean isManuallyDisabled(Direction face) {
        return (disabledConnections & connectionBit(face)) != 0;
    }

    public void forceConnection(Direction face) {
        forcedConnections |= connectionBit(face);
        disabledConnections &= ~connectionBit(face);
        transferSleep.remove(face);
        cancelReconnect(face);
        setChanged();
        markTopologyChanged();
    }

    public void disableConnection(Direction face) {
        disabledConnections |= connectionBit(face);
        forcedConnections &= ~connectionBit(face);
        transferSleep.remove(face);
        cancelReconnect(face);
        setChanged();
        markTopologyChanged();
    }

    public void enableConnection(Direction face) {
        disabledConnections &= ~connectionBit(face);
        transferSleep.remove(face);
        cancelReconnect(face);
        setChanged();
        markTopologyChanged();
    }

    private void markTopologyChanged() {
        if (level != null) {
            CableNetwork.markTopologyChanged(level);
        }
    }

    public void serverTick() {
        if (!(level instanceof ServerLevel serverLevel)) return;

        if (connectionsDirty) {
            connectionsDirty = false;
            neighborFingerprint = computeNeighborFingerprint();
            CableBlock.updateConnections(serverLevel, getBlockPos(), getBlockState());
        }

        tickReconnects(serverLevel);

        if (hasRedstoneChannel()) {
            tickRedstonePulses(serverLevel);

            long now = serverLevel.getGameTime();
            if (extractPulseRefresh != 0 && now >= extractPulseRefresh) {
                extractPulseRefresh = 0;
                RedstoneNetworkManager.getRedstoneSignal(serverLevel, getBlockPos());
            } else if (++redstoneTimer >= CableConfig.ticks(cableType, CableType.REDSTONE, cableTier)) {
                redstoneTimer = 0;
                RedstoneNetworkManager.getRedstoneSignal(serverLevel, getBlockPos());
            }
        }

        if (cableType == CableType.REDSTONE) return;
        if (!transferExtract) {
            transferTimers.clear();
            return;
        }

        List<CableType> channels = cableType == CableType.UNIVERSAL ? CableType.TRANSFER : List.of(cableType);
        for (CableType channel : channels) {
            int ticks = CableConfig.ticks(cableType, channel, cableTier);
            int timer = transferTimers.getOrDefault(channel, 0) + 1;
            if (timer < ticks) {
                transferTimers.put(channel, timer);
                continue;
            }

            transferTimers.put(channel, 0);
            CableNetworkTransfer.run(serverLevel, this, channel);
        }
    }

    public void markConnectionsDirty() {
        if (level == null) return;
        long fingerprint = computeNeighborFingerprint();
        if (fingerprint != neighborFingerprint) {
            neighborFingerprint = fingerprint;
            connectionsDirty = true;
        }
    }

    public void scheduleReconnect(Direction face, long gameTime) {
        if (!CableConfig.autoReconnectRetry()) return;
        int index = face.ordinal();
        if (reconnectFaces.add(face)) {
            int delay = Math.min(RECONNECT_RETRY_MAX_TICKS,
                    RECONNECT_RETRY_TICKS << Math.min(reconnectFailures[index], 4));
            reconnectAt[index] = gameTime + delay;
        }
    }

    public void cancelReconnect(Direction face) {
        reconnectFaces.remove(face);
        reconnectAt[face.ordinal()] = 0L;
        reconnectFailures[face.ordinal()] = 0;
    }

    private void tickReconnects(ServerLevel serverLevel) {
        if (reconnectFaces.isEmpty()) return;
        if (!CableConfig.autoReconnectRetry()) return;

        long now = serverLevel.getGameTime();
        boolean due = false;
        for (Direction face : Direction.values()) {
            int index = face.ordinal();
            if (reconnectFaces.contains(face) && now >= reconnectAt[index]) {
                reconnectFaces.remove(face);
                reconnectFailures[index] = Math.min(reconnectFailures[index] + 1, 5);
                due = true;
            }
        }
        if (!due) return;

        CableBlock.updateConnections(serverLevel, worldPosition, getBlockState());
    }

    private long computeNeighborFingerprint() {
        long hash = 1L;
        for (Direction direction : Direction.values()) {
            BlockState state = level.getBlockState(worldPosition.relative(direction));
            long id = state.getBlock() instanceof CableBlock || state.getBlock() instanceof EntityBlock
                    ? Block.getId(state)
                    : Block.getId(state.getBlock().defaultBlockState());
            hash = hash * 31L + id;
        }
        return hash;
    }

    private boolean hasTransferExtract() {
        for (FaceConfig config : faceConfigs.values()) {
            if (config.hasTransferExtract()) return true;
        }
        return false;
    }

    private void refreshTransferExtract() {
        transferExtract = hasTransferExtract();
    }

    public boolean isTransferSleeping(Direction face, CableType channel, long gameTime) {
        EnumMap<CableType, SleepState> states = transferSleep.get(face);
        if (states == null) return false;

        SleepState state = states.get(channel);
        return state != null && gameTime < state.readyAt;
    }

    public void recordTransferResult(Direction face, CableType channel, long gameTime, int moved) {
        EnumMap<CableType, SleepState> states = transferSleep.computeIfAbsent(face, key -> new EnumMap<>(CableType.class));
        if (moved > 0) {
            states.remove(channel);
            if (states.isEmpty()) transferSleep.remove(face);
            return;
        }

        SleepState state = states.computeIfAbsent(channel, key -> new SleepState());
        state.failures = Math.min(state.failures + 1, 4);
        state.readyAt = gameTime + Math.min(40L, 5L << Math.min(state.failures - 1, 3));
    }

    private static final class SleepState {
        private int failures;
        private long readyAt;
    }

    private static final class RedstoneFaceState {
        private boolean initialized;
        private boolean lastActive;
        private boolean flip;
        private int lastResult = -1;
        private long pulseUntil;
    }

    public CableNetwork getNetwork(ServerLevel level) {
        long version = CableNetwork.topologyVersion(level);
        if (cachedNetwork != null && cachedNetworkVersion == version && cachedNetwork.isStillValid(level)) {
            return cachedNetwork;
        }

        cachedNetwork = CableNetwork.scan(level, getBlockPos());
        cachedNetworkVersion = version;
        return cachedNetwork;
    }

    public boolean hasRedstoneChannel() {
        return cableType == CableType.REDSTONE || cableType == CableType.UNIVERSAL;
    }

    public int getSignalOutput(Direction face) {
        if (!hasRedstoneChannel()) return 0;

        FaceConfig.RedstoneChannel redstone = getFaceConfig(face).redstone();
        if (!redstone.enabled() || redstone.mode() != FaceConfig.Mode.INSERT) return 0;

        return redstoneFaceOutput.getOrDefault(face, 0);
    }

    public void applyRedstoneSignal(ServerLevel serverLevel, int signal) {
        long now = serverLevel.getGameTime();
        boolean changed = false;

        for (Direction face : Direction.values()) {
            FaceConfig.RedstoneChannel redstone = getFaceConfig(face).redstone();
            boolean insert = hasRedstoneChannel() && redstone.enabled()
                    && redstone.mode() == FaceConfig.Mode.INSERT;

            if (!insert) {
                if (redstone.mode() != FaceConfig.Mode.EXTRACT) {
                    redstoneStates.remove(face);
                }
                if (redstoneFaceOutput.getOrDefault(face, 0) != 0) {
                    redstoneFaceOutput.put(face, 0);
                    changed = true;
                }
                continue;
            }

            RedstoneFaceState state = redstoneStates.computeIfAbsent(face, key -> new RedstoneFaceState());
            int result = redstone.filterSignal(signal);
            boolean active = result > 0;

            if (!state.initialized) {
                state.initialized = true;
                state.lastActive = active;
            }

            int output = transformSignal(redstone, result, state, now);
            state.lastActive = active;

            int previous = redstoneFaceOutput.getOrDefault(face, 0);
            if (output != previous) {
                redstoneFaceOutput.put(face, output);
                changed = true;
            }
        }

        if (changed) {
            serverLevel.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }
    }

    public int readRedstoneInput(ServerLevel serverLevel, Direction face, int signal) {
        FaceConfig.RedstoneChannel redstone = getFaceConfig(face).redstone();
        if (!redstone.enabled() || redstone.mode() != FaceConfig.Mode.EXTRACT) return 0;
        RedstoneFaceState state = redstoneStates.computeIfAbsent(face, key -> new RedstoneFaceState());
        long now = serverLevel.getGameTime();
        int result = redstone.filterSignal(signal);
        boolean active = result > 0;

        if (!state.initialized) {
            state.initialized = true;
            state.lastActive = active;
        }

        int output = transformSignal(redstone, result, state, now);
        if (redstone.transform() == FaceConfig.Transform.PULSE && output > 0) {
            extractPulseRefresh = now + 1;
        }
        state.lastActive = active;
        return output;
    }

    private static int transformSignal(FaceConfig.RedstoneChannel redstone, int result,
                                       RedstoneFaceState state, long now) {
        boolean active = result > 0;
        return switch (redstone.transform()) {
            case DIRECT -> result;
            case NEGATE -> active ? 0 : 15;
            case PULSE -> {
                if (state.lastResult >= 0 && result != state.lastResult && result > 0) {
                    state.pulseUntil = now + 1;
                }
                state.lastResult = result;
                if (now >= state.pulseUntil) {
                    state.pulseUntil = 0;
                }
                yield now < state.pulseUntil ? result : 0;
            }
            case FLIP -> {
                if (active != state.lastActive) {
                    state.flip = !state.flip;
                }
                yield state.flip ? 15 : 0;
            }
        };
    }

    private void tickRedstonePulses(ServerLevel serverLevel) {
        long now = serverLevel.getGameTime();
        boolean changed = false;

        for (Map.Entry<Direction, RedstoneFaceState> entry : redstoneStates.entrySet()) {
            RedstoneFaceState state = entry.getValue();
            if (state.pulseUntil == 0 || now < state.pulseUntil) continue;

            state.pulseUntil = 0;
            if (redstoneFaceOutput.getOrDefault(entry.getKey(), 0) != 0) {
                redstoneFaceOutput.put(entry.getKey(), 0);
                changed = true;
            }
        }

        if (changed) {
            serverLevel.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }
    }

    public int nextRoundRobinIndex(Direction face, CableType channel, int size) {
        if (size <= 0) return 0;

        EnumMap<CableType, Integer> cursors = roundRobinCursors.computeIfAbsent(face, key -> new EnumMap<>(CableType.class));
        int index = Math.floorMod(cursors.getOrDefault(channel, 0), size);
        cursors.put(channel, (index + 1) % size);
        return index;
    }

    public FaceConfig getFaceConfig(Direction face) {
        return faceConfigs.getOrDefault(face, FaceConfig.empty(face));
    }

    public void setFaceConfig(Direction face, FaceConfig config) {
        if (config == null || config.face() != face) return;
        if (config.equals(getFaceConfig(face))) return;

        if (config.equals(FaceConfig.empty(face))) {
            faceConfigs.remove(face);
        } else {
            faceConfigs.put(face, config);
        }

        transferSleep.remove(face);
        redstoneFaceOutput.remove(face);
        redstoneStates.remove(face);
        refreshTransferExtract();
        setChanged();

        if (level != null && !level.isClientSide()) {
            CableNetwork.markTopologyChanged(level);
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);

            if (level instanceof ServerLevel serverLevel) {
                CableBlock.updateConnections(serverLevel, worldPosition, getBlockState());
                CableBlock.notifyAdjacentCables(serverLevel, worldPosition);
                serverLevel.updateNeighborsAt(worldPosition, getBlockState().getBlock());
            }
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);

        for (Map.Entry<Direction, FaceConfig> entry : faceConfigs.entrySet()) {
            output.store(FACE_CONFIG_PREFIX + entry.getKey().getSerializedName(), FaceConfig.CODEC, entry.getValue());
        }

        output.putInt("forced_connections", forcedConnections);
        output.putInt("disabled_connections", disabledConnections);

        for (Direction direction : Direction.values()) {
            BlockState facade = facades[direction.ordinal()];
            if (facade != null) {
                output.store(FACADE_PREFIX + direction.getSerializedName(), BlockState.CODEC, facade);
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);

        faceConfigs.clear();
        roundRobinCursors.clear();
        transferSleep.clear();
        redstoneFaceOutput.clear();
        redstoneStates.clear();
        Arrays.fill(facades, null);

        cachedNetwork = null;
        cachedNetworkVersion = -1L;
        connectionsDirty = true;
        neighborFingerprint = -1L;
        redstoneTimer = 0;
        transferTimers.clear();
        reconnectFaces.clear();
        Arrays.fill(reconnectAt, 0L);
        Arrays.fill(reconnectFailures, 0);

        forcedConnections = input.getIntOr("forced_connections", 0);
        disabledConnections = input.getIntOr("disabled_connections", 0);

        for (Direction direction : Direction.values()) {
            input.read(FACE_CONFIG_PREFIX + direction.getSerializedName(), FaceConfig.CODEC)
                    .ifPresent(config -> faceConfigs.put(direction, config));
            input.read(FACADE_PREFIX + direction.getSerializedName(), BlockState.CODEC)
                    .ifPresent(facade -> facades[direction.ordinal()] = facade);
        }
        normalizeFacades();

        refreshTransferExtract();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
        return saveCustomOnly(registries);
    }
}
