package com.Infinity.Nexus.Cables.metrics;

import com.Infinity.Nexus.Cables.components.CableType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.List;

public final class MetricsData extends SavedData {
    public static final int SHORT_HOP_MAX = 8;
    public static final int MEDIUM_HOP_MAX = 32;
    public static final int LONG_HOP_MAX = 64;
    public static final long SLOW_PROCESS_WINDOW_MS = MetricsSnapshot.SLOW_PROCESS_WINDOW_MS;

    private static final Codec<CableType> CHANNEL_CODEC = Codec.STRING.xmap(CableType::valueOf, CableType::name);
    private static final Codec<ResourceKey<Level>> DIMENSION_CODEC = Identifier.CODEC.xmap(
            id -> ResourceKey.create(Registries.DIMENSION, id),
            ResourceKey::identifier);
    private static final Codec<MetricsSnapshot.Stats> STATS_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.optionalFieldOf("attempts", 0L).forGetter(MetricsSnapshot.Stats::attempts),
            Codec.LONG.optionalFieldOf("operations", 0L).forGetter(MetricsSnapshot.Stats::operations),
            Codec.LONG.optionalFieldOf("amount", 0L).forGetter(MetricsSnapshot.Stats::amount),
            Codec.LONG.optionalFieldOf("nanos", 0L).forGetter(MetricsSnapshot.Stats::nanos)
    ).apply(instance, MetricsSnapshot.Stats::new));
    private static final Codec<HopEntry> HOP_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("bucket").forGetter(HopEntry::bucket),
            STATS_CODEC.fieldOf("stats").forGetter(HopEntry::stats)
    ).apply(instance, HopEntry::new));
    private static final Codec<ChannelEntry> ENTRY_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            CHANNEL_CODEC.fieldOf("channel").forGetter(ChannelEntry::channel),
            STATS_CODEC.fieldOf("stats").forGetter(ChannelEntry::stats),
            HOP_CODEC.listOf().optionalFieldOf("hops", List.of()).forGetter(ChannelEntry::hops)
    ).apply(instance, ChannelEntry::new));
    private static final Codec<SlowProcess> SLOW_PROCESS_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            CHANNEL_CODEC.fieldOf("channel").forGetter(SlowProcess::channel),
            Codec.LONG.fieldOf("nanos").forGetter(SlowProcess::nanos),
            Codec.INT.optionalFieldOf("moved", 0).forGetter(SlowProcess::moved),
            Codec.INT.optionalFieldOf("distance", 0).forGetter(SlowProcess::distance),
            DIMENSION_CODEC.fieldOf("dimension").forGetter(SlowProcess::dimension),
            BlockPos.CODEC.fieldOf("pos").forGetter(SlowProcess::pos),
            Direction.CODEC.optionalFieldOf("face", Direction.UP).forGetter(SlowProcess::face),
            Codec.LONG.optionalFieldOf("timestamp", 0L).forGetter(SlowProcess::timestamp)
    ).apply(instance, SlowProcess::new));

    public static final Codec<MetricsData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ENTRY_CODEC.listOf().optionalFieldOf("channels", List.of()).forGetter(MetricsData::entries),
            HOP_CODEC.listOf().optionalFieldOf("hops", List.of()).forGetter(MetricsData::hops),
            SLOW_PROCESS_CODEC.listOf().optionalFieldOf("slow_processes", List.of())
                    .forGetter(MetricsData::slowProcessEntries),
            Codec.LONG.optionalFieldOf("last_activity", 0L).forGetter(MetricsData::lastActivityEpochMillis)
    ).apply(instance, MetricsData::new));

    public static final SavedDataType<MetricsData> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath("infinity_nexus_cables", "cable_metrics"),
            MetricsData::new,
            CODEC);

    private final long[] attempts = new long[CableType.values().length];
    private final long[] operations = new long[CableType.values().length];
    private final long[] amount = new long[CableType.values().length];
    private final long[] nanos = new long[CableType.values().length];
    private final long[] hopOperations = new long[MetricsSnapshot.HOP_BUCKETS];
    private final long[] hopAmount = new long[MetricsSnapshot.HOP_BUCKETS];
    private final long[] hopNanos = new long[MetricsSnapshot.HOP_BUCKETS];
    private final long[][] channelHopOperations = new long[CableType.values().length][MetricsSnapshot.HOP_BUCKETS];
    private final long[][] channelHopAmount = new long[CableType.values().length][MetricsSnapshot.HOP_BUCKETS];
    private final long[][] channelHopNanos = new long[CableType.values().length][MetricsSnapshot.HOP_BUCKETS];
    private final List<SlowProcess> slowProcesses = new ArrayList<>(MetricsSnapshot.MAX_SLOW_PROCESSES);
    private long lastActivityEpochMillis;

    public MetricsData() {
    }

    private MetricsData(
            List<ChannelEntry> entries,
            List<HopEntry> hops,
            List<SlowProcess> slowProcesses,
            long lastActivityEpochMillis) {
        for (ChannelEntry entry : entries) {
            CableType channel = entry.channel();
            if (!CableType.TRANSFER.contains(channel)) {
                continue;
            }
            int index = channel.ordinal();
            attempts[index] = entry.stats().attempts();
            operations[index] = entry.stats().operations();
            amount[index] = entry.stats().amount();
            nanos[index] = entry.stats().nanos();
            for (HopEntry hop : entry.hops()) {
                if (hop.bucket() < 0 || hop.bucket() >= MetricsSnapshot.HOP_BUCKETS) {
                    continue;
                }
                channelHopOperations[index][hop.bucket()] = hop.stats().operations();
                channelHopAmount[index][hop.bucket()] = hop.stats().amount();
                channelHopNanos[index][hop.bucket()] = hop.stats().nanos();
            }
        }
        for (HopEntry entry : hops) {
            if (entry.bucket() < 0 || entry.bucket() >= MetricsSnapshot.HOP_BUCKETS) {
                continue;
            }
            hopOperations[entry.bucket()] = entry.stats().operations();
            hopAmount[entry.bucket()] = entry.stats().amount();
            hopNanos[entry.bucket()] = entry.stats().nanos();
        }
        long cutoff = System.currentTimeMillis() - SLOW_PROCESS_WINDOW_MS;
        this.slowProcesses.addAll(slowProcesses.stream()
                .filter(process -> process.nanos() >= 0L && process.timestamp() >= cutoff)
                .sorted((first, second) -> Long.compare(second.nanos(), first.nanos()))
                .limit(MetricsSnapshot.MAX_SLOW_PROCESSES)
                .toList());
        this.lastActivityEpochMillis = lastActivityEpochMillis;
    }

    public void record(CableType channel, int moved, long elapsedNanos, int distance) {
        record(channel, moved, elapsedNanos, distance, null, null, null);
    }

    public void record(
            CableType channel,
            int moved,
            long elapsedNanos,
            int distance,
            ResourceKey<Level> dimension,
            BlockPos cablePos) {
        record(channel, moved, elapsedNanos, distance, dimension, cablePos, Direction.UP);
    }

    public void record(
            CableType channel,
            int moved,
            long elapsedNanos,
            int distance,
            ResourceKey<Level> dimension,
            BlockPos cablePos,
            Direction face) {
        if (!CableType.TRANSFER.contains(channel)) {
            return;
        }

        int index = channel.ordinal();
        long elapsed = Math.max(0L, elapsedNanos);
        attempts[index]++;
        lastActivityEpochMillis = System.currentTimeMillis();
        if (moved > 0) {
            operations[index]++;
            amount[index] += moved;
            nanos[index] += elapsed;

            int bucket = hopBucket(distance);
            hopOperations[bucket]++;
            hopAmount[bucket] += moved;
            hopNanos[bucket] += elapsed;
            channelHopOperations[index][bucket]++;
            channelHopAmount[index][bucket] += moved;
            channelHopNanos[index][bucket] += elapsed;
        }
        if (dimension != null && cablePos != null && face != null) {
            offerSlowProcess(channel, moved, elapsed, distance, dimension, cablePos, face);
        }
        setDirty();
    }

    public void reset() {
        java.util.Arrays.fill(attempts, 0L);
        java.util.Arrays.fill(operations, 0L);
        java.util.Arrays.fill(amount, 0L);
        java.util.Arrays.fill(nanos, 0L);
        java.util.Arrays.fill(hopOperations, 0L);
        java.util.Arrays.fill(hopAmount, 0L);
        java.util.Arrays.fill(hopNanos, 0L);
        for (int index = 0; index < CableType.values().length; index++) {
            java.util.Arrays.fill(channelHopOperations[index], 0L);
            java.util.Arrays.fill(channelHopAmount[index], 0L);
            java.util.Arrays.fill(channelHopNanos[index], 0L);
        }
        slowProcesses.clear();
        lastActivityEpochMillis = 0L;
        setDirty();
    }

    public MetricsSnapshot snapshot() {
        return snapshotAt(System.currentTimeMillis());
    }

    public MetricsSnapshot snapshotAt(long now) {
        List<MetricsSnapshot.ChannelStats> channels = new ArrayList<>(CableType.TRANSFER.size());
        long totalAttempts = 0L;
        long totalOperations = 0L;
        long totalAmount = 0L;
        long totalNanos = 0L;
        for (CableType channel : CableType.TRANSFER) {
            int index = channel.ordinal();
            MetricsSnapshot.Stats stats = stats(
                    attempts[index],
                    operations[index],
                    amount[index],
                    nanos[index]);
            channels.add(new MetricsSnapshot.ChannelStats(channel, stats, channelHops(index)));
            totalAttempts += stats.attempts();
            totalOperations += stats.operations();
            totalAmount += stats.amount();
            totalNanos += stats.nanos();
        }

        List<MetricsSnapshot.HopStats> hops = new ArrayList<>(MetricsSnapshot.HOP_BUCKETS);
        for (int bucket = 0; bucket < MetricsSnapshot.HOP_BUCKETS; bucket++) {
            hops.add(new MetricsSnapshot.HopStats(bucket, stats(
                    hopOperations[bucket],
                    hopOperations[bucket],
                    hopAmount[bucket],
                    hopNanos[bucket])));
        }

        long cutoff = now - SLOW_PROCESS_WINDOW_MS;
        long oldestSlowTimestamp = Long.MAX_VALUE;
        List<MetricsSnapshot.SlowProcess> processes = new ArrayList<>(slowProcesses.size());
        for (SlowProcess process : slowProcesses) {
            if (process.timestamp() < cutoff) {
                continue;
            }
            oldestSlowTimestamp = Math.min(oldestSlowTimestamp, process.timestamp());
            processes.add(new MetricsSnapshot.SlowProcess(
                    process.channel(),
                    process.nanos(),
                    process.moved(),
                    process.distance(),
                    process.dimension().identifier(),
                    process.pos(),
                    process.face()));
        }
        long slowWindowElapsed = oldestSlowTimestamp == Long.MAX_VALUE
                ? 0L
                : Math.max(0L, Math.min(SLOW_PROCESS_WINDOW_MS, now - oldestSlowTimestamp));

        MetricsSnapshot.Stats total = stats(totalAttempts, totalOperations, totalAmount, totalNanos);
        return new MetricsSnapshot(total, channels, hops, processes, slowWindowElapsed, lastActivityEpochMillis);
    }

    public static int hopBucket(int distance) {
        if (distance <= SHORT_HOP_MAX) {
            return 0;
        }
        if (distance <= MEDIUM_HOP_MAX) {
            return 1;
        }
        return distance <= LONG_HOP_MAX ? 2 : 3;
    }

    public boolean hasSlowProcessAt(ResourceKey<Level> dimension, BlockPos pos) {
        long cutoff = System.currentTimeMillis() - SLOW_PROCESS_WINDOW_MS;
        for (SlowProcess process : slowProcesses) {
            if (process.timestamp() >= cutoff
                    && process.dimension().equals(dimension)
                    && process.pos().equals(pos)) {
                return true;
            }
        }
        return false;
    }

    public long lastActivityEpochMillis() {
        return lastActivityEpochMillis;
    }

    private List<ChannelEntry> entries() {
        List<ChannelEntry> entries = new ArrayList<>(CableType.TRANSFER.size());
        for (CableType channel : CableType.TRANSFER) {
            int index = channel.ordinal();
            entries.add(new ChannelEntry(channel, stats(
                    attempts[index],
                    operations[index],
                    amount[index],
                    nanos[index]), channelHopEntries(index)));
        }
        return entries;
    }

    private List<HopEntry> hops() {
        List<HopEntry> hops = new ArrayList<>(MetricsSnapshot.HOP_BUCKETS);
        for (int bucket = 0; bucket < MetricsSnapshot.HOP_BUCKETS; bucket++) {
            hops.add(new HopEntry(bucket, stats(
                    hopOperations[bucket],
                    hopOperations[bucket],
                    hopAmount[bucket],
                    hopNanos[bucket])));
        }
        return hops;
    }

    private List<SlowProcess> slowProcessEntries() {
        return List.copyOf(slowProcesses);
    }

    private void offerSlowProcess(
            CableType channel,
            int moved,
            long nanos,
            int distance,
            ResourceKey<Level> dimension,
            BlockPos pos,
            Direction face) {
        long now = System.currentTimeMillis();
        long cutoff = now - SLOW_PROCESS_WINDOW_MS;
        slowProcesses.removeIf(process -> process.timestamp() < cutoff);

        for (int index = 0; index < slowProcesses.size(); index++) {
            SlowProcess existing = slowProcesses.get(index);
            if (existing.dimension().equals(dimension)
                    && existing.pos().equals(pos)
                    && existing.face() == face) {
                if (nanos <= existing.nanos()) {
                    return;
                }
                slowProcesses.remove(index);
                break;
            }
        }

        if (slowProcesses.size() >= MetricsSnapshot.MAX_SLOW_PROCESSES
                && nanos <= slowProcesses.get(slowProcesses.size() - 1).nanos()) {
            return;
        }

        SlowProcess process = new SlowProcess(
                channel, nanos, moved, distance, dimension, pos, face, now);
        int index = 0;
        while (index < slowProcesses.size() && slowProcesses.get(index).nanos() >= nanos) {
            index++;
        }
        slowProcesses.add(index, process);
        if (slowProcesses.size() > MetricsSnapshot.MAX_SLOW_PROCESSES) {
            slowProcesses.remove(MetricsSnapshot.MAX_SLOW_PROCESSES);
        }
    }

    private List<MetricsSnapshot.HopStats> channelHops(int index) {
        List<MetricsSnapshot.HopStats> result = new ArrayList<>(MetricsSnapshot.HOP_BUCKETS);
        for (int bucket = 0; bucket < MetricsSnapshot.HOP_BUCKETS; bucket++) {
            result.add(new MetricsSnapshot.HopStats(bucket, stats(
                    channelHopOperations[index][bucket],
                    channelHopOperations[index][bucket],
                    channelHopAmount[index][bucket],
                    channelHopNanos[index][bucket])));
        }
        return result;
    }

    private List<HopEntry> channelHopEntries(int index) {
        List<HopEntry> result = new ArrayList<>(MetricsSnapshot.HOP_BUCKETS);
        for (int bucket = 0; bucket < MetricsSnapshot.HOP_BUCKETS; bucket++) {
            result.add(new HopEntry(bucket, stats(
                    channelHopOperations[index][bucket],
                    channelHopOperations[index][bucket],
                    channelHopAmount[index][bucket],
                    channelHopNanos[index][bucket])));
        }
        return result;
    }

    private static MetricsSnapshot.Stats stats(long attempts, long operations, long amount, long nanos) {
        return new MetricsSnapshot.Stats(attempts, operations, amount, nanos);
    }

    private record ChannelEntry(CableType channel, MetricsSnapshot.Stats stats, List<HopEntry> hops) {
    }

    private record HopEntry(int bucket, MetricsSnapshot.Stats stats) {
    }

    private record SlowProcess(
            CableType channel,
            long nanos,
            int moved,
            int distance,
            ResourceKey<Level> dimension,
            BlockPos pos,
            Direction face,
            long timestamp) {
    }
}
