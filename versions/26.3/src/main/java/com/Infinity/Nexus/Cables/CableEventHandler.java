package com.Infinity.Nexus.Cables;

import com.Infinity.Nexus.Cables.blocks.CableBlock;
import com.Infinity.Nexus.Cables.blocks.CableBlockEntity;
import com.Infinity.Nexus.Cables.items.FacadeItem;
import com.Infinity.Nexus.Cables.items.WrenchItem;
import com.Infinity.Nexus.InfinityNexusCables;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.TriState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = InfinityNexusCables.MOD_ID)
public class CableEventHandler {
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND) return;

        BlockPos pos = event.getPos();
        BlockState state = event.getLevel().getBlockState(pos);
        if (!(state.getBlock() instanceof CableBlock)) return;

        if (player.getMainHandItem().getItem() instanceof WrenchItem) {
            if (player.isShiftKeyDown()) {
                event.setUseBlock(TriState.TRUE);
                event.setUseItem(TriState.FALSE);
            }
            return;
        }

        if (event.getLevel().isClientSide()) return;
        if (player.isShiftKeyDown()) return;
        if (player.getMainHandItem().getItem() instanceof FacadeItem) return;

        Direction face = resolveTargetFace(state, pos, event.getHitVec());
        if (face == null) return;

        if (!state.getValue(CableBlock.getProperty(face))) return;

        BlockPos neighborPos = pos.relative(face);
        BlockState neighborState = event.getLevel().getBlockState(neighborPos);
        if (neighborState.getBlock() instanceof CableBlock) return;

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        Player player = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (!player.isShiftKeyDown()) return;
        if (!(player.getMainHandItem().getItem() instanceof WrenchItem)) return;

        BlockPos pos = event.getPos();
        if (!(event.getLevel().getBlockState(pos).getBlock() instanceof CableBlock)) return;

        event.setCanceled(true);
        if (event.getLevel().isClientSide()) return;
        if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) return;
        if (!event.getLevel().mayInteract(player, pos)) return;

        if (!(event.getLevel().getBlockEntity(pos) instanceof CableBlockEntity be)) return;

        Direction face = event.getFace();
        if (face == null) return;

        BlockState facade = be.getFacade(face);
        if (facade == null) return;

        be.setFacadeAll(null);
        Block.popResourceFromFace(event.getLevel(), pos, face, FacadeItem.createStack(facade));
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!isWrenchCopyInteraction(event.getEntity(), event.getHand())) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    @SubscribeEvent
    public static void onAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (!isWrenchCopyInteraction(player, InteractionHand.MAIN_HAND)) return;
        event.setCanceled(true);
    }

    public static boolean isWrenchCopyInteraction(Player player, InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND
                && player.isShiftKeyDown()
                && player.getMainHandItem().getItem() instanceof WrenchItem;
    }

    @Nullable
    public static Direction resolveConfigFace(Player player, BlockState state, BlockPos pos, BlockHitResult hit) {
        if (!(state.getBlock() instanceof CableBlock)) return null;
        if (player.getMainHandItem().getItem() instanceof WrenchItem) return null;
        if (player.getMainHandItem().getItem() instanceof FacadeItem) return null;
        return resolveTargetFace(state, pos, hit);
    }

    public static Direction resolveTargetFace(BlockState state, BlockPos pos, BlockHitResult hit) {
        var loc = hit.getLocation();
        double dx = loc.x - pos.getX() - 0.5;
        double dy = loc.y - pos.getY() - 0.5;
        double dz = loc.z - pos.getZ() - 0.5;
        double adx = Math.abs(dx), ady = Math.abs(dy), adz = Math.abs(dz);

        Direction armFace = null;
        if (adx > 0.19 && adx >= ady && adx >= adz) {
            armFace = dx > 0 ? Direction.EAST : Direction.WEST;
        } else if (ady > 0.19 && ady >= adx && ady >= adz) {
            armFace = dy > 0 ? Direction.UP : Direction.DOWN;
        } else if (adz > 0.19) {
            armFace = dz > 0 ? Direction.SOUTH : Direction.NORTH;
        }
        if (armFace != null && state.getValue(CableBlock.getProperty(armFace))) {
            return armFace;
        }

        Direction hitDir = hit.getDirection();
        return state.getValue(CableBlock.getProperty(hitDir)) ? hitDir : null;
    }
}
