package com.Infinity.Nexus.Cables.items;

import com.Infinity.Nexus.Cables.components.ModDataComponents;
import com.Infinity.Nexus.Cables.config.CableConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jetbrains.annotations.Nullable;

public class FacadeItem extends Item {
    public FacadeItem(Properties properties) {
        super(properties);
    }

    public static @Nullable BlockState getState(ItemStack stack) {
        return stack.get(ModDataComponents.FACADE_STATE.get());
    }

    public static ItemStack createStack(BlockState state) {
        ItemStack stack = new ItemStack(ModItems.FACADE.get());
        stack.set(ModDataComponents.FACADE_STATE.get(), state);
        return stack;
    }

    public static @Nullable BlockState copyOf(BlockState state) {
        if (state.isAir() || state.hasBlockEntity() || state.getBlock() instanceof LiquidBlock) {
            return null;
        }
        if (state.getRenderShape() != RenderShape.MODEL) {
            return null;
        }

        BlockState copy = state;
        if (copy.hasProperty(BlockStateProperties.WATERLOGGED)) {
            copy = copy.setValue(BlockStateProperties.WATERLOGGED, false);
        }
        if (copy.hasProperty(BlockStateProperties.POWERED)) {
            copy = copy.setValue(BlockStateProperties.POWERED, false);
        }
        return copy;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (!player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }

        ItemStack stack = player.getItemInHand(hand);
        if (getState(stack) == null) {
            return InteractionResult.PASS;
        }
        if (!CableConfig.coversEnabled()) {
            return InteractionResult.FAIL;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        stack.remove(ModDataComponents.FACADE_STATE.get());
        player.sendOverlayMessage(Component.translatable("item.infinity_nexus_cables.facade.cleared"));
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getHand() != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (!CableConfig.coversEnabled()) {
            return InteractionResult.FAIL;
        }
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }

        ItemStack stack = context.getItemInHand();
        if (getState(stack) != null && !player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (!context.getLevel().mayInteract(player, context.getClickedPos())
                || !player.mayUseItemAt(context.getClickedPos(), context.getClickedFace(), stack)) {
            return InteractionResult.FAIL;
        }

        BlockState copy = copyOf(context.getLevel().getBlockState(context.getClickedPos()));
        if (copy == null) {
            return InteractionResult.FAIL;
        }
        if (context.getLevel().isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        stack.set(ModDataComponents.FACADE_STATE.get(), copy);
        player.sendOverlayMessage(Component.translatable("item.infinity_nexus_cables.facade.copied",
                copy.getBlock().getName()));
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean doesSneakBypassUse(ItemStack stack, LevelReader level, BlockPos pos, Player player) {
        return true;
    }

    @Override
    public Component getName(ItemStack stack) {
        BlockState state = getState(stack);
        if (state == null) {
            return super.getName(stack);
        }
        return Component.translatable("item.infinity_nexus_cables.facade.named", state.getBlock().getName());
    }
}
