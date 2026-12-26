package com.Infinity.Nexus.Cables.gametest;

import com.Infinity.Nexus.Cables.blocks.CableBlock;
import com.Infinity.Nexus.Cables.blocks.CableBlockEntity;
import com.Infinity.Nexus.Cables.blocks.ModBlocks;
import com.Infinity.Nexus.Cables.components.CableTier;
import com.Infinity.Nexus.Cables.components.CableType;
import com.Infinity.Nexus.Cables.components.FaceConfig;
import com.Infinity.Nexus.Cables.network.CableNetwork;
import com.Infinity.Nexus.Cables.network.CableNetworkTransfer;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.server.loading.ServerModLoader;

import java.util.UUID;

public final class EntityGameTests {
    private static final Identifier ENVIRONMENT_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "entity");
    private static final Identifier TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "entity_transfer");
    private static final Identifier FILTER_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "entity_filter_categories");
    private static final Identifier MOB_AGE_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "entity_mob_age_filters");
    private static final Identifier KEEP_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "entity_keep_limits");
    private static final Identifier DESTINATION_CELL_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "entity_destination_cell_keep");
    private static final Identifier EXTRACT_SCOPE_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "entity_extract_scope");
    private static final Identifier DEFAULT_CATEGORIES_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "entity_default_categories");
    private static final Identifier TOPOLOGY_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "entity_topology_removal");
    private static final Identifier OVERLAP_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "entity_overlap_keep");
    private static final Identifier TICK_TALL_MOB_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "entity_tick_tall_mob");
    private static final Identifier WATER_SOURCE_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "entity_water_source");
    private static final Identifier WATER_CHAMBER_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "entity_water_chamber_tall");
    private static final Identifier SLAB_SOURCE_TEST_ID = Identifier.fromNamespaceAndPath(
            InfinityNexusCables.MOD_ID, "entity_slab_source");

    private static final BlockPos CABLE_POS = new BlockPos(1, 1, 1);
    private static final BlockPos SOURCE_POS = CABLE_POS.north();
    private static final BlockPos DESTINATION_POS = CABLE_POS.south();
    private static final BlockPos TOPOLOGY_TARGET_POS = SOURCE_POS.east();
    private static final BlockPos ADJACENT_TARGET_POS = CABLE_POS.east();

    private EntityGameTests() {}

    public static void register(RegisterGameTestsEvent event) {
        if (!ServerModLoader.isGameTestServer()) {
            return;
        }
        Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(
                ENVIRONMENT_ID, new TestEnvironmentDefinition.AllOf());
        event.registerTest(TEST_ID, new EntityTransferTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(FILTER_TEST_ID, new EntityFilterTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(MOB_AGE_TEST_ID, new EntityMobAgeTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(KEEP_TEST_ID, new EntityKeepTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(DESTINATION_CELL_TEST_ID, new EntityDestinationCellKeepTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(EXTRACT_SCOPE_TEST_ID, new EntityExtractScopeTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(DEFAULT_CATEGORIES_TEST_ID, new EntityDefaultCategoriesTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(TOPOLOGY_TEST_ID, new EntityTopologyTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(OVERLAP_TEST_ID, new EntityOverlapKeepTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(TICK_TALL_MOB_TEST_ID, new EntityTickTallMobTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(WATER_SOURCE_TEST_ID, new EntityWaterSourceTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(WATER_CHAMBER_TEST_ID, new EntityWaterChamberTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
        event.registerTest(SLAB_SOURCE_TEST_ID, new EntitySlabSourceTest(new TestData<>(
                environment, Identifier.withDefaultNamespace("empty"), 20, 1, true)));
    }

    private static CableBlockEntity placeCable(GameTestHelper helper) {
        BlockState cableState = ModBlocks.ALL_CABLES.stream()
                .map(block -> block.get())
                .filter(block -> block.getCableType() == CableType.ENTITY
                        && block.getCableTier() == CableTier.T1)
                .findFirst()
                .orElseThrow()
                .defaultBlockState();
        helper.setBlock(CABLE_POS, cableState);
        helper.setBlock(SOURCE_POS, Blocks.AIR);
        helper.setBlock(DESTINATION_POS, Blocks.AIR);

        if (!(helper.getLevel().getBlockEntity(helper.absolutePos(CABLE_POS)) instanceof CableBlockEntity cable)) {
            helper.fail("entity cable block entity missing");
            return null;
        }

        cable.forceConnection(Direction.NORTH);
        cable.forceConnection(Direction.SOUTH);
        CableBlock.updateConnections(helper.getLevel(), helper.absolutePos(CABLE_POS), cable.getBlockState());
        return cable;
    }

    private static void setTransferFaces(CableBlockEntity cable, FaceConfig.EntityChannel extractChannel) {
        cable.setFaceConfig(Direction.NORTH, cable.getFaceConfig(Direction.NORTH)
                .withEntity(extractChannel.withMode(FaceConfig.Mode.EXTRACT)));
        cable.setFaceConfig(Direction.SOUTH, cable.getFaceConfig(Direction.SOUTH)
                .withEntity(cable.getFaceConfig(Direction.SOUTH).entity()
                        .withMode(FaceConfig.Mode.INSERT)));
    }

    private static final class EntityTransferTest extends GameTestInstance {
        private EntityTransferTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public void run(GameTestHelper helper) {
            CableBlockEntity cable = placeCable(helper);
            setTransferFaces(cable, cable.getFaceConfig(Direction.NORTH).entity());
            var pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, SOURCE_POS);
            UUID sourceId = pig.getUUID();
            helper.assertTrue(cable.getBlockState().getValue(CableBlock.NORTH), "north endpoint connected");
            helper.assertTrue(cable.getBlockState().getValue(CableBlock.SOUTH), "south endpoint connected");

            CableNetworkTransfer.run(helper.getLevel(), cable, CableType.ENTITY);

            helper.assertEntityNotPresent(EntityTypes.PIG, SOURCE_POS);
            helper.assertEntityPresent(EntityTypes.PIG, DESTINATION_POS, 0.75);
            var moved = helper.getEntities(EntityTypes.PIG, DESTINATION_POS, 0.75);
            helper.assertTrue(!moved.isEmpty(), "entity should arrive at the destination");
            helper.assertTrue(!moved.getFirst().getUUID().equals(sourceId),
                    "copyable entities should be copied with a new UUID");
            helper.succeed();
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("entity cable transfer");
        }
    }

    private static final class EntityFilterTest extends GameTestInstance {
        private EntityFilterTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public void run(GameTestHelper helper) {
            CableBlockEntity cable = placeCable(helper);
            FaceConfig.EntityChannel extract = cable.getFaceConfig(Direction.NORTH).entity()
                    .withCategories(FaceConfig.EntityChannel.Category.ITEM.mask());
            setTransferFaces(cable, extract);
            helper.spawnWithNoFreeWill(EntityTypes.PIG, SOURCE_POS);

            CableNetworkTransfer.run(helper.getLevel(), cable, CableType.ENTITY);
            helper.assertEntityPresent(EntityTypes.PIG, SOURCE_POS, 0.75);
            helper.assertEntityNotPresent(EntityTypes.PIG, DESTINATION_POS);

            extract = extract.withCategories(FaceConfig.EntityChannel.Category.MOB.mask())
                    .withFilter(FaceConfig.EntityFilter.DEFAULT
                            .withEnabled(true)
                            .withEntity(Identifier.withDefaultNamespace("cow")));
            setTransferFaces(cable, extract);

            CableNetworkTransfer.run(helper.getLevel(), cable, CableType.ENTITY);
            helper.assertEntityPresent(EntityTypes.PIG, SOURCE_POS, 0.75);
            helper.assertEntityNotPresent(EntityTypes.PIG, DESTINATION_POS);

            extract = extract.withFilter(FaceConfig.EntityFilter.DEFAULT);
            setTransferFaces(cable, extract);

            CableNetworkTransfer.run(helper.getLevel(), cable, CableType.ENTITY);
            helper.assertEntityNotPresent(EntityTypes.PIG, SOURCE_POS);
            helper.assertEntityPresent(EntityTypes.PIG, DESTINATION_POS, 0.75);
            helper.succeed();
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("entity cable categories and filter");
        }
    }

    private static final class EntityMobAgeTest extends GameTestInstance {
        private EntityMobAgeTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public void run(GameTestHelper helper) {
            CableBlockEntity cable = placeCable(helper);
            FaceConfig.EntityChannel extract = cable.getFaceConfig(Direction.NORTH).entity();
            setTransferFaces(cable, extract);
            helper.spawnWithNoFreeWill(EntityTypes.SILVERFISH, SOURCE_POS);

            extract = extract.withFilter(FaceConfig.EntityFilter.DEFAULT
                    .withMobGroup(FaceConfig.MobGroup.PASSIVE));
            setTransferFaces(cable, extract);
            CableNetworkTransfer.run(helper.getLevel(), cable, CableType.ENTITY);
            helper.assertEntityPresent(EntityTypes.SILVERFISH, SOURCE_POS, 0.75);
            helper.assertEntityNotPresent(EntityTypes.SILVERFISH, DESTINATION_POS);

            extract = extract.withFilter(FaceConfig.EntityFilter.DEFAULT
                    .withMobGroup(FaceConfig.MobGroup.HOSTILE));
            setTransferFaces(cable, extract);
            CableNetworkTransfer.run(helper.getLevel(), cable, CableType.ENTITY);
            helper.assertEntityNotPresent(EntityTypes.SILVERFISH, SOURCE_POS);
            helper.assertEntityPresent(EntityTypes.SILVERFISH, DESTINATION_POS, 0.75);

            var baby = helper.spawnWithNoFreeWill(EntityTypes.PIG, SOURCE_POS);
            baby.setBaby(true);

            extract = extract.withFilter(FaceConfig.EntityFilter.DEFAULT
                    .withAgeGroup(FaceConfig.AgeGroup.ADULT));
            setTransferFaces(cable, extract);
            CableNetworkTransfer.run(helper.getLevel(), cable, CableType.ENTITY);
            helper.assertEntityPresent(EntityTypes.PIG, SOURCE_POS, 0.75);
            helper.assertEntityNotPresent(EntityTypes.PIG, DESTINATION_POS);

            extract = extract.withFilter(FaceConfig.EntityFilter.DEFAULT
                    .withAgeGroup(FaceConfig.AgeGroup.BABY));
            setTransferFaces(cable, extract);
            CableNetworkTransfer.run(helper.getLevel(), cable, CableType.ENTITY);
            helper.assertEntityNotPresent(EntityTypes.PIG, SOURCE_POS);
            helper.assertEntityPresent(EntityTypes.PIG, DESTINATION_POS, 0.75);
            helper.succeed();
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("entity cable mob group and age filters");
        }
    }

    private static final class EntityKeepTest extends GameTestInstance {
        private EntityKeepTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public void run(GameTestHelper helper) {
            CableBlockEntity cable = placeCable(helper);
            FaceConfig.EntityChannel extract = cable.getFaceConfig(Direction.NORTH).entity()
                    .withKeepHere(2);
            setTransferFaces(cable, extract);
            helper.spawnWithNoFreeWill(EntityTypes.PIG, SOURCE_POS);
            helper.spawnWithNoFreeWill(EntityTypes.PIG, SOURCE_POS);

            CableNetworkTransfer.run(helper.getLevel(), cable, CableType.ENTITY);
            helper.assertTrue(helper.getEntities(EntityTypes.PIG, SOURCE_POS, 1.0).size() == 2,
                    "keep here should preserve both source entities");
            helper.assertEntityNotPresent(EntityTypes.PIG, DESTINATION_POS);

            extract = extract.withKeepHere(1);
            setTransferFaces(cable, extract);
            CableNetworkTransfer.run(helper.getLevel(), cable, CableType.ENTITY);
            helper.assertTrue(helper.getEntities(EntityTypes.PIG, SOURCE_POS, 1.0).size() == 1,
                    "keep here should leave one source entity");
            helper.assertTrue(helper.getEntities(EntityTypes.PIG, DESTINATION_POS, 1.0).size() == 1,
                    "one entity should move to the destination");

            extract = extract.withKeepHere(0);
            setTransferFaces(cable, extract);
            FaceConfig.EntityChannel insert = cable.getFaceConfig(Direction.SOUTH).entity()
                    .withKeepAmount(2);
            cable.setFaceConfig(Direction.SOUTH, cable.getFaceConfig(Direction.SOUTH).withEntity(insert));
            helper.spawnWithNoFreeWill(EntityTypes.PIG, SOURCE_POS);

            CableNetworkTransfer.run(helper.getLevel(), cable, CableType.ENTITY);
            helper.assertTrue(helper.getEntities(EntityTypes.PIG, DESTINATION_POS, 1.0).size() == 2,
                    "destination keep should allow filling up to the limit");

            helper.spawnWithNoFreeWill(EntityTypes.PIG, SOURCE_POS);
            CableNetworkTransfer.run(helper.getLevel(), cable, CableType.ENTITY);
            helper.assertTrue(helper.getEntities(EntityTypes.PIG, DESTINATION_POS, 1.0).size() == 2,
                    "destination keep should block further inserts");
            helper.assertTrue(helper.getEntities(EntityTypes.PIG, SOURCE_POS, 1.0).size() == 2,
                    "blocked entities should remain at the source");

            insert = insert.withKeepAmount(0);
            cable.setFaceConfig(Direction.SOUTH, cable.getFaceConfig(Direction.SOUTH).withEntity(insert));
            extract = extract.withKeepHere(1);
            setTransferFaces(cable, extract);
            CableNetworkTransfer.run(helper.getLevel(), cable, CableType.ENTITY);
            helper.assertTrue(helper.getEntities(EntityTypes.PIG, DESTINATION_POS, 1.0).size() == 3,
                    "clearing destination keep should allow another transfer");
            helper.assertTrue(helper.getEntities(EntityTypes.PIG, SOURCE_POS, 1.0).size() == 1,
                    "source keep should remain active after clearing destination keep");
            helper.succeed();
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("entity cable keep limits");
        }
    }

    private static final class EntityDestinationCellKeepTest extends GameTestInstance {
        private EntityDestinationCellKeepTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public void run(GameTestHelper helper) {
            CableBlockEntity cable = placeCable(helper);
            setTransferFaces(cable, cable.getFaceConfig(Direction.NORTH).entity());
            FaceConfig.EntityChannel insert = cable.getFaceConfig(Direction.SOUTH).entity()
                    .withKeepAmount(1);
            cable.setFaceConfig(Direction.SOUTH, cable.getFaceConfig(Direction.SOUTH).withEntity(insert));
            BlockPos adjacentPos = DESTINATION_POS.east();
            helper.setBlock(adjacentPos, Blocks.AIR);
            var blocker = helper.spawnWithNoFreeWill(EntityTypes.PIG, adjacentPos);
            BlockPos absoluteAdjacent = helper.absolutePos(adjacentPos);
            blocker.setPos(absoluteAdjacent.getX() + 0.8D, absoluteAdjacent.getY(),
                    absoluteAdjacent.getZ() + 0.5D);
            helper.spawnWithNoFreeWill(EntityTypes.PIG, SOURCE_POS);
            helper.spawnWithNoFreeWill(EntityTypes.PIG, SOURCE_POS);

            CableNetworkTransfer.run(helper.getLevel(), cable, CableType.ENTITY);

            helper.assertTrue(helper.getEntities(EntityTypes.PIG, DESTINATION_POS, 0.1).size() == 1,
                    "an entity in the adjacent block must not consume the destination keep limit");
            helper.assertTrue(!blocker.isRemoved() && blocker.blockPosition().equals(absoluteAdjacent),
                    "the entity in the adjacent block must remain untouched");
            helper.assertTrue(helper.getEntities(EntityTypes.PIG, SOURCE_POS, 0.1).size() == 1,
                    "the destination keep limit should allow one transfer and block the second");
            helper.succeed();
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("entity cable destination cell keep");
        }
    }

    private static final class EntityOverlapKeepTest extends GameTestInstance {
        private EntityOverlapKeepTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public void run(GameTestHelper helper) {
            CableBlockEntity cable = placeCable(helper);
            helper.setBlock(ADJACENT_TARGET_POS, Blocks.AIR);
            FaceConfig.EntityChannel extract = cable.getFaceConfig(Direction.NORTH).entity()
                    .withMode(FaceConfig.Mode.EXTRACT)
                    .withKeepAmount(1);
            FaceConfig.EntityChannel insert = cable.getFaceConfig(Direction.EAST).entity()
                    .withMode(FaceConfig.Mode.INSERT);
            cable.setFaceConfig(Direction.NORTH, cable.getFaceConfig(Direction.NORTH).withEntity(extract));
            cable.setFaceConfig(Direction.EAST, cable.getFaceConfig(Direction.EAST).withEntity(insert));
            cable.forceConnection(Direction.EAST);
            CableBlock.updateConnections(helper.getLevel(), helper.absolutePos(CABLE_POS), cable.getBlockState());
            helper.spawnWithNoFreeWill(EntityTypes.PIG, SOURCE_POS);

            CableNetworkTransfer.run(helper.getLevel(), cable, CableType.ENTITY);
            helper.assertTrue(helper.getEntities(EntityTypes.PIG, CABLE_POS, 3.0).size() == 1,
                    "overlapping scans should move exactly one entity");
            helper.assertEntityPresent(EntityTypes.PIG, ADJACENT_TARGET_POS, 0.75);
            helper.succeed();
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("entity cable overlapping scan keep");
        }
    }

    private static final class EntityExtractScopeTest extends GameTestInstance {
        private EntityExtractScopeTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public void run(GameTestHelper helper) {
            CableBlockEntity cable = placeCable(helper);
            setTransferFaces(cable, cable.getFaceConfig(Direction.NORTH).entity());
            helper.spawnWithNoFreeWill(EntityTypes.PIG, SOURCE_POS.east());

            CableNetworkTransfer.run(helper.getLevel(), cable, CableType.ENTITY);
            helper.assertEntityPresent(EntityTypes.PIG, SOURCE_POS.east(), 0.75);
            helper.assertEntityNotPresent(EntityTypes.PIG, DESTINATION_POS);
            helper.succeed();
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("entity cable extraction block scope");
        }
    }

    private static final class EntityDefaultCategoriesTest extends GameTestInstance {
        private EntityDefaultCategoriesTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public void run(GameTestHelper helper) {
            CableBlockEntity cable = placeCable(helper);
            FaceConfig.EntityChannel extract = cable.getFaceConfig(Direction.NORTH).entity();
            helper.assertTrue(extract.categories() == FaceConfig.EntityChannel.Category.ALL,
                    "entity channels should default to every category");
            setTransferFaces(cable, extract);
            helper.spawnItem(Items.DIRT, SOURCE_POS);

            CableNetworkTransfer.run(helper.getLevel(), cable, CableType.ENTITY);

            helper.assertItemEntityNotPresent(Items.DIRT, SOURCE_POS, 0.75);
            helper.assertItemEntityPresent(Items.DIRT, DESTINATION_POS, 0.75);
            helper.succeed();
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("entity cable default categories");
        }
    }

    private static final class EntityTopologyTest extends GameTestInstance {
        private EntityTopologyTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public void run(GameTestHelper helper) {
            CableBlockEntity a = placeCable(helper);
            helper.setBlock(SOURCE_POS, a.getBlockState());
            helper.setBlock(TOPOLOGY_TARGET_POS, Blocks.AIR);

            CableBlockEntity b = helper.getBlockEntity(SOURCE_POS, CableBlockEntity.class);
            if (b == null) {
                helper.fail("adjacent cable block entity missing");
                return;
            }

            b.setFaceConfig(Direction.EAST, b.getFaceConfig(Direction.EAST)
                    .withEntity(b.getFaceConfig(Direction.EAST).entity()
                            .withMode(FaceConfig.Mode.INSERT)));
            b.forceConnection(Direction.EAST);
            CableBlock.updateConnections(helper.getLevel(), helper.absolutePos(SOURCE_POS), b.getBlockState());

            BlockPos bPos = helper.absolutePos(SOURCE_POS);
            CableNetwork before = a.getNetwork(helper.getLevel());
            helper.assertTrue(hasEndpoint(before, bPos),
                    "expected adjacent cable endpoint, inserts=" + before.entityInserts()
                            + " state=" + b.getBlockState());

            helper.setBlock(SOURCE_POS, Blocks.AIR);
            CableNetwork after = a.getNetwork(helper.getLevel());
            helper.assertTrue(!hasEndpoint(after, bPos), "removed cable endpoint remained cached");
            helper.succeed();
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("entity cable topology removal");
        }
    }

    private static boolean hasEndpoint(CableNetwork network, BlockPos cablePos) {
        return network.entityInserts().stream()
                .anyMatch(endpoint -> endpoint.cablePos().equals(cablePos));
    }

    private static void tickTransfer(CableBlockEntity cable) {
        for (int tick = 0; tick < 20; tick++) {
            cable.serverTick();
        }
    }

    private static final class EntityTickTallMobTest extends GameTestInstance {
        private EntityTickTallMobTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public void run(GameTestHelper helper) {
            CableBlockEntity cable = placeCable(helper);
            setTransferFaces(cable, cable.getFaceConfig(Direction.NORTH).entity());
            helper.spawnWithNoFreeWill(EntityTypes.SKELETON, SOURCE_POS);

            tickTransfer(cable);

            helper.assertEntityNotPresent(EntityTypes.SKELETON, SOURCE_POS);
            helper.assertEntityPresent(EntityTypes.SKELETON, DESTINATION_POS, 0.75);
            helper.succeed();
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("entity cable tick transfer of tall mob");
        }
    }

    private static final class EntityWaterSourceTest extends GameTestInstance {
        private EntityWaterSourceTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public void run(GameTestHelper helper) {
            CableBlockEntity cable = placeCable(helper);
            setTransferFaces(cable, cable.getFaceConfig(Direction.NORTH).entity());
            helper.setBlock(SOURCE_POS, Blocks.WATER);
            helper.spawnWithNoFreeWill(EntityTypes.PIG, SOURCE_POS);

            tickTransfer(cable);

            helper.assertEntityNotPresent(EntityTypes.PIG, SOURCE_POS);
            helper.assertEntityPresent(EntityTypes.PIG, DESTINATION_POS, 0.75);
            helper.succeed();
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("entity cable extraction from water");
        }
    }

    private static final class EntityWaterChamberTest extends GameTestInstance {
        private EntityWaterChamberTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public void run(GameTestHelper helper) {
            BlockState cableState = ModBlocks.ALL_CABLES.stream()
                    .map(block -> block.get())
                    .filter(block -> block.getCableType() == CableType.ENTITY
                            && block.getCableTier() == CableTier.T1)
                    .findFirst()
                    .orElseThrow()
                    .defaultBlockState();
            BlockPos bottomPos = new BlockPos(1, 1, 1);
            BlockPos waterPos = new BlockPos(1, 2, 1);
            BlockPos airPos = new BlockPos(1, 5, 1);
            BlockPos topPos = new BlockPos(1, 6, 1);
            helper.setBlock(bottomPos, cableState);
            helper.setBlock(waterPos, Blocks.WATER);
            for (int y = 3; y <= 5; y++) {
                helper.setBlock(new BlockPos(1, y, 1), Blocks.AIR);
            }
            helper.setBlock(topPos, cableState);
            for (int y = 1; y <= 6; y++) {
                helper.setBlock(new BlockPos(2, y, 1), cableState);
            }

            CableBlockEntity bottom = helper.getBlockEntity(bottomPos, CableBlockEntity.class);
            CableBlockEntity top = helper.getBlockEntity(topPos, CableBlockEntity.class);
            if (bottom == null || top == null) {
                helper.fail("entity cable block entity missing");
                return;
            }
            bottom.forceConnection(Direction.UP);
            bottom.setFaceConfig(Direction.UP, bottom.getFaceConfig(Direction.UP)
                    .withEntity(bottom.getFaceConfig(Direction.UP).entity()
                            .withMode(FaceConfig.Mode.EXTRACT)));
            top.forceConnection(Direction.DOWN);
            CableBlock.updateConnections(helper.getLevel(), helper.absolutePos(bottomPos), bottom.getBlockState());
            CableBlock.updateConnections(helper.getLevel(), helper.absolutePos(topPos), top.getBlockState());

            helper.spawnWithNoFreeWill(EntityTypes.SKELETON, waterPos);
            tickTransfer(bottom);

            helper.assertEntityNotPresent(EntityTypes.SKELETON, waterPos);
            helper.assertEntityPresent(EntityTypes.SKELETON, airPos, 0.75);
            helper.succeed();
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("entity cable water chamber transfer of tall mob");
        }
    }

    private static final class EntitySlabSourceTest extends GameTestInstance {
        private EntitySlabSourceTest(TestData<Holder<TestEnvironmentDefinition<?>>> data) {
            super(data);
        }

        @Override
        public void run(GameTestHelper helper) {
            CableBlockEntity cable = placeCable(helper);
            setTransferFaces(cable, cable.getFaceConfig(Direction.NORTH).entity());
            helper.setBlock(SOURCE_POS, Blocks.STONE_SLAB);
            var pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, SOURCE_POS);
            pig.setPos(pig.getX(), pig.getY() + 0.51, pig.getZ());

            tickTransfer(cable);

            helper.assertEntityNotPresent(EntityTypes.PIG, SOURCE_POS);
            helper.assertEntityPresent(EntityTypes.PIG, DESTINATION_POS, 0.75);
            helper.succeed();
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("entity cable extraction from a slab cell");
        }
    }
}
