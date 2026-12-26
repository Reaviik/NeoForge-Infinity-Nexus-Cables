package com.Infinity.Nexus.Cables.network;

import com.Infinity.Nexus.Cables.blocks.CableBlockEntity;
import com.Infinity.Nexus.Cables.components.CableType;
import com.Infinity.Nexus.Cables.components.FaceConfig;
import com.Infinity.Nexus.Cables.components.SlotSelection;
import com.Infinity.Nexus.Cables.config.CableConfig;
import com.Infinity.Nexus.Cables.metrics.MetricsData;
import com.Infinity.Nexus.Cables.metrics.MetricsManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.ToIntFunction;

public final class CableNetworkTransfer {
    private static final Identifier AIR = FaceConfig.AIR;
    private static final Map<Identifier, TagKey<Item>> ITEM_TAGS = new HashMap<>();
    private static final Map<Identifier, TagKey<Fluid>> FLUID_TAGS = new HashMap<>();

    private static final ChannelOps<ResourceHandler<ItemResource>> ITEM_OPS = new ChannelOps<>(
            CableType.ITEM, config -> config.item().dist(), config -> config.item().maxAmount(),
            config -> config.item().signal(),
            (source, target, transferLimit, transaction) -> transferResources(source, target, transferLimit,
                    CableNetworkTransfer::matchesItemFilter, config -> config.item().keepHere(),
                    config -> config.item().keepAmount(), config -> config.item().slots(),
                    config -> config.item().slots(), transaction));
    private static final ChannelOps<ResourceHandler<FluidResource>> FLUID_OPS = new ChannelOps<>(
            CableType.FLUID, config -> config.fluid().dist(), config -> config.fluid().maxAmount(),
            config -> config.fluid().signal(),
            (source, target, transferLimit, transaction) -> transferResources(source, target, transferLimit,
                    CableNetworkTransfer::matchesFluidFilter, config -> config.fluid().keepHere(),
                    config -> config.fluid().keepAmount(), config -> config.fluid().slots(),
                    config -> config.fluid().slots(), transaction));
    private static final ChannelOps<EnergyHandler> ENERGY_OPS = new ChannelOps<>(
            CableType.ENERGY, config -> config.energy().dist(), config -> config.energy().maxAmount(),
            config -> config.energy().signal(),
            CableNetworkTransfer::transferEnergy);

    private CableNetworkTransfer() {}

    public static void run(ServerLevel level, CableBlockEntity extractor, CableType channel) {
        CableNetwork network = extractor.getNetwork(level);
        if (network.isEmpty()) return;

        long gameTime = level.getGameTime();
        Map<BlockPos, Boolean> powered = new HashMap<>();

        switch (channel) {
            case ITEM -> runChannel(level, extractor, network, gameTime, powered,
                    network.itemExtracts(), network.itemInserts(), ITEM_OPS);
            case FLUID -> runChannel(level, extractor, network, gameTime, powered,
                    network.fluidExtracts(), network.fluidInserts(), FLUID_OPS);
            case ENERGY -> runChannel(level, extractor, network, gameTime, powered,
                    network.energyExtracts(), network.energyInserts(), ENERGY_OPS);
            case GAS -> GasSupport.runTransfer(level, extractor, network, gameTime, powered);
            case ENTITY -> EntityTransfer.run(level, extractor, network, gameTime, powered);
            default -> {
            }
        }
    }

    public static <H> void runExternal(
            ServerLevel level,
            CableBlockEntity extractor,
            CableNetwork network,
            long gameTime,
            Map<BlockPos, Boolean> powered,
            List<CableNetwork.Endpoint<H>> extracts,
            List<CableNetwork.Endpoint<H>> inserts,
            ChannelOps<H> ops) {
        runChannel(level, extractor, network, gameTime, powered, extracts, inserts, ops);
    }

    private static <H> void runChannel(
            ServerLevel level,
            CableBlockEntity extractor,
            CableNetwork network,
            long gameTime,
            Map<BlockPos, Boolean> powered,
            List<CableNetwork.Endpoint<H>> extracts,
            List<CableNetwork.Endpoint<H>> inserts,
            ChannelOps<H> ops) {
        CableType channel = ops.channel();
        List<CableNetwork.Endpoint<H>> activeExtracts =
                awake(extractor, gameTime, active(level, powered, extracts, ops), channel);
        List<CableNetwork.Endpoint<H>> activeInserts = active(level, powered, inserts, ops);
        if (activeExtracts.isEmpty() || activeInserts.isEmpty()) return;

        int limit = network.transferLimit(channel);
        if (limit <= 0) return;

        MetricsData metrics = MetricsManager.get(level);
        int[] moved = new int[6];
        int operations = CableConfig.operationsPerTick(extractor.getCableType(), channel, extractor.getCableTier());
        for (int operation = 0; operation < operations; operation++) {
            transferChannel(level, extractor, activeExtracts, activeInserts, limit, ops, moved, metrics);
        }

        recordIfAttempted(extractor, gameTime, channel, activeExtracts, activeInserts, moved, limit);
    }

    private static <H> List<CableNetwork.Endpoint<H>> awake(
            CableBlockEntity extractor,
            long gameTime,
            List<CableNetwork.Endpoint<H>> extracts,
            CableType channel) {
        List<CableNetwork.Endpoint<H>> awake = new ArrayList<>(extracts.size());
        for (CableNetwork.Endpoint<H> extract : extracts) {
            if (!extractor.isTransferSleeping(extract.face(), channel, gameTime)) {
                awake.add(extract);
            }
        }
        return awake;
    }

    private static <H> void recordIfAttempted(
            CableBlockEntity extractor,
            long gameTime,
            CableType channel,
            List<CableNetwork.Endpoint<H>> extracts,
            List<CableNetwork.Endpoint<H>> inserts,
            int[] moved,
            int networkLimit) {
        if (extracts.isEmpty() || inserts.isEmpty() || networkLimit <= 0) return;

        for (CableNetwork.Endpoint<H> extract : extracts) {
            extractor.recordTransferResult(extract.face(), channel, gameTime, moved[extract.face().ordinal()]);
        }
    }

    private static <H> List<CableNetwork.Endpoint<H>> active(
            ServerLevel level,
            Map<BlockPos, Boolean> powered,
            List<CableNetwork.Endpoint<H>> endpoints,
            ChannelOps<H> ops) {
        List<CableNetwork.Endpoint<H>> active = new ArrayList<>(endpoints.size());
        for (CableNetwork.Endpoint<H> endpoint : endpoints) {
            FaceConfig.SignalMode signal = ops.signal(endpoint.config());
            if (signal != FaceConfig.SignalMode.IGNORED) {
                boolean hasSignal = powered.computeIfAbsent(endpoint.cablePos(), level::hasNeighborSignal);
                if (!signalActive(hasSignal, signal)) continue;
            }
            if (endpoint.handler() == null) continue;
            active.add(endpoint);
        }
        return active;
    }

    private static boolean signalActive(boolean powered, FaceConfig.SignalMode signal) {
        return switch (signal) {
            case IGNORED -> true;
            case HIGH -> powered;
            case LOW -> !powered;
        };
    }

    private static <H> void transferChannel(
            ServerLevel level,
            CableBlockEntity extractor,
            List<CableNetwork.Endpoint<H>> extracts,
            List<CableNetwork.Endpoint<H>> inserts,
            int networkLimit,
            ChannelOps<H> ops,
            int[] moved,
            MetricsData metrics) {
        if (extracts.isEmpty() || inserts.isEmpty() || networkLimit <= 0) return;

        for (CableNetwork.Endpoint<H> extract : extracts) {
            int initial = limit(networkLimit, ops.maxAmount(extract.config()));
            if (initial <= 0) continue;

            moved[extract.face().ordinal()] += transferBatch(
                    level, extractor, extract, inserts, initial, ops, metrics);
        }
    }

    private static <H> int transferBatch(
            ServerLevel level,
            CableBlockEntity extractor,
            CableNetwork.Endpoint<H> extract,
            List<CableNetwork.Endpoint<H>> inserts,
            int initial,
            ChannelOps<H> ops,
            MetricsData metrics) {
        try (Transaction batch = Transaction.openRoot()) {
            int remaining = initial;
            FaceConfig.Distribution distribution = ops.distribution(extract.config());

            if (distribution == FaceConfig.Distribution.NEAREST) {
                for (CableNetwork.Endpoint<H> insert : inserts) {
                    if (remaining <= 0) break;
                    if (sameTarget(extract, insert)) continue;

                    int targetLimit = limit(remaining, ops.maxAmount(insert.config()));
                    if (targetLimit <= 0) continue;

                    remaining -= timedTransfer(level, extractor, extract, insert, targetLimit, batch, ops, metrics);
                }
            } else {
                List<CableNetwork.Endpoint<H>> candidates = new ArrayList<>(inserts.size());
                for (CableNetwork.Endpoint<H> insert : inserts) {
                    if (!sameTarget(extract, insert)) candidates.add(insert);
                }

                if (!candidates.isEmpty()) {
                    if (distribution == FaceConfig.Distribution.RANDOM) {
                        Collections.shuffle(candidates);
                        for (CableNetwork.Endpoint<H> insert : candidates) {
                            if (remaining <= 0) break;

                            int targetLimit = limit(remaining, ops.maxAmount(insert.config()));
                            if (targetLimit <= 0) continue;

                            remaining -= timedTransfer(level, extractor, extract, insert, targetLimit, batch, ops, metrics);
                        }
                    } else {
                        int offset = extractor.nextRoundRobinIndex(extract.face(), ops.channel(), candidates.size());
                        for (int index = 0; index < candidates.size() && remaining > 0; index++) {
                            CableNetwork.Endpoint<H> insert = candidates.get((offset + index) % candidates.size());
                            int targetLimit = limit(remaining, ops.maxAmount(insert.config()));
                            if (targetLimit <= 0) continue;

                            remaining -= timedTransfer(level, extractor, extract, insert, targetLimit, batch, ops, metrics);
                        }
                    }
                }
            }

            batch.commit();
            return initial - remaining;
        }
    }

    private static <H> int timedTransfer(
            ServerLevel level,
            CableBlockEntity extractor,
            CableNetwork.Endpoint<H> extract,
            CableNetwork.Endpoint<H> insert,
            int limit,
            TransactionContext transaction,
            ChannelOps<H> ops,
            MetricsData metrics) {
        long started = System.nanoTime();
        int moved = ops.transfer(extract, insert, limit, transaction);
        metrics.record(
                ops.channel(),
                moved,
                System.nanoTime() - started,
                insert.distance(),
                level.dimension(),
                extractor.getBlockPos(),
                extract.face());
        return moved;
    }

    private static boolean sameTarget(CableNetwork.Endpoint<?> extract, CableNetwork.Endpoint<?> insert) {
        return extract.targetPos().equals(insert.targetPos()) || extract.handler() == insert.handler();
    }

    private static int limit(int base, int configured) {
        return configured > 0 ? Math.min(base, configured) : base;
    }

    private static int transferEnergy(
            CableNetwork.Endpoint<EnergyHandler> source,
            CableNetwork.Endpoint<EnergyHandler> destination,
            int limit,
            TransactionContext parent) {
        EnergyHandler src = source.handler();
        EnergyHandler dst = destination.handler();
        if (src == null || dst == null || src == dst) return 0;

        int available = src.getAmountAsInt();
        int free = dst.getCapacityAsInt() - dst.getAmountAsInt();
        int request = Math.min(Math.min(available, free), limit);
        if (request <= 0) return 0;

        for (int attempt = 0; attempt < 3 && request > 0; attempt++) {
            try (Transaction transaction = Transaction.open(parent)) {
                int inserted = dst.insert(request, transaction);
                if (inserted <= 0) return 0;

                int extracted = src.extract(inserted, transaction);
                if (extracted == inserted) {
                    transaction.commit();
                    return extracted;
                }
                if (extracted <= 0 || extracted >= inserted) return 0;

                request = extracted;
            }
        }
        return 0;
    }

    public static <T extends Resource> int transferResources(
            CableNetwork.Endpoint<ResourceHandler<T>> source,
            CableNetwork.Endpoint<ResourceHandler<T>> destination,
            int limit,
            BiPredicate<T, FaceConfig> filter,
            TransactionContext parent) {
        return transferResources(source, destination, limit, filter, config -> 0, config -> 0,
                config -> "", config -> "", parent);
    }

    public static <T extends Resource> int transferResources(
            CableNetwork.Endpoint<ResourceHandler<T>> source,
            CableNetwork.Endpoint<ResourceHandler<T>> destination,
            int limit,
            BiPredicate<T, FaceConfig> filter,
            ToIntFunction<FaceConfig> keepHere,
            ToIntFunction<FaceConfig> keepAmount,
            Function<FaceConfig, String> sourceSlots,
            Function<FaceConfig, String> destinationSlots,
            TransactionContext parent) {
        ResourceHandler<T> src = source.handler();
        ResourceHandler<T> dst = destination.handler();
        if (src == null || dst == null || src == dst) return 0;
        if ((source.cauldron() || destination.cauldron()) && !CableConfig.cauldronFluidInteraction()) return 0;

        FilterMemo<T> sourceFilter = new FilterMemo<>(filter, source.config());
        FilterMemo<T> destinationFilter = new FilterMemo<>(filter, destination.config());
        int keepHereLimit = Math.max(0, keepHere.applyAsInt(source.config()));
        int keepLimit = combineKeep(keepAmount.applyAsInt(source.config()), keepAmount.applyAsInt(destination.config()));
        boolean[] sourceSlotMask = SlotSelection.mask(sourceSlots.apply(source.config()), src.size());
        boolean[] destinationSlotMask = SlotSelection.mask(destinationSlots.apply(destination.config()), dst.size());
        Map<T, Integer> sourceStock = keepHereLimit > 0 ? new HashMap<>() : Map.of();
        Map<T, Integer> destinationStock = keepLimit > 0 ? new HashMap<>() : Map.of();

        int moved = 0;
        for (int slot = 0; slot < src.size() && moved < limit; slot++) {
            if (sourceSlotMask != null && !sourceSlotMask[slot]) continue;

            T resource = src.getResource(slot);
            if (resource.isEmpty()) continue;
            if ((source.cauldron() || destination.cauldron())
                    && resource instanceof FluidResource fluid
                    && BuiltInRegistries.ITEM.getValue(fluid.getFluid().getBucket()) == Items.AIR) continue;
            if (!sourceFilter.test(resource)) continue;
            if (!destinationFilter.test(resource)) continue;

            int available = src.getAmountAsInt(slot);
            if (available <= 0) continue;

            int amount = Math.min(available, limit - moved);
            if (keepHereLimit > 0) {
                int stored = sourceStock.computeIfAbsent(resource, storedResource -> countStored(src, storedResource));
                if (stored <= keepHereLimit) continue;
                amount = Math.min(amount, stored - keepHereLimit);
            }
            if (keepLimit > 0) {
                int stored = destinationStock.computeIfAbsent(resource, storedResource -> countStored(dst, storedResource));
                if (stored >= keepLimit) continue;
                amount = Math.min(amount, keepLimit - stored);
            }

            int extracted = transferSlot(src, slot, resource, amount, dst, destinationSlotMask, parent);
            if (extracted <= 0) continue;

            moved += extracted;
            if (keepHereLimit > 0) {
                sourceStock.merge(resource, -extracted, Integer::sum);
            }
            if (keepLimit > 0) {
                destinationStock.merge(resource, extracted, Integer::sum);
            }
        }
        return moved;
    }

    private static <T extends Resource> int transferSlot(
            ResourceHandler<T> src,
            int slot,
            T resource,
            int amount,
            ResourceHandler<T> dst,
            boolean[] destinationSlotMask,
            TransactionContext parent) {
        int request = amount;
        for (int attempt = 0; attempt < 3 && request > 0; attempt++) {
            try (Transaction transaction = Transaction.open(parent)) {
                int inserted = insertIntoSlots(dst, destinationSlotMask, resource, request, transaction);
                if (inserted <= 0) return 0;

                int extracted = src.extract(slot, resource, inserted, transaction);
                if (extracted == inserted) {
                    transaction.commit();
                    return extracted;
                }
                if (extracted <= 0 || extracted >= inserted) return 0;

                request = extracted;
            }
        }
        return 0;
    }

    private static <T extends Resource> int insertIntoSlots(
            ResourceHandler<T> handler,
            boolean[] mask,
            T resource,
            int amount,
            TransactionContext transaction) {
        if (mask == null) {
            return handler.insert(resource, amount, transaction);
        }

        int inserted = 0;
        for (int index = 0; index < mask.length && index < handler.size() && inserted < amount; index++) {
            if (!mask[index]) continue;
            inserted += handler.insert(index, resource, amount - inserted, transaction);
        }
        return inserted;
    }

    private static int combineKeep(int sourceKeep, int destinationKeep) {
        int source = Math.max(0, sourceKeep);
        int destination = Math.max(0, destinationKeep);
        if (source <= 0) return destination;
        if (destination <= 0) return source;
        return Math.min(source, destination);
    }

    private static <T extends Resource> int countStored(ResourceHandler<T> handler, T resource) {
        int total = 0;
        for (int slot = 0; slot < handler.size(); slot++) {
            if (resource.equals(handler.getResource(slot))) {
                total += handler.getAmountAsInt(slot);
            }
        }
        return total;
    }

    private static boolean matchesItemFilter(ItemResource resource, FaceConfig config) {
        FaceConfig.ItemFilter filter = config.item().filter();
        if (!filter.enabled()) return true;

        boolean hasItems = !filter.items().isEmpty();
        boolean hasTag = !AIR.equals(filter.tag());
        if (!hasItems && !hasTag) return true;

        boolean match = (hasItems && filter.items().stream()
                .anyMatch(template -> matchesItemTemplate(resource, template, filter)))
                || (hasTag && resource.typeHolder().is(itemTag(filter.tag())));
        return filter.inverted() != match;
    }

    private static boolean matchesItemTemplate(ItemResource resource, ItemStackTemplate template, FaceConfig.ItemFilter filter) {
        if (!filter.nbtMatch()) {
            return resource.getItem() == template.item().value();
        }
        if (!filter.ignoreDurability()) {
            return resource.matches(template);
        }
        return resource.without(DataComponents.DAMAGE)
                .equals(ItemResource.of(template).without(DataComponents.DAMAGE));
    }

    private static boolean matchesFluidFilter(FluidResource resource, FaceConfig config) {
        FaceConfig.FluidFilter filter = config.fluid().filter();
        if (!filter.enabled()) return true;

        boolean hasFluids = !filter.fluids().isEmpty();
        boolean hasTag = !AIR.equals(filter.tag());
        if (!hasFluids && !hasTag) return true;

        boolean match = (hasFluids && filter.fluids().stream().anyMatch(resource::matches))
                || (hasTag && resource.typeHolder().is(fluidTag(filter.tag())));
        return filter.inverted() != match;
    }

    private static TagKey<Item> itemTag(Identifier id) {
        return ITEM_TAGS.computeIfAbsent(id, key -> TagKey.create(Registries.ITEM, key));
    }

    private static TagKey<Fluid> fluidTag(Identifier id) {
        return FLUID_TAGS.computeIfAbsent(id, key -> TagKey.create(Registries.FLUID, key));
    }

    private static final class FilterMemo<T extends Resource> {
        private final BiPredicate<T, FaceConfig> filter;
        private final FaceConfig config;
        private T lastResource;
        private boolean lastResult;

        private FilterMemo(BiPredicate<T, FaceConfig> filter, FaceConfig config) {
            this.filter = filter;
            this.config = config;
        }

        boolean test(T resource) {
            if (lastResource != null && (resource == lastResource || resource.equals(lastResource))) {
                return lastResult;
            }
            lastResource = resource;
            lastResult = filter.test(resource, config);
            return lastResult;
        }
    }

    public record ChannelOps<H>(
            CableType channel,
            Function<FaceConfig, FaceConfig.Distribution> distributionFn,
            ToIntFunction<FaceConfig> maxAmountFn,
            Function<FaceConfig, FaceConfig.SignalMode> signalFn,
            Transfer<H> transferFn) {
        public FaceConfig.Distribution distribution(FaceConfig config) {
            return distributionFn.apply(config);
        }

        public int maxAmount(FaceConfig config) {
            return maxAmountFn.applyAsInt(config);
        }

        public FaceConfig.SignalMode signal(FaceConfig config) {
            return signalFn.apply(config);
        }

        public int transfer(CableNetwork.Endpoint<H> source, CableNetwork.Endpoint<H> destination, int limit,
                TransactionContext transaction) {
            return transferFn.apply(source, destination, limit, transaction);
        }
    }

    @FunctionalInterface
    public interface Transfer<H> {
        int apply(CableNetwork.Endpoint<H> source, CableNetwork.Endpoint<H> destination, int limit,
                TransactionContext transaction);
    }
}
