package com.Infinity.Nexus.Cables.network;

import com.Infinity.Nexus.Cables.blocks.CableBlock;
import com.Infinity.Nexus.Cables.blocks.CableBlockEntity;
import com.Infinity.Nexus.Cables.components.CableType;
import com.Infinity.Nexus.Cables.components.FaceConfig;
import com.Infinity.Nexus.Cables.config.CableConfig;
import com.Infinity.Nexus.InfinityNexusCables;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

@EventBusSubscriber(modid = InfinityNexusCables.MOD_ID)
public final class RedstoneNetworkManager {
    private static final Map<ServerLevel, RedstoneNetworkManager> MANAGERS = new WeakHashMap<>();

    private final ServerLevel level;
    private final Map<BlockPos, Integer> redstoneValues = new HashMap<>();
    private long redstoneTick = -1;

    private RedstoneNetworkManager(ServerLevel level) {
        this.level = level;
    }

    public static int getRedstoneSignal(ServerLevel level, BlockPos pos) {
        return MANAGERS.computeIfAbsent(level, RedstoneNetworkManager::new).resolveRedstone(pos);
    }

    public static List<Connection> collectOutputs(ServerLevel level, BlockPos pos) {
        return MANAGERS.computeIfAbsent(level, RedstoneNetworkManager::new).scan(pos, false).outputs();
    }

    private int resolveRedstone(BlockPos pos) {
        long gameTime = level.getGameTime();
        if (redstoneTick != gameTime) {
            redstoneTick = gameTime;
            redstoneValues.clear();
        }

        Integer cached = redstoneValues.get(pos);
        return cached != null ? cached : computeRedstone(pos);
    }

    private int computeRedstone(BlockPos origin) {
        Scan scan = scan(origin, true);

        for (CableBlockEntity member : scan.members()) {
            member.applyRedstoneSignal(level, scan.signal());
            redstoneValues.put(member.getBlockPos(), scan.signal());
        }

        return scan.signal();
    }

    private Scan scan(BlockPos origin, boolean resolveSignal) {
        int signal = 0;
        int maxHops = 64;
        if (level.getBlockEntity(origin) instanceof CableBlockEntity originCable) {
            maxHops = CableConfig.hops(originCable.getCableType(), CableType.REDSTONE, originCable.getCableTier());
        }

        record ScanEntry(BlockPos pos, int distance) {}

        Set<BlockPos> visited = new HashSet<>();
        List<CableBlockEntity> members = new ArrayList<>();
        List<Connection> outputs = new ArrayList<>();
        Deque<ScanEntry> queue = new ArrayDeque<>();
        queue.add(new ScanEntry(origin, 0));
        visited.add(origin);

        while (!queue.isEmpty()) {
            ScanEntry entry = queue.poll();
            BlockPos cablePos = entry.pos();
            if (!level.isLoaded(cablePos)) continue;

            BlockState state = level.getBlockState(cablePos);
            if (!(state.getBlock() instanceof CableBlock block)) continue;
            if (!(level.getBlockEntity(cablePos) instanceof CableBlockEntity be)) continue;
            if (!be.hasRedstoneChannel()) continue;

            members.add(be);

            for (Direction dir : Direction.values()) {
                if (!state.getValue(CableBlock.getProperty(dir))) continue;

                BlockPos neighborPos = cablePos.relative(dir);
                if (!level.isLoaded(neighborPos)) continue;

                BlockState neighborState = level.getBlockState(neighborPos);
                if (neighborState.getBlock() instanceof CableBlock neighborBlock) {
                    if (neighborBlock.getCableType() == block.getCableType()
                            && neighborState.getValue(CableBlock.getProperty(dir.getOpposite()))
                            && entry.distance() < maxHops
                            && visited.add(neighborPos)) {
                        queue.add(new ScanEntry(neighborPos, entry.distance() + 1));
                    }
                    continue;
                }

                FaceConfig config = be.getFaceConfig(dir);
                if (!config.redstone().enabled()) continue;
                if (config.redstone().mode() == FaceConfig.Mode.EXTRACT) {
                    if (resolveSignal) {
                        int input = level.getSignal(neighborPos, dir);
                        signal = Math.max(signal, be.readRedstoneInput(level, dir, input));
                    }
                } else {
                    outputs.add(new Connection(neighborPos, entry.distance()));
                }
            }
        }

        return new Scan(signal, List.copyOf(members), List.copyOf(outputs));
    }

    public record Connection(BlockPos targetPos, int distance) {}

    private record Scan(int signal, List<CableBlockEntity> members, List<Connection> outputs) {}

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            MANAGERS.remove(serverLevel);
        }
    }
}
