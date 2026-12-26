package com.Infinity.Nexus.Cables.gametest;

import com.Infinity.Nexus.InfinityNexusCables;
import com.Infinity.Nexus.Cables.blocks.CableBlockEntity;
import com.Infinity.Nexus.Cables.blocks.ModBlocks;
import com.Infinity.Nexus.Cables.items.FacadeItem;
import com.Infinity.Nexus.Cables.items.ModItems;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInstance;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.server.loading.ServerModLoader;

import java.lang.reflect.Field;
import java.util.List;

public final class FacadeGameTests {
    private static final Identifier ENVIRONMENT_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "facade");
    private static final Identifier TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "facade_rules");

    private FacadeGameTests() {
    }

    public static void register(RegisterGameTestsEvent event) {
        if (!ServerModLoader.isGameTestServer()) {
            return;
        }
        Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(
                ENVIRONMENT_ID, new TestEnvironmentDefinition.AllOf());
        event.registerTest(TEST_ID, new FacadeRulesTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
    }

    private static final class FacadeRulesTest extends GameTestInstance {
        private FacadeRulesTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public void run(GameTestHelper helper) {
            BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
            helper.assertValueEqual(FacadeItem.copyOf(grass), grass, "grass copy");

            helper.assertTrue(FacadeItem.copyOf(Blocks.CHEST.defaultBlockState()) == null,
                    "block entity should not be copyable");
            helper.assertTrue(FacadeItem.copyOf(Blocks.WATER.defaultBlockState()) == null,
                    "fluid should not be copyable");
            helper.assertTrue(FacadeItem.copyOf(Blocks.BARRIER.defaultBlockState()) == null,
                    "invisible block should not be copyable");

            BlockState waterloggedSlab = Blocks.OAK_SLAB.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, true);
            BlockState copiedSlab = FacadeItem.copyOf(waterloggedSlab);
            helper.assertTrue(copiedSlab != null, "slab should be copyable");
            helper.assertFalse(copiedSlab.getValue(BlockStateProperties.WATERLOGGED),
                    "waterlogged should be normalized");

            BlockState poweredLever = Blocks.LEVER.defaultBlockState()
                    .setValue(BlockStateProperties.POWERED, true);
            BlockState copiedLever = FacadeItem.copyOf(poweredLever);
            helper.assertTrue(copiedLever != null, "lever should be copyable");
            helper.assertFalse(copiedLever.getValue(BlockStateProperties.POWERED),
                    "powered should be normalized");

            BlockState cable = ModBlocks.ALL_CABLES.getFirst().get().defaultBlockState();
            CableBlockEntity be = new CableBlockEntity(helper.absolutePos(BlockPos.ZERO), cable);
            be.setFacadeAll(grass);
            helper.assertTrue(be.isFullFacade(), "six grass faces should be a full facade");
            helper.assertValueEqual(be.coveredFaces().size(), 6, "covered face count");
            for (Direction direction : Direction.values()) {
                helper.assertValueEqual(be.getFacade(direction), grass, "grass face " + direction);
            }

            be.setFacadeAll(copiedSlab);
            helper.assertTrue(be.isFullFacade(), "facade changes must cover every face");
            helper.assertValueEqual(be.coveredFaces().size(), 6, "covered face count after change");
            for (Direction direction : Direction.values()) {
                helper.assertValueEqual(be.getFacade(direction), copiedSlab, "slab face " + direction);
            }

            CompoundTag saved = be.saveCustomOnly(helper.getLevel().registryAccess());
            CableBlockEntity loaded = new CableBlockEntity(helper.absolutePos(BlockPos.ZERO), cable);
            loaded.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING,
                    helper.getLevel().registryAccess(), saved));
            helper.assertTrue(loaded.isFullFacade(), "loaded facade must cover every face");
            helper.assertValueEqual(loaded.coveredFaces().size(), 6, "loaded covered face count");
            for (Direction direction : Direction.values()) {
                helper.assertValueEqual(loaded.getFacade(direction), copiedSlab,
                        "persisted face " + direction);
            }

            for (Direction direction : Direction.values()) {
                if (direction != Direction.NORTH) {
                    saved.remove("facade_" + direction.getSerializedName());
                }
            }
            CableBlockEntity legacy = new CableBlockEntity(helper.absolutePos(BlockPos.ZERO), cable);
            legacy.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING,
                    helper.getLevel().registryAccess(), saved));
            helper.assertTrue(legacy.isFullFacade(), "legacy partial facade must load as a full facade");
            for (Direction direction : Direction.values()) {
                helper.assertValueEqual(legacy.getFacade(direction), copiedSlab,
                        "normalized legacy face " + direction);
            }

            loaded.setFacadeAll(null);
            helper.assertFalse(loaded.hasFacade(), "cleared facade should be empty");
            helper.assertTrue(loaded.coveredFaces().isEmpty(), "cleared facade should cover no faces");

            BlockPos pos = helper.absolutePos(BlockPos.ZERO);
            CableBlockEntity dropBe = new CableBlockEntity(pos, cable);
            dropBe.setFacadeAll(grass);
            LootParams.Builder loot = new LootParams.Builder(helper.getLevel())
                    .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                    .withParameter(LootContextParams.TOOL, ItemStack.EMPTY)
                    .withParameter(LootContextParams.BLOCK_ENTITY, dropBe);
            helper.assertValueEqual(countFacades(cable.getDrops(loot)), 1,
                    "full facade should drop one item");

            dropBe.setFacadeAll(null);
            helper.assertValueEqual(countFacades(cable.getDrops(loot)), 0,
                    "empty facade should drop no facade item");

            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack facadeStack = FacadeItem.createStack(grass);
            facadeStack.setCount(2);
            player.setItemInHand(InteractionHand.MAIN_HAND, facadeStack);
            helper.setBlock(BlockPos.ZERO, cable);
            BlockPos absolutePos = helper.absolutePos(BlockPos.ZERO);
            helper.useBlock(BlockPos.ZERO, player, new BlockHitResult(
                    Vec3.atCenterOf(absolutePos), Direction.NORTH, absolutePos, false));
            CableBlockEntity placed = helper.getBlockEntity(BlockPos.ZERO, CableBlockEntity.class);
            helper.assertTrue(placed.isFullFacade(), "applied facade must cover every face");
            for (Direction direction : Direction.values()) {
                helper.assertValueEqual(placed.getFacade(direction), grass,
                        "applied face " + direction);
            }
            helper.assertValueEqual(player.getMainHandItem().getCount(), 1,
                    "facade application should consume one item");

            player.setShiftKeyDown(true);
            helper.useBlock(BlockPos.ZERO, player, new BlockHitResult(
                    Vec3.atCenterOf(absolutePos), Direction.NORTH, absolutePos, false));
            helper.assertValueEqual(player.getMainHandItem().getCount(), 1,
                    "reapplying the same facade should not consume the item");

            player.setShiftKeyDown(false);
            ItemStack emptyFacade = new ItemStack(ModItems.FACADE.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, emptyFacade);
            helper.useBlock(BlockPos.ZERO, player, new BlockHitResult(
                    Vec3.atCenterOf(absolutePos), Direction.NORTH, absolutePos, false));
            helper.assertValueEqual(FacadeItem.getState(emptyFacade), grass,
                    "clone should copy the stored facade");
            helper.assertValueEqual(emptyFacade.getCount(), 1,
                    "clone should not consume the item");

            Player denied = helper.makeMockPlayer(GameType.ADVENTURE);
            denied.getAbilities().mayBuild = false;
            ItemStack deniedFacade = new ItemStack(ModItems.FACADE.get());
            denied.setItemInHand(InteractionHand.MAIN_HAND, deniedFacade);
            helper.useBlock(BlockPos.ZERO, denied, new BlockHitResult(
                    Vec3.atCenterOf(absolutePos), Direction.NORTH, absolutePos, false));
            helper.assertTrue(FacadeItem.getState(deniedFacade) == null,
                    "clone must respect mayInteract/mayUseItemAt");

            BlockPos shapePos = new BlockPos(4, 0, 4);
            helper.setBlock(shapePos, cable);
            BlockPos shapeAbsolute = helper.absolutePos(shapePos);
            BlockState shapeState = helper.getBlockState(shapePos);
            CableBlockEntity shapeBe = helper.getBlockEntity(shapePos, CableBlockEntity.class);

            VoxelShape bareShape = shapeState.getShape(helper.getLevel(), shapeAbsolute, CollisionContext.empty());
            VoxelShape bareCollision = shapeState.getCollisionShape(helper.getLevel(), shapeAbsolute, CollisionContext.empty());
            helper.assertFalse(Block.isShapeFullBlock(bareShape), "bare cable shape must stay slim");
            helper.assertFalse(Block.isShapeFullBlock(bareCollision), "bare cable collision must stay slim");

            shapeBe.setFacadeAll(grass);
            helper.assertTrue(Block.isShapeFullBlock(shapeState.getShape(helper.getLevel(), shapeAbsolute,
                    CollisionContext.empty())), "full facade shape must use the copied block");
            helper.assertTrue(Block.isShapeFullBlock(shapeState.getCollisionShape(helper.getLevel(), shapeAbsolute,
                    CollisionContext.empty())), "full facade collision must use the copied block");
            helper.assertTrue(Block.isShapeFullBlock(shapeState.getCollisionShape(helper.getLevel(), shapeAbsolute)),
                    "dynamic collision lookup must follow the facade");
            helper.assertTrue(shapeState.isCollisionShapeFullBlock(helper.getLevel(), shapeAbsolute),
                    "full facade must report a full collision shape");
            helper.assertTrue(shapeState.isFaceSturdy(helper.getLevel(), shapeAbsolute, Direction.UP),
                    "full facade must support blocks on top");

            BlockState slab = Blocks.STONE_SLAB.defaultBlockState();
            shapeBe.setFacadeAll(slab);
            VoxelShape slabShape = shapeState.getShape(helper.getLevel(), shapeAbsolute, CollisionContext.empty());
            VoxelShape slabCollision = shapeState.getCollisionShape(helper.getLevel(), shapeAbsolute,
                    CollisionContext.empty());
            helper.assertFalse(Block.isShapeFullBlock(slabShape), "slab facade shape must not be a full block");
            helper.assertTrue(Math.abs(slabShape.max(Direction.Axis.Y) - 0.5D) < 1.0E-6D,
                    "slab facade shape must use the copied slab height");
            helper.assertTrue(Math.abs(slabCollision.max(Direction.Axis.Y) - 0.5D) < 1.0E-6D,
                    "slab facade collision must use the copied slab height");

            try {
                Field facadesField = CableBlockEntity.class.getDeclaredField("facades");
                facadesField.setAccessible(true);
                BlockState[] facades = (BlockState[]) facadesField.get(shapeBe);
                facades[Direction.NORTH.ordinal()] = Blocks.OAK_PLANKS.defaultBlockState();
            } catch (ReflectiveOperationException exception) {
                helper.fail("failed to alter facade for shape test: " + exception);
            }
            helper.assertTrue(shapeState.getShape(helper.getLevel(), shapeAbsolute,
                    CollisionContext.empty()) == Shapes.block(), "altered facade shape must use the full block");
            helper.assertTrue(shapeState.getCollisionShape(helper.getLevel(), shapeAbsolute,
                    CollisionContext.empty()) == Shapes.block(), "altered facade collision must use the full block");

            helper.succeed();
        }

        private static int countFacades(List<ItemStack> drops) {
            return (int) drops.stream().filter(stack -> stack.is(ModItems.FACADE.get())).count();
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("facade rules");
        }
    }
}
