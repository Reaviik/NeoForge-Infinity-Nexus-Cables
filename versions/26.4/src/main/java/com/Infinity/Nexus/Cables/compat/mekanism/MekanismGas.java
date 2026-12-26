package com.Infinity.Nexus.Cables.compat.mekanism;

import com.Infinity.Nexus.Cables.blocks.CableBlockEntity;
import com.Infinity.Nexus.Cables.components.CableType;
import com.Infinity.Nexus.Cables.components.FaceConfig;
import com.Infinity.Nexus.Cables.network.CableNetwork;
import com.Infinity.Nexus.Cables.network.CableNetworkTransfer;
import com.Infinity.Nexus.Cables.network.GasSupport;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalResource;
import mekanism.common.capabilities.Capabilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.transfer.ResourceHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class MekanismGas {
    private static final BlockCapability<ResourceHandler<ChemicalResource>, @Nullable Direction> CHEMICAL_CAPABILITY =
            Capabilities.CHEMICAL.block();

    private static final Map<Identifier, TagKey<Chemical>> GAS_TAGS = new HashMap<>();

    private static final CableNetworkTransfer.ChannelOps<ResourceHandler<ChemicalResource>> GAS_OPS =
            new CableNetworkTransfer.ChannelOps<>(
                    CableType.GAS,
                    config -> config.gas().dist(),
                    config -> config.gas().maxAmount(),
                    config -> config.gas().signal(),
                    (source, target, limit, transaction) -> CableNetworkTransfer.transferResources(
                            source, target, limit, MekanismGas::matchesGasFilter, transaction));

    private MekanismGas() {}

    public static void install() {
        GasSupport.install(new Collector(), new Transfer(), new Probe());
    }

    private static boolean matchesGasFilter(ChemicalResource resource, FaceConfig config) {
        FaceConfig.GasFilter filter = config.gas().filter();
        if (!filter.enabled()) return true;

        boolean hasGases = !filter.gases().isEmpty();
        boolean hasTag = !FaceConfig.AIR.equals(filter.tag());
        if (!hasGases && !hasTag) return true;

        boolean match = (hasGases && resource.typeHolder().unwrapKey()
                .map(ResourceKey::identifier)
                .filter(filter.gases()::contains)
                .isPresent())
                || (hasTag && resource.typeHolder().is(gasTag(filter.tag())));
        return filter.inverted() != match;
    }

    private static TagKey<Chemical> gasTag(Identifier id) {
        return GAS_TAGS.computeIfAbsent(id, key -> TagKey.create(MekanismAPI.CHEMICAL_REGISTRY_NAME, key));
    }

    private static final class Collector implements GasSupport.Collector {
        @Override
        public void collect(
                ServerLevel level,
                CableBlockEntity cable,
                Direction face,
                BlockPos targetPos,
                Direction targetSide,
                FaceConfig config,
                BlockPos extractorPos,
                boolean enabled,
                FaceConfig.Mode mode,
                int distance,
                int hops,
                List<CableNetwork.Endpoint<?>> extracts,
                List<CableNetwork.Endpoint<?>> inserts) {
            if (!enabled) return;
            if (cable.getCableType() != CableType.GAS && cable.getCableType() != CableType.UNIVERSAL) {
                return;
            }
            if (distance > hops) return;
            if (mode == FaceConfig.Mode.EXTRACT && !cable.getBlockPos().equals(extractorPos)) return;

            BlockCapabilityCache<ResourceHandler<ChemicalResource>, @Nullable Direction> cache =
                    BlockCapabilityCache.create(CHEMICAL_CAPABILITY, level, targetPos, targetSide);
            if (cache.getCapability() == null) return;

            CableNetwork.Endpoint<ResourceHandler<ChemicalResource>> endpoint =
                    new CableNetwork.Endpoint<>(cable.getBlockPos(), face, targetPos, cache, config, false, distance);
            (mode == FaceConfig.Mode.EXTRACT ? extracts : inserts).add(endpoint);
        }
    }

    private static final class Transfer implements GasSupport.Transfer {
        @Override
        public void run(
                ServerLevel level,
                CableBlockEntity extractor,
                CableNetwork network,
                long gameTime,
                Map<BlockPos, Boolean> powered) {
            CableNetworkTransfer.runExternal(level, extractor, network, gameTime, powered,
                    castEndpoints(network.gasExtracts()), castEndpoints(network.gasInserts()), GAS_OPS);
        }
    }

    private static final class Probe implements GasSupport.Probe {
        @Override
        public boolean hasCapability(Level level, BlockPos pos, Direction side) {
            return level.getCapability(CHEMICAL_CAPABILITY, pos, side) != null;
        }
    }

    @SuppressWarnings("unchecked")
    private static List<CableNetwork.Endpoint<ResourceHandler<ChemicalResource>>> castEndpoints(
            List<CableNetwork.Endpoint<?>> endpoints) {
        List<CableNetwork.Endpoint<ResourceHandler<ChemicalResource>>> result = new ArrayList<>(endpoints.size());
        for (CableNetwork.Endpoint<?> endpoint : endpoints) {
            result.add((CableNetwork.Endpoint<ResourceHandler<ChemicalResource>>) endpoint);
        }
        return result;
    }
}
