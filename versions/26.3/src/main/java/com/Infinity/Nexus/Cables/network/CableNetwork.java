package com.Infinity.Nexus.Cables.network;

import com.Infinity.Nexus.Cables.blocks.CableBlock;
import com.Infinity.Nexus.Cables.blocks.CableBlockEntity;
import com.Infinity.Nexus.Cables.components.CableTier;
import com.Infinity.Nexus.Cables.components.CableType;
import com.Infinity.Nexus.Cables.components.FaceConfig;
import com.Infinity.Nexus.Cables.config.CableConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class CableNetwork {
    private static final BlockCapability<ResourceHandler<ItemResource>, @Nullable Direction> ITEM_CAP = Capabilities.Item.BLOCK;
    private static final BlockCapability<EnergyHandler, @Nullable Direction> ENERGY_CAP = Capabilities.Energy.BLOCK;
    private static final BlockCapability<ResourceHandler<FluidResource>, @Nullable Direction> FLUID_CAP = Capabilities.Fluid.BLOCK;

    private static final Map<ResourceKey<Level>, Long> TOPOLOGY_VERSIONS = new HashMap<>();

    private final Map<BlockPos, CableNode> nodes;
    private final Map<BlockPos, List<BlockPos>> links;
    private final List<BlockPos> unloadedFrontier;
    private final List<Endpoint<ResourceHandler<ItemResource>>> itemExtracts;
    private final List<Endpoint<ResourceHandler<ItemResource>>> itemInserts;
    private final List<Endpoint<EnergyHandler>> energyExtracts;
    private final List<Endpoint<EnergyHandler>> energyInserts;
    private final List<Endpoint<ResourceHandler<FluidResource>>> fluidExtracts;
    private final List<Endpoint<ResourceHandler<FluidResource>>> fluidInserts;
    private final List<Endpoint<?>> gasExtracts;
    private final List<Endpoint<?>> gasInserts;
    private final List<EntityEndpoint> entityExtracts;
    private final List<EntityEndpoint> entityInserts;
    private final Map<CableType, Integer> transferLimits;

    private CableNetwork(
            Map<BlockPos, CableNode> nodes,
            Map<BlockPos, List<BlockPos>> links,
            List<BlockPos> unloadedFrontier,
            List<Endpoint<ResourceHandler<ItemResource>>> itemExtracts,
            List<Endpoint<ResourceHandler<ItemResource>>> itemInserts,
            List<Endpoint<EnergyHandler>> energyExtracts,
            List<Endpoint<EnergyHandler>> energyInserts,
            List<Endpoint<ResourceHandler<FluidResource>>> fluidExtracts,
            List<Endpoint<ResourceHandler<FluidResource>>> fluidInserts,
            List<Endpoint<?>> gasExtracts,
            List<Endpoint<?>> gasInserts,
            List<EntityEndpoint> entityExtracts,
            List<EntityEndpoint> entityInserts,
            Map<CableType, Integer> transferLimits) {
        this.nodes = Collections.unmodifiableMap(nodes);
        this.links = Collections.unmodifiableMap(links);
        this.unloadedFrontier = List.copyOf(unloadedFrontier);
        this.itemExtracts = List.copyOf(itemExtracts);
        this.itemInserts = List.copyOf(itemInserts);
        this.energyExtracts = List.copyOf(energyExtracts);
        this.energyInserts = List.copyOf(energyInserts);
        this.fluidExtracts = List.copyOf(fluidExtracts);
        this.fluidInserts = List.copyOf(fluidInserts);
        this.gasExtracts = List.copyOf(gasExtracts);
        this.gasInserts = List.copyOf(gasInserts);
        this.entityExtracts = List.copyOf(entityExtracts);
        this.entityInserts = List.copyOf(entityInserts);
        this.transferLimits = Collections.unmodifiableMap(transferLimits);
    }

    public static CableNetwork scan(ServerLevel level, BlockPos extractorPos) {
        Map<BlockPos, CableNode> nodes = new LinkedHashMap<>();
        Map<BlockPos, List<BlockPos>> links = new HashMap<>();
        List<BlockPos> unloadedFrontier = new ArrayList<>();
        List<Endpoint<ResourceHandler<ItemResource>>> itemExtracts = new ArrayList<>();
        List<Endpoint<ResourceHandler<ItemResource>>> itemInserts = new ArrayList<>();
        List<Endpoint<EnergyHandler>> energyExtracts = new ArrayList<>();
        List<Endpoint<EnergyHandler>> energyInserts = new ArrayList<>();
        List<Endpoint<ResourceHandler<FluidResource>>> fluidExtracts = new ArrayList<>();
        List<Endpoint<ResourceHandler<FluidResource>>> fluidInserts = new ArrayList<>();
        List<Endpoint<?>> gasExtracts = new ArrayList<>();
        List<Endpoint<?>> gasInserts = new ArrayList<>();
        List<EntityEndpoint> entityExtracts = new ArrayList<>();
        List<EntityEndpoint> entityInserts = new ArrayList<>();

        CableType extractorType = CableType.ITEM;
        CableTier extractorTier = CableTier.T1;
        if (level.getBlockEntity(extractorPos) instanceof CableBlockEntity extractor) {
            extractorType = extractor.getCableType();
            extractorTier = extractor.getCableTier();
        }

        int maxHops = CableConfig.maxHops(extractorType, extractorTier);
        int itemHops = CableConfig.hops(extractorType, CableType.ITEM, extractorTier);
        int energyHops = CableConfig.hops(extractorType, CableType.ENERGY, extractorTier);
        int fluidHops = CableConfig.hops(extractorType, CableType.FLUID, extractorTier);
        int gasHops = CableConfig.hops(extractorType, CableType.GAS, extractorTier);
        int entityHops = CableConfig.hops(extractorType, CableType.ENTITY, extractorTier);

        record ScanEntry(BlockPos pos, int distance) {}

        Deque<ScanEntry> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        queue.add(new ScanEntry(extractorPos, 0));
        visited.add(extractorPos);

        while (!queue.isEmpty()) {
            ScanEntry entry = queue.poll();
            BlockPos cablePos = entry.pos();
            if (!level.isLoaded(cablePos)) continue;

            BlockState state = level.getBlockState(cablePos);
            if (!(state.getBlock() instanceof CableBlock)) continue;
            if (!(level.getBlockEntity(cablePos) instanceof CableBlockEntity cable)) continue;

            nodes.put(cablePos, new CableNode(cablePos, cable.getCableType(), cable.getCableTier()));

            for (Direction direction : Direction.values()) {
                if (!state.getValue(CableBlock.getProperty(direction))) continue;

                BlockPos neighborPos = cablePos.relative(direction);
                if (!level.isLoaded(neighborPos)) {
                    unloadedFrontier.add(neighborPos);
                    continue;
                }

                BlockState neighborState = level.getBlockState(neighborPos);
                if (neighborState.getBlock() instanceof CableBlock) {
                    if (neighborState.getValue(CableBlock.getProperty(direction.getOpposite()))) {
                        if (cablePos.asLong() < neighborPos.asLong()) {
                            links.computeIfAbsent(cablePos, key -> new ArrayList<>()).add(neighborPos);
                            links.computeIfAbsent(neighborPos, key -> new ArrayList<>()).add(cablePos);
                        }

                        if (entry.distance() < maxHops && visited.add(neighborPos)) {
                            queue.add(new ScanEntry(neighborPos, entry.distance() + 1));
                        }
                    }
                    continue;
                }

                FaceConfig config = cable.getFaceConfig(direction);
                Direction targetSide = direction.getOpposite();
                collectEndpoints(level, cable, direction, neighborPos, targetSide, config, extractorPos,
                        CableType.ITEM, config.item().enabled(), config.item().mode(),
                        ITEM_CAP, itemExtracts, itemInserts, false, entry.distance(), itemHops);
                collectEndpoints(level, cable, direction, neighborPos, targetSide, config, extractorPos,
                        CableType.ENERGY, config.energy().enabled(), config.energy().mode(),
                        ENERGY_CAP, energyExtracts, energyInserts, false, entry.distance(), energyHops);
                collectEndpoints(level, cable, direction, neighborPos, targetSide, config, extractorPos,
                        CableType.FLUID, config.fluid().enabled(), config.fluid().mode(),
                        FLUID_CAP, fluidExtracts, fluidInserts,
                        neighborState.getBlock() instanceof AbstractCauldronBlock, entry.distance(), fluidHops);
                GasSupport.collect(level, cable, direction, neighborPos, targetSide, config, extractorPos,
                        config.gas().enabled(), config.gas().mode(), entry.distance(), gasHops,
                        gasExtracts, gasInserts);
                collectEntityEndpoint(level, cable, direction, neighborPos, config, extractorPos,
                        entry.distance(), entityHops, entityExtracts, entityInserts);
            }
        }

        Map<BlockPos, Integer> distances = distancesFrom(links, extractorPos);
        itemInserts = orderInserts(itemInserts, distances);
        energyInserts = orderInserts(energyInserts, distances);
        fluidInserts = orderInserts(fluidInserts, distances);
        gasInserts = orderAnyInserts(gasInserts, distances);
        entityInserts = orderEntityInserts(entityInserts, distances);

        Map<CableType, Integer> transferLimits = transferLimits(nodes, distances, extractorType, extractorTier);
        return new CableNetwork(nodes, links, unloadedFrontier, itemExtracts, itemInserts, energyExtracts, energyInserts,
                fluidExtracts, fluidInserts, gasExtracts, gasInserts, entityExtracts, entityInserts, transferLimits);
    }

    private static Map<CableType, Integer> transferLimits(
            Map<BlockPos, CableNode> nodes,
            Map<BlockPos, Integer> distances,
            CableType extractorType,
            CableTier extractorTier) {
        Map<CableType, Integer> limits = new EnumMap<>(CableType.class);

        for (CableType channel : CableType.COMMON) {
            int channelHops = CableConfig.hops(extractorType, channel, extractorTier);
            int limit = nodes.values().stream()
                    .filter(node -> distances.getOrDefault(node.pos(), Integer.MAX_VALUE) <= channelHops)
                    .mapToInt(node -> CableConfig.transferAmount(node.type(), channel, node.tier()))
                    .min()
                    .orElse(0);
            limits.put(channel, limit);
        }

        return limits;
    }

    private static Map<BlockPos, Integer> distancesFrom(Map<BlockPos, List<BlockPos>> links, BlockPos start) {
        Map<BlockPos, Integer> distances = new HashMap<>();
        Deque<BlockPos> queue = new ArrayDeque<>();

        distances.put(start, 0);
        queue.add(start);

        while (!queue.isEmpty()) {
            BlockPos current = queue.poll();
            int nextDistance = distances.get(current) + 1;

            for (BlockPos next : links.getOrDefault(current, List.of())) {
                if (distances.putIfAbsent(next, nextDistance) == null) {
                    queue.add(next);
                }
            }
        }
        return distances;
    }

    private static <H> List<Endpoint<H>> orderInserts(List<Endpoint<H>> inserts, Map<BlockPos, Integer> distances) {
        List<Endpoint<H>> ordered = new ArrayList<>(inserts.size());
        for (Endpoint<H> insert : inserts) {
            if (distances.containsKey(insert.cablePos())) {
                ordered.add(insert);
            }
        }
        ordered.sort(Comparator.comparingInt((Endpoint<H> endpoint) -> distances.get(endpoint.cablePos()))
                .thenComparing(endpoint -> endpoint.cablePos()));
        return ordered;
    }

    private static List<Endpoint<?>> orderAnyInserts(List<Endpoint<?>> inserts, Map<BlockPos, Integer> distances) {
        List<Endpoint<?>> ordered = new ArrayList<>(inserts.size());
        for (Endpoint<?> insert : inserts) {
            if (distances.containsKey(insert.cablePos())) {
                ordered.add(insert);
            }
        }
        ordered.sort(Comparator.comparingInt((Endpoint<?> endpoint) -> distances.get(endpoint.cablePos()))
                .thenComparing(endpoint -> endpoint.cablePos()));
        return ordered;
    }

    private static <H> void collectEndpoints(
            ServerLevel level,
            CableBlockEntity cable,
            Direction face,
            BlockPos targetPos,
            Direction targetSide,
            FaceConfig config,
            BlockPos extractorPos,
            CableType channel,
            boolean channelOn,
            FaceConfig.Mode mode,
            BlockCapability<H, @Nullable Direction> capability,
            List<Endpoint<H>> extracts,
            List<Endpoint<H>> inserts,
            boolean cauldron,
            int distance,
            int hops) {
        if (!channelEnabled(cable.getCableType(), channel, channelOn)) return;
        if (distance > hops) return;
        if (mode == FaceConfig.Mode.EXTRACT && !cable.getBlockPos().equals(extractorPos)) return;

        BlockCapabilityCache<H, @Nullable Direction> cache =
                BlockCapabilityCache.create(capability, level, targetPos, targetSide);
        if (cache.getCapability() == null) return;

        Endpoint<H> endpoint = new Endpoint<>(cable.getBlockPos(), face, targetPos, cache, config, cauldron, distance);
        (mode == FaceConfig.Mode.EXTRACT ? extracts : inserts).add(endpoint);
    }

    private static void collectEntityEndpoint(
            ServerLevel level,
            CableBlockEntity cable,
            Direction face,
            BlockPos targetPos,
            FaceConfig config,
            BlockPos extractorPos,
            int distance,
            int hops,
            List<EntityEndpoint> extracts,
            List<EntityEndpoint> inserts) {
        FaceConfig.EntityChannel channel = config.entity();
        if (!channelEnabled(cable.getCableType(), CableType.ENTITY, channel.enabled())) return;
        if (distance > hops) return;
        if (channel.mode() == FaceConfig.Mode.INSERT && !canEntityOccupy(level, targetPos)) return;
        if (channel.mode() == FaceConfig.Mode.EXTRACT && !cable.getBlockPos().equals(extractorPos)) return;

        EntityEndpoint endpoint = new EntityEndpoint(cable.getBlockPos(), face, targetPos, channel, cable.getCableTier(),
                distance);
        (channel.mode() == FaceConfig.Mode.EXTRACT ? extracts : inserts).add(endpoint);
    }

    private static List<EntityEndpoint> orderEntityInserts(
            List<EntityEndpoint> inserts,
            Map<BlockPos, Integer> distances) {
        List<EntityEndpoint> ordered = new ArrayList<>(inserts.size());
        for (EntityEndpoint insert : inserts) {
            if (distances.containsKey(insert.cablePos())) {
                ordered.add(insert);
            }
        }
        ordered.sort(Comparator.comparingInt((EntityEndpoint endpoint) -> distances.get(endpoint.cablePos()))
                .thenComparing(EntityEndpoint::cablePos));
        return ordered;
    }

    public static long topologyVersion(Level level) {
        return TOPOLOGY_VERSIONS.getOrDefault(level.dimension(), 0L);
    }

    public static void markTopologyChanged(Level level) {
        if (level.isClientSide()) return;
        TOPOLOGY_VERSIONS.merge(level.dimension(), 1L, Long::sum);
    }

    private static boolean channelEnabled(CableType cableType, CableType channel, boolean enabled) {
        if (!enabled) return false;
        return cableType == channel || cableType == CableType.UNIVERSAL;
    }

    public static boolean canEntityOccupy(BlockGetter level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    public boolean isEmpty() {
        return nodes.isEmpty();
    }

    public boolean isStillValid(Level level) {
        for (BlockPos pos : unloadedFrontier) {
            if (level.isLoaded(pos)) return false;
        }
        return true;
    }

    public List<Endpoint<ResourceHandler<ItemResource>>> itemExtracts() {
        return itemExtracts;
    }

    public List<Endpoint<ResourceHandler<ItemResource>>> itemInserts() {
        return itemInserts;
    }

    public List<Endpoint<EnergyHandler>> energyExtracts() {
        return energyExtracts;
    }

    public List<Endpoint<EnergyHandler>> energyInserts() {
        return energyInserts;
    }

    public List<Endpoint<ResourceHandler<FluidResource>>> fluidExtracts() {
        return fluidExtracts;
    }

    public List<Endpoint<ResourceHandler<FluidResource>>> fluidInserts() {
        return fluidInserts;
    }

    public List<Endpoint<?>> gasExtracts() {
        return gasExtracts;
    }

    public List<Endpoint<?>> gasInserts() {
        return gasInserts;
    }

    public List<EntityEndpoint> entityExtracts() {
        return entityExtracts;
    }

    public List<EntityEndpoint> entityInserts() {
        return entityInserts;
    }

    public int transferLimit(CableType channel) {
        return transferLimits.getOrDefault(channel, 0);
    }

    public record CableNode(BlockPos pos, CableType type, CableTier tier) {}

    public record EntityEndpoint(
            BlockPos cablePos,
            Direction face,
            BlockPos targetPos,
            FaceConfig.EntityChannel channel,
            CableTier tier,
            int distance) {}

    public record Endpoint<T>(
            BlockPos cablePos,
            Direction face,
            BlockPos targetPos,
            BlockCapabilityCache<T, @Nullable Direction> capability,
            FaceConfig config,
            boolean cauldron,
            int distance) {
        public @Nullable T handler() {
            return capability.getCapability();
        }
    }
}
