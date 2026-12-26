package com.Infinity.Nexus.Cables.gametest;

import com.Infinity.Nexus.Cables.blocks.CableBlock;
import com.Infinity.Nexus.Cables.blocks.CableBlockEntity;
import com.Infinity.Nexus.Cables.blocks.ModBlocks;
import com.Infinity.Nexus.Cables.components.CableTier;
import com.Infinity.Nexus.Cables.components.CableType;
import com.Infinity.Nexus.Cables.components.FaceConfig;
import com.Infinity.Nexus.Cables.network.RedstoneNetworkManager;
import com.Infinity.Nexus.InfinityNexusCables;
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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.server.loading.ServerModLoader;

import java.util.List;

public final class RedstoneGameTests {
    private static final Identifier ENVIRONMENT_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "redstone");
    private static final Identifier TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "redstone_outputs");
    private static final Identifier PULSE_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "redstone_pulse");
    private static final Identifier EXTRACT_PULSE_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "redstone_extract_pulse");
    private static final Identifier EXTRACT_FLIP_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "redstone_extract_flip");
    private static final BlockPos CABLE = new BlockPos(1, 1, 1);
    private static final BlockPos ADJACENT_CABLE = CABLE.east();
    private static final BlockPos SOURCE = CABLE.west();
    private static final BlockPos TARGET = ADJACENT_CABLE.south();

    private RedstoneGameTests() {
    }

    public static void register(RegisterGameTestsEvent event) {
        if (!ServerModLoader.isGameTestServer()) {
            return;
        }
        Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(
                ENVIRONMENT_ID, new TestEnvironmentDefinition.AllOf());
        event.registerTest(TEST_ID, new RedstoneOutputsTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(PULSE_TEST_ID, new RedstonePulseTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(EXTRACT_PULSE_TEST_ID, new RedstoneExtractPulseTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(EXTRACT_FLIP_TEST_ID, new RedstoneExtractFlipTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
    }

    private static final class RedstoneOutputsTest extends GameTestInstance {
        private RedstoneOutputsTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public void run(GameTestHelper helper) {
            CableBlockEntity cable = placeCable(helper, CABLE);
            CableBlockEntity adjacent = placeCable(helper, ADJACENT_CABLE);
            helper.setBlock(SOURCE, Blocks.REDSTONE_BLOCK);
            helper.setBlock(TARGET, Blocks.REDSTONE_LAMP);

            FaceConfig.RedstoneChannel extract = cable.getFaceConfig(Direction.WEST).redstone()
                    .withMode(FaceConfig.Mode.EXTRACT);
            cable.setFaceConfig(Direction.WEST, cable.getFaceConfig(Direction.WEST).withRedstone(extract));
            FaceConfig.RedstoneChannel insert = adjacent.getFaceConfig(Direction.SOUTH).redstone()
                    .withMode(FaceConfig.Mode.INSERT);
            adjacent.setFaceConfig(Direction.SOUTH,
                    adjacent.getFaceConfig(Direction.SOUTH).withRedstone(insert));

            CableBlock.updateConnections(helper.getLevel(), helper.absolutePos(CABLE), cable.getBlockState());
            CableBlock.updateConnections(helper.getLevel(), helper.absolutePos(ADJACENT_CABLE),
                    adjacent.getBlockState());

            List<RedstoneNetworkManager.Connection> outputs =
                    RedstoneNetworkManager.collectOutputs(helper.getLevel(), helper.absolutePos(CABLE));
            helper.assertValueEqual(outputs.size(), 1, "redstone network output count");
            helper.assertValueEqual(outputs.getFirst().targetPos(), helper.absolutePos(TARGET),
                    "redstone output target");
            helper.assertValueEqual(outputs.getFirst().distance(), 1, "redstone output distance");

            FaceConfig.RedstoneChannel disabled = adjacent.getFaceConfig(Direction.SOUTH).redstone()
                    .withEnabled(false);
            adjacent.setFaceConfig(Direction.SOUTH,
                    adjacent.getFaceConfig(Direction.SOUTH).withRedstone(disabled));
            helper.assertTrue(RedstoneNetworkManager.collectOutputs(helper.getLevel(),
                    helper.absolutePos(CABLE)).isEmpty(), "disabled redstone faces must not be outputs");

            FaceConfig.RedstoneChannel extractOutput = disabled.withEnabled(true)
                    .withMode(FaceConfig.Mode.EXTRACT);
            adjacent.setFaceConfig(Direction.SOUTH,
                    adjacent.getFaceConfig(Direction.SOUTH).withRedstone(extractOutput));
            helper.assertTrue(RedstoneNetworkManager.collectOutputs(helper.getLevel(),
                    helper.absolutePos(CABLE)).isEmpty(), "extract faces must not be outputs");

            FaceConfig.RedstoneChannel base = adjacent.getFaceConfig(Direction.SOUTH).redstone()
                    .withEnabled(true)
                    .withMode(FaceConfig.Mode.INSERT)
                    .withTransform(FaceConfig.Transform.DIRECT);

            setRedstone(adjacent, base.withMaxAmount(5));
            RedstoneNetworkManager.getRedstoneSignal(helper.getLevel(), helper.absolutePos(CABLE));
            helper.assertValueEqual(adjacent.getSignalOutput(Direction.SOUTH), 5,
                    "network applies DIRECT cap");

            assertOutput(helper, adjacent, base.withMaxAmount(5), 15, 5, "DIRECT caps output");
            assertOutput(helper, adjacent, base.withComparator(FaceConfig.Comparator.EQUAL).withMaxAmount(15),
                    15, 15, "EQUAL matching threshold");
            assertOutput(helper, adjacent, base.withComparator(FaceConfig.Comparator.EQUAL).withMaxAmount(7),
                    15, 0, "EQUAL mismatched threshold");
            assertOutput(helper, adjacent, base.withComparator(FaceConfig.Comparator.NOT_EQUAL).withMaxAmount(15),
                    15, 0, "NOT_EQUAL matching threshold");
            assertOutput(helper, adjacent, base.withComparator(FaceConfig.Comparator.NOT_EQUAL).withMaxAmount(7),
                    15, 15, "NOT_EQUAL mismatched threshold");
            assertOutput(helper, adjacent, base.withComparator(FaceConfig.Comparator.GREATER).withMaxAmount(14),
                    15, 15, "GREATER below signal");
            assertOutput(helper, adjacent, base.withComparator(FaceConfig.Comparator.GREATER).withMaxAmount(15),
                    15, 0, "GREATER equal signal");
            assertOutput(helper, adjacent, base.withComparator(FaceConfig.Comparator.GREATER_OR_EQUAL)
                    .withMaxAmount(15), 15, 15, "GREATER_OR_EQUAL equal signal");
            assertOutput(helper, adjacent, base.withComparator(FaceConfig.Comparator.LESS).withMaxAmount(16),
                    15, 15, "LESS above signal");
            assertOutput(helper, adjacent, base.withComparator(FaceConfig.Comparator.LESS).withMaxAmount(15),
                    15, 0, "LESS equal signal");
            assertOutput(helper, adjacent, base.withComparator(FaceConfig.Comparator.LESS_OR_EQUAL)
                    .withMaxAmount(15), 15, 15, "LESS_OR_EQUAL equal signal");

            setRedstone(adjacent, base.withTransform(FaceConfig.Transform.NEGATE));
            helper.assertValueEqual(applySignal(helper, adjacent, 15), 0, "NEGATE high input");
            helper.assertValueEqual(applySignal(helper, adjacent, 0), 15, "NEGATE low input");

            setRedstone(adjacent, base.withTransform(FaceConfig.Transform.PULSE));
            helper.assertValueEqual(applySignal(helper, adjacent, 15), 0,
                    "PULSE must not fire when initialized high");
            helper.assertValueEqual(applySignal(helper, adjacent, 0), 0, "PULSE does not fire at zero");
            helper.assertValueEqual(applySignal(helper, adjacent, 15), 15, "PULSE rising edge");

            setRedstone(adjacent, base.withTransform(FaceConfig.Transform.FLIP));
            helper.assertValueEqual(applySignal(helper, adjacent, 15), 0, "FLIP initial high input");
            helper.assertValueEqual(applySignal(helper, adjacent, 0), 15, "FLIP falling edge");
            helper.assertValueEqual(applySignal(helper, adjacent, 15), 0, "FLIP rising edge");

            FaceConfig.RedstoneChannel extractBase = base.withMode(FaceConfig.Mode.EXTRACT);
            helper.assertValueEqual(extractBase.withComparator(FaceConfig.Comparator.LESS).withMaxAmount(3)
                    .filterSignal(9), 0, "EXTRACT LESS 3 blocks signal 9");
            helper.assertValueEqual(extractBase.withComparator(FaceConfig.Comparator.LESS_OR_EQUAL).withMaxAmount(3)
                    .filterSignal(9), 0, "EXTRACT LESS_OR_EQUAL 3 blocks signal 9");
            helper.assertValueEqual(extractBase.withComparator(FaceConfig.Comparator.GREATER).withMaxAmount(3)
                    .filterSignal(9), 9, "EXTRACT GREATER 3 passes signal 9");
            helper.assertValueEqual(extractBase.withComparator(FaceConfig.Comparator.DIRECT).withMaxAmount(3)
                    .filterSignal(9), 3, "EXTRACT DIRECT caps signal 9");

            setRedstone(adjacent, base);
            setExtract(cable, FaceConfig.Comparator.LESS, 3);
            helper.runAfterDelay(1, () -> {
                RedstoneNetworkManager.getRedstoneSignal(helper.getLevel(), helper.absolutePos(CABLE));
                helper.assertValueEqual(adjacent.getSignalOutput(Direction.SOUTH), 0,
                        "EXTRACT LESS 3 blocks redstone block signal");

                setExtract(cable, FaceConfig.Comparator.GREATER, 3);
                helper.runAfterDelay(1, () -> {
                    RedstoneNetworkManager.getRedstoneSignal(helper.getLevel(), helper.absolutePos(CABLE));
                    helper.assertValueEqual(adjacent.getSignalOutput(Direction.SOUTH), 15,
                            "EXTRACT GREATER 3 passes redstone block signal");
                    helper.succeed();
                });
            });
        }

        private static void assertOutput(GameTestHelper helper, CableBlockEntity cable,
                                         FaceConfig.RedstoneChannel redstone, int signal, int expected,
                                         String message) {
            setRedstone(cable, redstone);
            helper.assertValueEqual(applySignal(helper, cable, signal), expected, message);
        }

        private static void setRedstone(CableBlockEntity cable, FaceConfig.RedstoneChannel redstone) {
            cable.setFaceConfig(Direction.SOUTH, cable.getFaceConfig(Direction.SOUTH).withRedstone(redstone));
        }

        private static void setExtract(CableBlockEntity cable, FaceConfig.Comparator comparator, int value) {
            FaceConfig.RedstoneChannel redstone = cable.getFaceConfig(Direction.WEST).redstone()
                    .withEnabled(true)
                    .withMode(FaceConfig.Mode.EXTRACT)
                    .withComparator(comparator)
                    .withMaxAmount(value);
            cable.setFaceConfig(Direction.WEST, cable.getFaceConfig(Direction.WEST).withRedstone(redstone));
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("redstone outputs");
        }
    }

    private static final class RedstonePulseTest extends GameTestInstance {
        private RedstonePulseTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public void run(GameTestHelper helper) {
            CableBlockEntity cable = RedstoneGameTests.placeCable(helper, CABLE);
            FaceConfig.RedstoneChannel pulse = cable.getFaceConfig(Direction.SOUTH).redstone()
                    .withEnabled(true)
                    .withMode(FaceConfig.Mode.INSERT)
                    .withComparator(FaceConfig.Comparator.DIRECT)
                    .withMaxAmount(0)
                    .withTransform(FaceConfig.Transform.PULSE);
            cable.setFaceConfig(Direction.SOUTH, cable.getFaceConfig(Direction.SOUTH).withRedstone(pulse));

            helper.assertValueEqual(RedstoneGameTests.applySignal(helper, cable, 0), 0, "PULSE idle");
            helper.assertValueEqual(RedstoneGameTests.applySignal(helper, cable, 9), 9,
                    "PULSE outputs the filtered value");
            helper.runAfterDelay(1, () -> {
                helper.assertValueEqual(cable.getSignalOutput(Direction.SOUTH), 0,
                        "PULSE lasts one tick");
                helper.assertValueEqual(RedstoneGameTests.applySignal(helper, cable, 9), 0,
                        "PULSE does not retrigger while unchanged");
                helper.assertValueEqual(RedstoneGameTests.applySignal(helper, cable, 12), 12,
                        "PULSE outputs a changed filtered value");
                helper.runAfterDelay(1, () -> {
                    helper.assertValueEqual(cable.getSignalOutput(Direction.SOUTH), 0,
                            "PULSE changed value lasts one tick");
                    helper.assertValueEqual(RedstoneGameTests.applySignal(helper, cable, 0), 0,
                            "PULSE does not fire at zero");
                    helper.assertValueEqual(RedstoneGameTests.applySignal(helper, cable, 9), 9,
                            "PULSE fires again after zero");
                    helper.runAfterDelay(1, () -> {
                        helper.assertValueEqual(cable.getSignalOutput(Direction.SOUTH), 0,
                                "PULSE fires again for one tick");
                        helper.succeed();
                    });
                });
            });
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("redstone pulse");
        }
    }

    private static final class RedstoneExtractPulseTest extends GameTestInstance {
        private RedstoneExtractPulseTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public void run(GameTestHelper helper) {
            CableBlockEntity cable = RedstoneGameTests.placeCable(helper, CABLE);
            CableBlockEntity insert = RedstoneGameTests.placeCable(helper, ADJACENT_CABLE);
            helper.setBlock(SOURCE, Blocks.STONE);
            helper.setBlock(TARGET, Blocks.REDSTONE_LAMP);

            FaceConfig.RedstoneChannel extract = cable.getFaceConfig(Direction.WEST).redstone()
                    .withEnabled(true)
                    .withMode(FaceConfig.Mode.EXTRACT)
                    .withComparator(FaceConfig.Comparator.DIRECT)
                    .withMaxAmount(0)
                    .withTransform(FaceConfig.Transform.PULSE);
            cable.setFaceConfig(Direction.WEST, cable.getFaceConfig(Direction.WEST).withRedstone(extract));
            FaceConfig.RedstoneChannel output = insert.getFaceConfig(Direction.SOUTH).redstone()
                    .withEnabled(true)
                    .withMode(FaceConfig.Mode.INSERT)
                    .withComparator(FaceConfig.Comparator.DIRECT)
                    .withMaxAmount(0)
                    .withTransform(FaceConfig.Transform.DIRECT);
            insert.setFaceConfig(Direction.SOUTH, insert.getFaceConfig(Direction.SOUTH).withRedstone(output));

            CableBlock.updateConnections(helper.getLevel(), helper.absolutePos(CABLE), cable.getBlockState());
            CableBlock.updateConnections(helper.getLevel(), helper.absolutePos(ADJACENT_CABLE),
                    insert.getBlockState());

            cable.readRedstoneInput(helper.getLevel(), Direction.WEST, 0);
            RedstoneNetworkManager.getRedstoneSignal(helper.getLevel(), helper.absolutePos(CABLE));
            helper.assertValueEqual(insert.getSignalOutput(Direction.SOUTH), 0, "EXTRACT PULSE idle");

            helper.runAfterDelay(1, () -> {
                helper.setBlock(SOURCE, Blocks.REDSTONE_BLOCK);
                CableBlock.updateConnections(helper.getLevel(), helper.absolutePos(CABLE), cable.getBlockState());
                RedstoneNetworkManager.getRedstoneSignal(helper.getLevel(), helper.absolutePos(CABLE));
                helper.assertValueEqual(insert.getSignalOutput(Direction.SOUTH), 15,
                        "EXTRACT PULSE reaches INSERT");
                helper.runAfterDelay(1, () -> {
                    helper.assertValueEqual(insert.getSignalOutput(Direction.SOUTH), 0,
                            "EXTRACT PULSE lasts one tick");
                    RedstoneNetworkManager.getRedstoneSignal(helper.getLevel(), helper.absolutePos(CABLE));
                    helper.assertValueEqual(insert.getSignalOutput(Direction.SOUTH), 0,
                            "EXTRACT PULSE does not retrigger while unchanged");
                    helper.succeed();
                });
            });
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("redstone extract pulse");
        }
    }

    private static final class RedstoneExtractFlipTest extends GameTestInstance {
        private RedstoneExtractFlipTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public void run(GameTestHelper helper) {
            CableBlockEntity cable = RedstoneGameTests.placeCable(helper, CABLE);
            CableBlockEntity insert = RedstoneGameTests.placeCable(helper, ADJACENT_CABLE);

            FaceConfig.RedstoneChannel extract = cable.getFaceConfig(Direction.WEST).redstone()
                    .withEnabled(true)
                    .withMode(FaceConfig.Mode.EXTRACT)
                    .withComparator(FaceConfig.Comparator.DIRECT)
                    .withMaxAmount(0)
                    .withTransform(FaceConfig.Transform.FLIP);
            cable.setFaceConfig(Direction.WEST, cable.getFaceConfig(Direction.WEST).withRedstone(extract));
            FaceConfig.RedstoneChannel output = insert.getFaceConfig(Direction.SOUTH).redstone()
                    .withEnabled(true)
                    .withMode(FaceConfig.Mode.INSERT)
                    .withComparator(FaceConfig.Comparator.DIRECT)
                    .withMaxAmount(0)
                    .withTransform(FaceConfig.Transform.DIRECT);
            insert.setFaceConfig(Direction.SOUTH, insert.getFaceConfig(Direction.SOUTH).withRedstone(output));

            ServerLevel level = helper.getLevel();

            helper.assertValueEqual(cable.readRedstoneInput(level, Direction.WEST, 0), 0,
                    "EXTRACT FLIP initialized low");
            cable.applyRedstoneSignal(level, 0);
            insert.applyRedstoneSignal(level, 0);
            helper.assertValueEqual(insert.getSignalOutput(Direction.SOUTH), 0, "EXTRACT FLIP idle");

            helper.assertValueEqual(cable.readRedstoneInput(level, Direction.WEST, 15), 15,
                    "EXTRACT FLIP rising edge");
            cable.applyRedstoneSignal(level, 15);
            insert.applyRedstoneSignal(level, 15);
            helper.assertValueEqual(insert.getSignalOutput(Direction.SOUTH), 15,
                    "EXTRACT FLIP insert output after rising edge");

            helper.assertValueEqual(cable.readRedstoneInput(level, Direction.WEST, 15), 15,
                    "EXTRACT FLIP holds while input stays high");
            cable.applyRedstoneSignal(level, 15);
            insert.applyRedstoneSignal(level, 15);

            helper.assertValueEqual(cable.readRedstoneInput(level, Direction.WEST, 0), 0,
                    "EXTRACT FLIP falling edge");
            cable.applyRedstoneSignal(level, 0);
            insert.applyRedstoneSignal(level, 0);
            helper.assertValueEqual(insert.getSignalOutput(Direction.SOUTH), 0,
                    "EXTRACT FLIP insert output after falling edge");

            helper.assertValueEqual(cable.readRedstoneInput(level, Direction.WEST, 15), 15,
                    "EXTRACT FLIP toggles on the next rising edge");
            cable.applyRedstoneSignal(level, 15);
            insert.applyRedstoneSignal(level, 15);
            helper.assertValueEqual(insert.getSignalOutput(Direction.SOUTH), 15,
                    "EXTRACT FLIP insert output after second rising edge");
            helper.succeed();
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("redstone extract flip");
        }
    }

    private static int applySignal(GameTestHelper helper, CableBlockEntity cable, int signal) {
        cable.applyRedstoneSignal(helper.getLevel(), signal);
        return cable.getSignalOutput(Direction.SOUTH);
    }

    private static CableBlockEntity placeCable(GameTestHelper helper, BlockPos pos) {
        BlockState state = ModBlocks.ALL_CABLES.stream()
                .map(block -> block.get())
                .filter(block -> block.getCableType() == CableType.REDSTONE
                        && block.getCableTier() == CableTier.T1)
                .findFirst()
                .orElseThrow()
                .defaultBlockState();
        helper.setBlock(pos, state);
        CableBlockEntity cable = helper.getBlockEntity(pos, CableBlockEntity.class);
        if (cable == null) {
            helper.fail("redstone cable block entity missing");
        }
        return cable;
    }
}
