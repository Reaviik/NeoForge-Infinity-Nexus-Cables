package com.Infinity.Nexus.Cables.metrics;

import com.Infinity.Nexus.Cables.components.CableType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;

import java.util.List;

public record MetricsSnapshot(
        Stats total,
        List<ChannelStats> channels,
        List<HopStats> hops,
        List<SlowProcess> slowProcesses,
        long slowWindowElapsedMillis,
        long lastActivityEpochMillis) {
    public static final int HOP_BUCKETS = 4;
    public static final int MAX_SLOW_PROCESSES = 80;
    public static final long SLOW_PROCESS_WINDOW_MS = 10L * 60L * 1000L;

    public MetricsSnapshot {
        channels = List.copyOf(channels);
        hops = List.copyOf(hops);
        slowProcesses = List.copyOf(slowProcesses);
    }

    public ChannelStats channel(CableType type) {
        for (ChannelStats entry : channels) {
            if (entry.channel() == type) {
                return entry;
            }
        }
        return new ChannelStats(type, Stats.EMPTY, List.of());
    }

    public Stats hop(int bucket) {
        for (HopStats entry : hops) {
            if (entry.bucket() == bucket) {
                return entry.stats();
            }
        }
        return Stats.EMPTY;
    }

    public record Stats(long attempts, long operations, long amount, long nanos) {
        public static final Stats EMPTY = new Stats(0, 0, 0, 0);

        public long averageNanos() {
            return operations > 0 ? nanos / operations : 0;
        }

        public double successRate() {
            return attempts > 0 ? (double) operations / attempts : 0.0;
        }
    }

    public record ChannelStats(CableType channel, Stats stats, List<HopStats> hops) {
        public ChannelStats {
            hops = List.copyOf(hops);
        }

        public Stats hop(int bucket) {
            for (HopStats entry : hops) {
                if (entry.bucket() == bucket) {
                    return entry.stats();
                }
            }
            return Stats.EMPTY;
        }
    }

    public record HopStats(int bucket, Stats stats) {
    }

    public record SlowProcess(
            CableType channel,
            long nanos,
            int moved,
            int distance,
            Identifier dimension,
            BlockPos pos,
            Direction face) {
    }
}
