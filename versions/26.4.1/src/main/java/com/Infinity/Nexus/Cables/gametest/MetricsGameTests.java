package com.Infinity.Nexus.Cables.gametest;

import com.Infinity.Nexus.Cables.components.CableType;
import com.Infinity.Nexus.Cables.metrics.MetricsData;
import com.Infinity.Nexus.Cables.metrics.MetricsManager;
import com.Infinity.Nexus.Cables.metrics.MetricsSnapshot;
import com.Infinity.Nexus.InfinityNexusCables;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInstance;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.server.loading.ServerModLoader;

public final class MetricsGameTests {
    private static final Identifier ENVIRONMENT_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "metrics");
    private static final Identifier RECORD_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "metrics_record");
    private static final Identifier HOPS_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "metrics_hops");
    private static final Identifier CODEC_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "metrics_codec");
    private static final Identifier RESET_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "metrics_reset");
    private static final Identifier STORAGE_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "metrics_storage");
    private static final Identifier SLOW_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "metrics_slow_processes");

    private MetricsGameTests() {
    }

    public static void register(RegisterGameTestsEvent event) {
        if (!ServerModLoader.isGameTestServer()) {
            return;
        }
        Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(
                ENVIRONMENT_ID, new TestEnvironmentDefinition.AllOf());
        event.registerTest(RECORD_TEST_ID, new MetricsTest(Case.RECORD, new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(HOPS_TEST_ID, new MetricsTest(Case.HOPS, new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(CODEC_TEST_ID, new MetricsTest(Case.CODEC, new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(RESET_TEST_ID, new MetricsTest(Case.RESET, new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(STORAGE_TEST_ID, new MetricsTest(Case.STORAGE, new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(SLOW_TEST_ID, new MetricsTest(Case.SLOW, new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
    }

    private enum Case { RECORD, HOPS, CODEC, RESET, STORAGE, SLOW }

    private static final class MetricsTest extends GameTestInstance {
        private final Case testCase;

        private MetricsTest(Case testCase, TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
            this.testCase = testCase;
        }

        @Override
        public void run(GameTestHelper helper) {
            switch (this.testCase) {
                case RECORD -> runRecord(helper);
                case HOPS -> runHops(helper);
                case CODEC -> runCodec(helper);
                case RESET -> runReset(helper);
                case STORAGE -> runStorage(helper);
                case SLOW -> runSlowProcesses(helper);
            }
        }

        private static void runRecord(GameTestHelper helper) {
            MetricsData data = new MetricsData();
            data.record(CableType.ITEM, 64, 1_000L, 5);
            data.record(CableType.ITEM, 0, 500L, 5);

            MetricsSnapshot.Stats stats = data.snapshot().channel(CableType.ITEM).stats();
            helper.assertTrue(stats.attempts() == 2L, "two item attempts");
            helper.assertTrue(stats.operations() == 1L, "one successful item operation");
            helper.assertTrue(stats.amount() == 64L, "item amount");
            helper.assertTrue(stats.averageNanos() == 1_000L, "item average latency");
            helper.assertTrue(data.snapshot().lastActivityEpochMillis() > 0L, "last activity set");
            helper.succeed();
        }

        private static void runHops(GameTestHelper helper) {
            helper.assertTrue(MetricsData.hopBucket(8) == 0, "8 hops is short");
            helper.assertTrue(MetricsData.hopBucket(9) == 1, "9 hops is medium");
            helper.assertTrue(MetricsData.hopBucket(32) == 1, "32 hops is medium");
            helper.assertTrue(MetricsData.hopBucket(33) == 2, "33 hops is long");
            helper.assertTrue(MetricsData.hopBucket(64) == 2, "64 hops is long");
            helper.assertTrue(MetricsData.hopBucket(65) == 3, "65 hops is extreme");

            MetricsData data = new MetricsData();
            data.record(CableType.FLUID, 8, 100L, 4);
            data.record(CableType.FLUID, 16, 200L, 20);
            data.record(CableType.FLUID, 32, 300L, 64);
            data.record(CableType.FLUID, 64, 400L, 65);

            MetricsSnapshot.ChannelStats fluid = data.snapshot().channel(CableType.FLUID);
            helper.assertTrue(fluid.stats().operations() == 4L, "four fluid operations");
            helper.assertTrue(fluid.stats().amount() == 120L, "fluid amount");
            helper.assertTrue(fluid.hop(0).operations() == 1L, "short hop operation");
            helper.assertTrue(fluid.hop(1).amount() == 16L, "medium hop amount");
            helper.assertTrue(fluid.hop(2).amount() == 32L, "long hop amount");
            helper.assertTrue(fluid.hop(3).amount() == 64L, "extreme hop amount");
            helper.assertTrue(data.snapshot().hop(3).averageNanos() == 400L, "global extreme hop latency");
            helper.succeed();
        }

        private static void runCodec(GameTestHelper helper) {
            MetricsData data = new MetricsData();
            data.record(CableType.ENERGY, 1_000, 2_500L, 10);
            data.record(CableType.ENERGY, 0, 100L, 10);
            data.record(CableType.ENERGY, 0, 3_000L, 10,
                    helper.getLevel().dimension(), new BlockPos(7, 8, 9), Direction.NORTH);

            var encoded = MetricsData.CODEC.encodeStart(JsonOps.INSTANCE, data).getOrThrow();
            MetricsData decoded = MetricsData.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
            MetricsSnapshot.ChannelStats energy = decoded.snapshot().channel(CableType.ENERGY);

            helper.assertTrue(energy.stats().attempts() == 3L, "codec attempts");
            helper.assertTrue(energy.stats().operations() == 1L, "codec operations");
            helper.assertTrue(energy.stats().amount() == 1_000L, "codec amount");
            helper.assertTrue(energy.stats().averageNanos() == 2_500L, "codec latency");
            helper.assertTrue(energy.hop(1).operations() == 1L, "codec channel hop");
            helper.assertTrue(decoded.snapshot().slowProcesses().size() == 1, "codec slow process");
            MetricsSnapshot.SlowProcess process = decoded.snapshot().slowProcesses().getFirst();
            helper.assertTrue(process.nanos() == 3_000L, "codec slow process latency");
            helper.assertTrue(process.pos().equals(new BlockPos(7, 8, 9)), "codec slow process position");
            helper.assertTrue(process.face() == Direction.NORTH, "codec slow process face");
            helper.assertTrue(process.dimension().equals(helper.getLevel().dimension().identifier()),
                    "codec slow process dimension");
            helper.assertTrue(decoded.snapshot().lastActivityEpochMillis()
                    == data.snapshot().lastActivityEpochMillis(), "codec last activity");
            helper.succeed();
        }

        private static void runStorage(GameTestHelper helper) {
            MetricsData data = MetricsManager.get(helper.getLevel());
            data.reset();
            data.record(CableType.ENERGY, 250, 750L, 3);

            MetricsData stored = MetricsManager.get(helper.getLevel());
            helper.assertTrue(stored == data, "same metrics storage instance");
            helper.assertTrue(stored.snapshot().channel(CableType.ENERGY).stats().amount() == 250L,
                    "stored energy amount");
            data.reset();
            helper.succeed();
        }

        private static void runSlowProcesses(GameTestHelper helper) {
            MetricsData data = new MetricsData();
            var dimension = helper.getLevel().dimension();
            for (int index = 1; index <= 90; index++) {
                data.record(CableType.ITEM, 1, index * 100L, index,
                        dimension, new BlockPos(index, 64, 0), Direction.UP);
            }

            MetricsSnapshot snapshot = data.snapshot();
            helper.assertTrue(snapshot.slowProcesses().size() == MetricsSnapshot.MAX_SLOW_PROCESSES,
                    "slow process limit");
            helper.assertTrue(snapshot.slowWindowElapsedMillis() >= 0L
                    && snapshot.slowWindowElapsedMillis() <= MetricsSnapshot.SLOW_PROCESS_WINDOW_MS,
                    "slow window elapsed range");
            helper.assertTrue(snapshot.slowProcesses().getFirst().nanos() == 9_000L,
                    "slowest process first");
            helper.assertTrue(snapshot.slowProcesses().getLast().nanos() == 1_100L,
                    "slow process tail trimmed");

            data.record(CableType.ITEM, 1, 50L, 1, dimension, new BlockPos(100, 64, 0), Direction.UP);
            helper.assertTrue(data.snapshot().slowProcesses().getLast().nanos() == 1_100L,
                    "fast process does not enter");

            data.record(CableType.ITEM, 1, 50L, 1, dimension, new BlockPos(90, 64, 0), Direction.UP);
            snapshot = data.snapshot();
            helper.assertTrue(snapshot.slowProcesses().size() == MetricsSnapshot.MAX_SLOW_PROCESSES,
                    "same face lower sample keeps limit");
            helper.assertTrue(snapshot.slowProcesses().getFirst().nanos() == 9_000L,
                    "same face lower sample does not replace maximum");

            data.record(CableType.ITEM, 1, 9_500L, 1, dimension, new BlockPos(90, 64, 0), Direction.UP);
            snapshot = data.snapshot();
            helper.assertTrue(snapshot.slowProcesses().getFirst().nanos() == 9_500L,
                    "same face higher sample replaces maximum");
            helper.assertTrue(snapshot.slowProcesses().getLast().nanos() == 1_100L,
                    "same face replacement does not trim tail");
            helper.assertTrue(snapshot.slowProcesses().stream()
                    .filter(process -> process.pos().equals(new BlockPos(90, 64, 0))
                            && process.face() == Direction.UP)
                    .count() == 1L, "same face is deduplicated");

            data.record(CableType.ITEM, 1, 8_500L, 1, dimension, new BlockPos(90, 64, 0), Direction.NORTH);
            snapshot = data.snapshot();
            helper.assertTrue(snapshot.slowProcesses().stream()
                    .filter(process -> process.pos().equals(new BlockPos(90, 64, 0)))
                    .count() == 2L, "different faces are separate");
            helper.assertTrue(snapshot.slowProcesses().getLast().nanos() == 1_200L,
                    "different face trims tail");

            data.record(CableType.ITEM, 1, 10_000L, 1, dimension, new BlockPos(101, 64, 0), Direction.UP);
            snapshot = data.snapshot();
            helper.assertTrue(snapshot.slowProcesses().getFirst().nanos() == 10_000L,
                    "new slowest process first");
            helper.assertTrue(snapshot.slowProcesses().getLast().nanos() == 1_300L,
                    "slow process tail replaced");
            helper.assertTrue(data.hasSlowProcessAt(dimension, new BlockPos(101, 64, 0)),
                    "slow process position lookup");
            MetricsSnapshot expired = data.snapshotAt(System.currentTimeMillis()
                    + MetricsData.SLOW_PROCESS_WINDOW_MS + 1_000L);
            helper.assertTrue(expired.slowProcesses().isEmpty(), "slow process window expiry");
            helper.assertTrue(expired.slowWindowElapsedMillis() == 0L,
                    "expired slow window elapsed reset");
            data.reset();
            helper.assertTrue(data.snapshot().slowProcesses().isEmpty(), "reset slow processes");
            helper.succeed();
        }

        private static void runReset(GameTestHelper helper) {
            MetricsData data = new MetricsData();
            for (CableType channel : CableType.TRANSFER) {
                data.record(channel, 10, 1_000L, 12);
            }
            data.reset();

            MetricsSnapshot snapshot = data.snapshot();
            helper.assertTrue(snapshot.total().attempts() == 0L, "reset attempts");
            helper.assertTrue(snapshot.total().operations() == 0L, "reset operations");
            helper.assertTrue(snapshot.total().amount() == 0L, "reset amount");
            helper.assertTrue(snapshot.total().nanos() == 0L, "reset latency");
            helper.assertTrue(snapshot.lastActivityEpochMillis() == 0L, "reset last activity");
            helper.succeed();
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("metrics: " + this.testCase.name().toLowerCase());
        }
    }
}
