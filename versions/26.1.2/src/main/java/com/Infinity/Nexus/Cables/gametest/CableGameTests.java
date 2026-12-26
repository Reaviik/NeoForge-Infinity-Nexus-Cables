package com.Infinity.Nexus.Cables.gametest;

import com.Infinity.Nexus.Cables.blocks.CableBlock;
import com.Infinity.Nexus.Cables.blocks.CableBlockEntity;
import com.Infinity.Nexus.Cables.blocks.ModBlocks;
import com.Infinity.Nexus.Cables.components.CableTier;
import com.Infinity.Nexus.Cables.components.CableType;
import com.Infinity.Nexus.Cables.components.FaceConfig;
import com.Infinity.Nexus.Cables.items.ModItems;
import com.Infinity.Nexus.Cables.network.CableNetwork;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.server.loading.ServerModLoader;

public final class CableGameTests {
    private static final Identifier ENVIRONMENT_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "cable");
    private static final Identifier WATER_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "cable_water_resistance");
    private static final Identifier MODE_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "cable_mode_disable");
    private static final Identifier WATERLOGGED_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "cable_waterlogged");
    private static final Identifier FORCE_OCCUPIED_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "cable_force_occupied");
    private static final BlockPos CABLE_POS = new BlockPos(1, 1, 1);
    private static final BlockPos WATER_POS = CABLE_POS.above();

    private CableGameTests() {}

    public static void register(RegisterGameTestsEvent event) {
        if (!ServerModLoader.isGameTestServer()) {
            return;
        }
        Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(
                ENVIRONMENT_ID, new TestEnvironmentDefinition.AllOf());
        event.registerTest(WATER_TEST_ID, new CableWaterResistanceTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(MODE_TEST_ID, new CableModeDisableTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(WATERLOGGED_TEST_ID, new CableWaterloggedTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(FORCE_OCCUPIED_TEST_ID, new CableForceOccupiedTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
    }

    private static final class CableWaterResistanceTest extends GameTestInstance {
        private CableWaterResistanceTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("cable water resistance");
        }

        @Override
        public void run(GameTestHelper helper) {
            BlockState cableState = ModBlocks.ALL_CABLES.getFirst().get().defaultBlockState();
            helper.setBlock(CABLE_POS, cableState);
            helper.setBlock(WATER_POS, Blocks.WATER);
            helper.runAfterDelay(10, () -> {
                helper.assertBlockPresent(cableState.getBlock(), CABLE_POS);
                helper.succeed();
            });
        }
    }

    private static final class CableModeDisableTest extends GameTestInstance {
        private CableModeDisableTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("cable disabled mode");
        }

        @Override
        public void run(GameTestHelper helper) {
            BlockState cableState = ModBlocks.ALL_CABLES.stream()
                    .map(block -> block.get())
                    .filter(block -> block.getCableType() == CableType.ITEM
                            && block.getCableTier() == CableTier.T1)
                    .findFirst()
                    .orElseThrow()
                    .defaultBlockState();
            helper.setBlock(CABLE_POS, cableState);
            helper.setBlock(CABLE_POS.west(), Blocks.CHEST);
            helper.setBlock(CABLE_POS.east(), Blocks.CHEST);

            CableBlockEntity cable = helper.getBlockEntity(CABLE_POS, CableBlockEntity.class);
            if (cable == null) {
                helper.fail("item cable block entity missing");
                return;
            }

            setMode(cable, Direction.WEST, FaceConfig.Mode.EXTRACT);
            setMode(cable, Direction.EAST, FaceConfig.Mode.INSERT);
            CableBlock.updateConnections(helper.getLevel(), helper.absolutePos(CABLE_POS), cable.getBlockState());

            CableNetwork network = cable.getNetwork(helper.getLevel());
            helper.assertValueEqual(network.itemExtracts().size(), 1, "item extract endpoint count");
            helper.assertValueEqual(network.itemInserts().size(), 1, "item insert endpoint count");

            setMode(cable, Direction.EAST, FaceConfig.Mode.DISABLED);
            FaceConfig.ItemChannel disabled = cable.getFaceConfig(Direction.EAST).item();
            helper.assertTrue(!disabled.enabled(), "disabled mode must disable the channel");
            helper.assertValueEqual(disabled.mode(), FaceConfig.Mode.DISABLED, "disabled mode must be retained");

            network = cable.getNetwork(helper.getLevel());
            helper.assertTrue(network.itemInserts().isEmpty(),
                    "disabled faces must not be item insert endpoints");

            setMode(cable, Direction.EAST, FaceConfig.Mode.INSERT);
            helper.assertValueEqual(cable.getNetwork(helper.getLevel()).itemInserts().size(), 1,
                    "re-enabled faces must return as item insert endpoints");
            helper.succeed();
        }

        private static void setMode(CableBlockEntity cable, Direction face, FaceConfig.Mode mode) {
            FaceConfig config = cable.getFaceConfig(face);
            cable.setFaceConfig(face, config.withItem(config.item().withMode(mode)));
        }
    }

    private static final class CableWaterloggedTest extends GameTestInstance {
        private CableWaterloggedTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("cable waterlogged placement and bucket interaction");
        }

        @Override
        public void run(GameTestHelper helper) {
            var cableBlock = ModBlocks.ALL_CABLES.getFirst().get();
            BlockPos absPos = helper.absolutePos(CABLE_POS);
            helper.setBlock(CABLE_POS, Blocks.WATER);

            Player player = helper.makeMockPlayer(GameType.CREATIVE);
            ItemStack stack = new ItemStack(ModItems.ALL_CABLES.getFirst().get());
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absPos), Direction.UP, absPos, false);
            InteractionResult result = stack.useOn(new UseOnContext(
                    helper.getLevel(), player, InteractionHand.MAIN_HAND, stack, hit));
            helper.assertTrue(result.consumesAction(), "cable item should place into water");

            BlockState placed = helper.getBlockState(CABLE_POS);
            helper.assertTrue(placed.getBlock() == cableBlock, "cable should replace the water source");
            helper.assertTrue(placed.getValue(CableBlock.WATERLOGGED), "cable placed in water must be waterlogged");
            helper.assertTrue(helper.getLevel().getFluidState(absPos).getType() == Fluids.WATER,
                    "waterlogged cable must expose a water fluid state");

            helper.setBlock(CABLE_POS.east(), Blocks.STONE);
            CableBlock.updateConnections(helper.getLevel(), absPos, placed);
            BlockState updated = helper.getBlockState(CABLE_POS);
            helper.assertTrue(updated.getValue(CableBlock.WATERLOGGED),
                    "connection updates must preserve the waterlogged state");

            if (!(updated.getBlock() instanceof SimpleWaterloggedBlock waterlogged)) {
                helper.fail("cable block must implement SimpleWaterloggedBlock");
                return;
            }

            ItemStack picked = waterlogged.pickupBlock(null, helper.getLevel(), absPos, updated);
            helper.assertTrue(picked.is(Items.WATER_BUCKET), "bucket pickup must return a water bucket");
            BlockState drained = helper.getBlockState(CABLE_POS);
            helper.assertTrue(drained.getBlock() == cableBlock, "draining must keep the cable block");
            helper.assertTrue(!drained.getValue(CableBlock.WATERLOGGED),
                    "drained cable must no longer be waterlogged");
            helper.assertTrue(helper.getLevel().getFluidState(absPos).isEmpty(),
                    "drained cable must have an empty fluid state");

            boolean filled = waterlogged.placeLiquid(
                    helper.getLevel(), absPos, drained, Fluids.WATER.getSource(false));
            helper.assertTrue(filled, "water bucket must fill a waterlogged cable");
            BlockState refilled = helper.getBlockState(CABLE_POS);
            helper.assertTrue(refilled.getValue(CableBlock.WATERLOGGED), "cable must become waterlogged again");
            helper.assertTrue(helper.getLevel().getFluidState(absPos).getType() == Fluids.WATER,
                    "refilled cable must expose a water fluid state");
            helper.succeed();
        }
    }

    private static final class CableForceOccupiedTest extends GameTestInstance {
        private CableForceOccupiedTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("cable wrench force onto occupied cell");
        }

        @Override
        public void run(GameTestHelper helper) {
            var cableBlock = ModBlocks.ALL_CABLES.stream()
                    .map(block -> block.get())
                    .filter(block -> block.getCableType() == CableType.ENTITY
                            && block.getCableTier() == CableTier.T1)
                    .findFirst()
                    .orElseThrow();
            helper.setBlock(CABLE_POS, cableBlock.defaultBlockState());
            helper.setBlock(CABLE_POS.north(), Blocks.STONE_SLAB);

            Player player = helper.makeMockPlayer(GameType.CREATIVE);
            player.setShiftKeyDown(true);
            ItemStack wrench = new ItemStack(ModItems.WRENCH.get());
            BlockPos absPos = helper.absolutePos(CABLE_POS);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absPos), Direction.NORTH, absPos, false);
            BlockState state = helper.getBlockState(CABLE_POS);
            state.useItemOn(wrench, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);

            helper.assertTrue(helper.getBlockState(CABLE_POS).getValue(CableBlock.NORTH),
                    "wrench must force an entity cable connection onto an occupied cell");
            CableBlockEntity cable = helper.getBlockEntity(CABLE_POS, CableBlockEntity.class);
            if (cable == null) {
                helper.fail("entity cable block entity missing");
                return;
            }
            helper.assertTrue(cable.isManuallyForced(Direction.NORTH),
                    "forced connection must be remembered as manual");
            CableBlock.updateConnections(helper.getLevel(), absPos, helper.getBlockState(CABLE_POS));
            helper.assertTrue(helper.getBlockState(CABLE_POS).getValue(CableBlock.NORTH),
                    "manual forced connection must survive connection updates");
            helper.succeed();
        }
    }
}
