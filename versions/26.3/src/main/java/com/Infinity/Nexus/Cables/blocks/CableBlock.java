package com.Infinity.Nexus.Cables.blocks;

import com.Infinity.Nexus.Cables.CableEventHandler;
import com.Infinity.Nexus.Cables.components.CableTier;
import com.Infinity.Nexus.Cables.components.CableType;
import com.Infinity.Nexus.Cables.components.FaceConfig;
import com.Infinity.Nexus.Cables.components.ModDataComponents;
import com.Infinity.Nexus.Cables.config.CableConfig;
import com.Infinity.Nexus.Cables.items.FacadeItem;
import com.Infinity.Nexus.Cables.items.WrenchItem;
import com.Infinity.Nexus.Cables.network.CableNetwork;
import com.Infinity.Nexus.Cables.network.GasSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class CableBlock extends Block implements EntityBlock, SimpleWaterloggedBlock {
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
    public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
    public static final BooleanProperty EAST = BlockStateProperties.EAST;
    public static final BooleanProperty WEST = BlockStateProperties.WEST;
    public static final BooleanProperty UP = BlockStateProperties.UP;
    public static final BooleanProperty DOWN = BlockStateProperties.DOWN;

    public static final BooleanProperty EXTRACT_NORTH = BooleanProperty.create("extract_north");
    public static final BooleanProperty EXTRACT_SOUTH = BooleanProperty.create("extract_south");
    public static final BooleanProperty EXTRACT_EAST = BooleanProperty.create("extract_east");
    public static final BooleanProperty EXTRACT_WEST = BooleanProperty.create("extract_west");
    public static final BooleanProperty EXTRACT_UP = BooleanProperty.create("extract_up");
    public static final BooleanProperty EXTRACT_DOWN = BooleanProperty.create("extract_down");

    private final CableType cableType;
    private final CableTier cableTier;

    public CableBlock(CableType type, CableTier tier, Properties properties) {
        super(properties);
        this.cableType = type;
        this.cableTier = tier;
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(NORTH, false)
                .setValue(SOUTH, false)
                .setValue(EAST, false)
                .setValue(WEST, false)
                .setValue(UP, false)
                .setValue(DOWN, false)
                .setValue(EXTRACT_NORTH, false)
                .setValue(EXTRACT_SOUTH, false)
                .setValue(EXTRACT_EAST, false)
                .setValue(EXTRACT_WEST, false)
                .setValue(EXTRACT_UP, false)
                .setValue(EXTRACT_DOWN, false)
                .setValue(WATERLOGGED, false));
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        FluidState fluidState = context.getLevel().getFluidState(context.getClickedPos());
        return defaultBlockState().setValue(WATERLOGGED, fluidState.is(Fluids.WATER));
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction directionToNeighbour, BlockPos neighbourPos, BlockState neighbourState,
                                     RandomSource random) {
        if (state.getValue(WATERLOGGED)) {
            ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return super.updateShape(state, level, ticks, pos, directionToNeighbour, neighbourPos, neighbourState, random);
    }

    public CableType getCableType() { return cableType; }
    public CableTier getCableTier() { return cableTier; }

    private static final VoxelShape CORE = Shapes.box(5.0/16, 5.0/16, 5.0/16, 11.0/16, 11.0/16, 11.0/16);
    private static final VoxelShape NORTH_SHAPE = Shapes.box(5.0/16, 5.0/16, 0, 11.0/16, 11.0/16, 5.0/16);
    private static final VoxelShape SOUTH_SHAPE = Shapes.box(5.0/16, 5.0/16, 11.0/16, 11.0/16, 11.0/16, 1.0);
    private static final VoxelShape EAST_SHAPE = Shapes.box(11.0/16, 5.0/16, 5.0/16, 1.0, 11.0/16, 11.0/16);
    private static final VoxelShape WEST_SHAPE = Shapes.box(0, 5.0/16, 5.0/16, 5.0/16, 11.0/16, 11.0/16);
    private static final VoxelShape UP_SHAPE = Shapes.box(5.0/16, 11.0/16, 5.0/16, 11.0/16, 1.0, 11.0/16);
    private static final VoxelShape DOWN_SHAPE = Shapes.box(5.0/16, 0, 5.0/16, 11.0/16, 5.0/16, 11.0/16);
    private static final BooleanProperty[] CONNECTION_PROPERTIES = {NORTH, SOUTH, EAST, WEST, UP, DOWN};
    private static final VoxelShape[] CONNECTION_SHAPES = {NORTH_SHAPE, SOUTH_SHAPE, EAST_SHAPE, WEST_SHAPE, UP_SHAPE, DOWN_SHAPE};
    private static final VoxelShape[] CABLE_SHAPES = buildCableShapes();

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, SOUTH, EAST, WEST, UP, DOWN);
        builder.add(EXTRACT_NORTH, EXTRACT_SOUTH, EXTRACT_EAST, EXTRACT_WEST, EXTRACT_UP, EXTRACT_DOWN);
        builder.add(WATERLOGGED);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return cableOrFacadeShape(state, level, pos, context, false);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return hasCollision ? cableOrFacadeShape(state, level, pos, context, true) : Shapes.empty();
    }

    private static VoxelShape cableOrFacadeShape(BlockState state, BlockGetter level, BlockPos pos,
                                                 CollisionContext context, boolean collision) {
        if (level.getBlockEntity(pos) instanceof CableBlockEntity be && be.hasFacade()) {
            if (!be.isFullFacade()) {
                return Shapes.block();
            }
            BlockState facade = be.getFacade(Direction.UP);
            if (facade == null || facade.getBlock() instanceof EntityBlock) {
                return Shapes.block();
            }
            return collision
                    ? facade.getCollisionShape(level, pos, context)
                    : facade.getShape(level, pos, context);
        }
        return cableShape(state);
    }

    private static VoxelShape cableShape(BlockState state) {
        int mask = 0;
        for (int i = 0; i < CONNECTION_PROPERTIES.length; i++) {
            if (state.getValue(CONNECTION_PROPERTIES[i])) {
                mask |= 1 << i;
            }
        }
        return CABLE_SHAPES[mask];
    }

    private static VoxelShape[] buildCableShapes() {
        VoxelShape[] shapes = new VoxelShape[1 << CONNECTION_PROPERTIES.length];
        for (int mask = 0; mask < shapes.length; mask++) {
            VoxelShape shape = CORE;
            for (int i = 0; i < CONNECTION_PROPERTIES.length; i++) {
                if ((mask & (1 << i)) != 0) {
                    shape = Shapes.or(shape, CONNECTION_SHAPES[i]);
                }
            }
            shapes[mask] = shape;
        }
        return shapes;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    private boolean hasRedstoneChannel() {
        return cableType == CableType.REDSTONE || cableType == CableType.UNIVERSAL;
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return hasRedstoneChannel();
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        if (!hasRedstoneChannel()) return 0;
        Direction face = direction.getOpposite();
        if (!state.getValue(getProperty(face))) return 0;
        return level.getBlockEntity(pos) instanceof CableBlockEntity be ? be.getSignalOutput(face) : 0;
    }

    @Override
    protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return getSignal(state, level, pos, direction);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = new ArrayList<>(super.getDrops(state, params));
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof CableBlockEntity be && be.hasFacade()) {
            List<BlockState> covered = be.coveredFaces();
            if (!covered.isEmpty()) {
                drops.add(FacadeItem.createStack(covered.getFirst()));
            }
        }
        return drops;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                          InteractionHand hand, BlockHitResult hit) {
        boolean cableTool = stack.getItem() instanceof FacadeItem || stack.getItem() instanceof WrenchItem;
        if (cableTool && hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;

        if (stack.getItem() instanceof FacadeItem) {
            return applyFacade(stack, level, pos, player, hit);
        }
        if (!(stack.getItem() instanceof WrenchItem)) return InteractionResult.PASS;

        Direction face = CableEventHandler.resolveTargetFace(state, pos, hit);
        if (face == null) face = hit.getDirection();
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof CableBlockEntity be)) return InteractionResult.PASS;

        if (!player.isShiftKeyDown()) {
            be.setFaceConfig(face, toggleModes(be.getCableType(), be.getFaceConfig(face)));
            return InteractionResult.SUCCESS;
        }

        BlockPos neighborPos = pos.relative(face);
        BlockState neighborState = level.getBlockState(neighborPos);
        Direction opposite = face.getOpposite();
        CableBlockEntity neighborBe = level.getBlockEntity(neighborPos) instanceof CableBlockEntity cableBe ? cableBe : null;

        if (state.getValue(getProperty(face))) {
            be.disableConnection(face);
            level.setBlock(pos, state.setValue(getProperty(face), false)
                    .setValue(getExtractProperty(face), false), 3);
            if (neighborBe != null) {
                neighborBe.disableConnection(opposite);
            }
        } else {
            boolean targetCable = neighborState.getBlock() instanceof CableBlock neighborCable
                    && canConnectTypes(be.getCableType(), neighborCable.getCableType());
            if (!targetCable && !hasManualTarget(level, neighborPos, opposite, be.getCableType())) {
                return InteractionResult.SUCCESS;
            }
            be.forceConnection(face);
            level.setBlock(pos, state.setValue(getProperty(face), true), 3);
            if (neighborBe != null) {
                neighborBe.enableConnection(opposite);
            }
        }
        notifyAdjacentCables(level, pos);
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult applyFacade(ItemStack stack, Level level, BlockPos pos, Player player,
                                                  BlockHitResult hit) {
        if (!CableConfig.coversEnabled()) {
            return InteractionResult.FAIL;
        }
        if (!(level.getBlockEntity(pos) instanceof CableBlockEntity be)) {
            return InteractionResult.PASS;
        }

        BlockState facade = FacadeItem.getState(stack);
        if (be.hasFacade() && !player.isShiftKeyDown()) {
            if (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, hit.getDirection(), stack)) {
                return InteractionResult.FAIL;
            }
            BlockState stored = facadeAt(be, hit.getDirection());
            if (stored == null) {
                sendFacadeMessage(level, player, Component.translatable("message.infinity_nexus_cables.facade_none"));
                return InteractionResult.FAIL;
            }
            if (level.isClientSide()) {
                return InteractionResult.SUCCESS;
            }

            stack.set(ModDataComponents.FACADE_STATE.get(), stored);
            player.sendOverlayMessage(Component.translatable("item.infinity_nexus_cables.facade.cloned",
                    stored.getBlock().getName()));
            return InteractionResult.SUCCESS;
        }

        if (facade == null) {
            sendFacadeMessage(level, player, Component.translatable("message.infinity_nexus_cables.facade_empty"));
            return InteractionResult.FAIL;
        }
        if (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, hit.getDirection(), stack)) {
            return InteractionResult.FAIL;
        }
        if (be.isFullFacade() && facade.equals(be.getFacade(Direction.UP))) {
            return InteractionResult.SUCCESS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        be.setFacadeAll(facade);
        if (!player.hasInfiniteMaterials()) {
            stack.shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    private static @Nullable BlockState facadeAt(CableBlockEntity be, Direction face) {
        BlockState facade = be.getFacade(face);
        if (facade != null) {
            return facade;
        }
        for (Direction direction : Direction.values()) {
            facade = be.getFacade(direction);
            if (facade != null) {
                return facade;
            }
        }
        return null;
    }

    private static void sendFacadeMessage(Level level, Player player, Component message) {
        if (!level.isClientSide()) {
            player.sendOverlayMessage(message);
        }
    }

    private static FaceConfig toggleModes(CableType type, FaceConfig config) {
        return switch (type) {
            case ITEM -> config.withItem(config.item().withMode(toggle(config.item().mode())));
            case FLUID -> config.withFluid(config.fluid().withMode(toggle(config.fluid().mode())));
            case ENERGY -> config.withEnergy(config.energy().withMode(toggle(config.energy().mode())));
            case REDSTONE -> config.withRedstone(config.redstone().withMode(toggle(config.redstone().mode())));
            case GAS -> config.withGas(config.gas().withMode(toggle(config.gas().mode())));
            case ENTITY -> config.withEntity(config.entity().withMode(toggle(config.entity().mode())));
            case UNIVERSAL -> config
                    .withItem(config.item().withMode(toggle(config.item().mode())))
                    .withFluid(config.fluid().withMode(toggle(config.fluid().mode())))
                    .withEnergy(config.energy().withMode(toggle(config.energy().mode())))
                    .withRedstone(config.redstone().withMode(toggle(config.redstone().mode())))
                    .withGas(config.gas().withMode(toggle(config.gas().mode())))
                    .withEntity(config.entity().withMode(toggle(config.entity().mode())));
        };
    }

    private static FaceConfig.Mode toggle(FaceConfig.Mode mode) {
        return mode == FaceConfig.Mode.EXTRACT ? FaceConfig.Mode.INSERT : FaceConfig.Mode.EXTRACT;
    }

    private static boolean hasManualTarget(Level level, BlockPos pos, Direction side, CableType type) {
        if (type == CableType.ENTITY || type == CableType.UNIVERSAL) {
            BlockState neighborState = level.getBlockState(pos);
            if (neighborState.getBlock() instanceof CableBlock cable) {
                return canConnectTypes(type, cable.getCableType());
            }
            return true;
        }
        if (type == CableType.ITEM || type == CableType.UNIVERSAL) {
            if (level.getCapability(Capabilities.Item.BLOCK, pos, side) != null) return true;
        }
        if (type == CableType.FLUID || type == CableType.UNIVERSAL) {
            if (level.getCapability(Capabilities.Fluid.BLOCK, pos, side) != null) return true;
        }
        if (type == CableType.ENERGY || type == CableType.UNIVERSAL) {
            if (level.getCapability(Capabilities.Energy.BLOCK, pos, side) != null) return true;
        }
        if (type == CableType.GAS || type == CableType.UNIVERSAL) {
            if (GasSupport.hasCapability(level, pos, side)) return true;
        }
        if (type == CableType.REDSTONE || type == CableType.UNIVERSAL) {
            return !level.getBlockState(pos).isAir();
        }
        return false;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CableBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) return null;
        return (lvl, pos, st, be) -> {
            if (be instanceof CableBlockEntity cable) cable.serverTick();
        };
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!level.isClientSide()) {
            CableNetwork.markTopologyChanged(level);
        }
        updateConnections(level, pos, state);
        notifyAdjacentCables(level, pos);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, block, orientation, movedByPiston);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof CableBlockEntity be) {
            be.markConnectionsDirty();
        }
    }

    @Override
    public void destroy(LevelAccessor level, BlockPos pos, BlockState state) {
        super.destroy(level, pos, state);
        if (level instanceof Level l && !l.isClientSide()) {
            CableNetwork.markTopologyChanged(l);
            notifyAdjacentCables(l, pos);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        CableNetwork.markTopologyChanged(level);
        notifyAdjacentCables(level, pos);
    }

    public static void notifyAdjacentCables(Level level, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            BlockPos neighborPos = pos.relative(dir);
            BlockState neighborState = level.getBlockState(neighborPos);
            if (neighborState.getBlock() instanceof CableBlock) {
                updateConnections(level, neighborPos, neighborState);
            }
        }
    }

    public static void updateConnections(Level level, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof CableBlock block)) return;
        BlockState newState = state;
        CableType type = block.getCableType();
        CableBlockEntity be = level.getBlockEntity(pos) instanceof CableBlockEntity cableBe ? cableBe : null;
        for (Direction dir : Direction.values()) {
            BlockPos neighborPos = pos.relative(dir);
            Direction opposite = dir.getOpposite();
            BlockState neighborState = level.getBlockState(neighborPos);
            boolean isCable = neighborState.getBlock() instanceof CableBlock nb && canConnectTypes(type, nb.getCableType());
            CableBlockEntity neighborBe = level.getBlockEntity(neighborPos) instanceof CableBlockEntity cableBe
                    ? cableBe : null;
            if (isCable && neighborBe != null && neighborBe.getFaceConfig(opposite).isDisabled()) {
                isCable = false;
            }
            boolean hasItemCap = level.getCapability(Capabilities.Item.BLOCK, neighborPos, opposite) != null;
            boolean hasFluidCap = level.getCapability(Capabilities.Fluid.BLOCK, neighborPos, opposite) != null;
            boolean hasEnergyCap = level.getCapability(Capabilities.Energy.BLOCK, neighborPos, opposite) != null;
            boolean hasGasCap = GasSupport.hasCapability(level, neighborPos, opposite);
            boolean redstoneNeighbor = !(neighborState.getBlock() instanceof CableBlock)
                    && isRedstoneConnectable(neighborState);

            boolean matches = isCable;
            if (type == CableType.ITEM) matches |= hasItemCap;
            else if (type == CableType.FLUID) matches |= hasFluidCap;
            else if (type == CableType.ENERGY) matches |= hasEnergyCap;
            else if (type == CableType.REDSTONE) matches |= redstoneNeighbor;
            else if (type == CableType.GAS) matches |= hasGasCap;
            else if (type == CableType.UNIVERSAL) matches |= hasItemCap | hasFluidCap | hasEnergyCap | hasGasCap | redstoneNeighbor;

            if (be != null) {
                if (be.getFaceConfig(dir).isDisabled() || be.isManuallyDisabled(dir)) {
                    matches = false;
                    be.cancelReconnect(dir);
                } else if (be.isManuallyForced(dir)) {
                    boolean compatible = true;
                    if (neighborState.getBlock() instanceof CableBlock neighborCable) {
                        compatible = canConnectTypes(type, neighborCable.getCableType());
                    }
                    matches = compatible && (!neighborState.isAir()
                            || type == CableType.ENTITY
                            || type == CableType.UNIVERSAL);
                    be.cancelReconnect(dir);
                } else if (matches) {
                    be.cancelReconnect(dir);
                } else if (shouldRetryReconnect(level, type, neighborState)) {
                    be.scheduleReconnect(dir, level.getGameTime());
                } else {
                    be.cancelReconnect(dir);
                }
            }

            newState = newState.setValue(getProperty(dir), matches);
            newState = newState.setValue(getExtractProperty(dir), matches && be != null && be.getFaceConfig(dir).hasExtract());
        }
        if (newState != state) {
            level.setBlock(pos, newState, 3);
            CableNetwork.markTopologyChanged(level);
        }
    }

    public static boolean isRedstoneConnectable(BlockState state) {
        if (state.isSignalSource()) return true;
        for (Property<?> property : state.getProperties()) {
            switch (property.getName()) {
                case "power", "powered", "triggered", "extended", "unstable", "open", "enabled", "crafting" -> {
                    return true;
                }
                case "lit" -> {
                    if (!(state.getBlock() instanceof EntityBlock)) return true;
                }
                default -> {
                }
            }
        }
        return false;
    }

    private static boolean canConnectTypes(CableType a, CableType b) {
        if (a == CableType.UNIVERSAL) return b == CableType.UNIVERSAL;
        return a == b;
    }

    private static boolean shouldRetryReconnect(Level level, CableType type, BlockState neighborState) {
        if (!(level instanceof ServerLevel)) return false;
        if (type == CableType.REDSTONE || type == CableType.ENTITY) return false;
        return !neighborState.isAir() && !(neighborState.getBlock() instanceof CableBlock);
    }

    public static BooleanProperty getProperty(Direction direction) {
        return switch (direction) {
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case EAST -> EAST;
            case WEST -> WEST;
            case UP -> UP;
            case DOWN -> DOWN;
        };
    }

    public static BooleanProperty getExtractProperty(Direction direction) {
        return switch (direction) {
            case NORTH -> EXTRACT_NORTH;
            case SOUTH -> EXTRACT_SOUTH;
            case EAST -> EXTRACT_EAST;
            case WEST -> EXTRACT_WEST;
            case UP -> EXTRACT_UP;
            case DOWN -> EXTRACT_DOWN;
        };
    }
}