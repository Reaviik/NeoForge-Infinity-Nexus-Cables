package com.Infinity.Nexus.Cables.network;

import com.Infinity.Nexus.Cables.blocks.CableBlockEntity;
import com.Infinity.Nexus.Cables.components.FaceConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.InvocationTargetException;
import java.util.List;
import java.util.Map;

public final class GasSupport {
    private static final String INTEGRATION = "com.Infinity.Nexus.Cables.compat.mekanism.MekanismGas";
    private static final Logger LOGGER = LoggerFactory.getLogger("infinity_nexus_cables/gas");

    private static Collector collector;
    private static Transfer transfer;
    private static Probe probe;

    private GasSupport() {}

    public static void load() {
        if (!ModList.get().isLoaded("mekanism")) {
            LOGGER.debug("Mekanism not present; gas cables will be inert");
            return;
        }

        try {
            Class.forName(INTEGRATION, true, GasSupport.class.getClassLoader())
                    .getMethod("install")
                    .invoke(null);
            LOGGER.info("Mekanism gas integration loaded");
        } catch (InvocationTargetException exception) {
            LOGGER.warn("Mekanism gas integration failed to initialize", exception.getCause());
        } catch (ReflectiveOperationException | LinkageError exception) {
            LOGGER.warn("Mekanism gas integration is unavailable", exception);
        }
    }

    public static boolean isAvailable() {
        return collector != null;
    }

    public static void install(Collector gasCollector, Transfer gasTransfer, Probe gasProbe) {
        collector = gasCollector;
        transfer = gasTransfer;
        probe = gasProbe;
    }

    public static boolean hasCapability(Level level, BlockPos pos, Direction side) {
        return probe != null && probe.hasCapability(level, pos, side);
    }

    public static void collect(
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
        if (collector != null) {
            collector.collect(level, cable, face, targetPos, targetSide, config, extractorPos, enabled, mode,
                    distance, hops, extracts, inserts);
        }
    }

    public static void runTransfer(
            ServerLevel level,
            CableBlockEntity extractor,
            CableNetwork network,
            long gameTime,
            Map<BlockPos, Boolean> powered) {
        if (transfer != null) {
            transfer.run(level, extractor, network, gameTime, powered);
        }
    }

    public interface Collector {
        void collect(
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
                List<CableNetwork.Endpoint<?>> inserts);
    }

    public interface Transfer {
        void run(
                ServerLevel level,
                CableBlockEntity extractor,
                CableNetwork network,
                long gameTime,
                Map<BlockPos, Boolean> powered);
    }

    public interface Probe {
        boolean hasCapability(Level level, BlockPos pos, Direction side);
    }
}
