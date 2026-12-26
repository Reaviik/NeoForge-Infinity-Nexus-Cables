package com.Infinity.Nexus.Cables.items;

import com.Infinity.Nexus.Cables.blocks.CableBlock;
import com.Infinity.Nexus.Cables.components.CableTier;
import com.Infinity.Nexus.Cables.components.CableType;
import com.Infinity.Nexus.Cables.config.CableConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

import java.util.function.Consumer;

public class CableItem extends BlockItem {
    public CableItem(Block block, Properties properties) {
        super(block, properties);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        if (!(this.getBlock() instanceof CableBlock cable)) return;

        CableType type = cable.getCableType();
        CableTier tier = cable.getCableTier();

        if (type == CableType.UNIVERSAL) {
            tooltip.accept(Component.translatable("tooltip.infinity_nexus_cables.universal_config").withStyle(ChatFormatting.GRAY));
            return;
        }

        if (type == CableType.REDSTONE) {
            tooltip.accept(Component.translatable("tooltip.infinity_nexus_cables.redstone_ticks", CableConfig.ticks(type, type, tier)).withStyle(ChatFormatting.GRAY));
            tooltip.accept(Component.translatable("tooltip.infinity_nexus_cables.hops", CableConfig.hops(type, type, tier)).withStyle(ChatFormatting.GRAY));
            return;
        }

        tooltip.accept(Component.translatable("tooltip.infinity_nexus_cables.ticks", CableConfig.ticks(type, type, tier)).withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.infinity_nexus_cables.transfer", CableConfig.transferAmount(type, type, tier)).withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.infinity_nexus_cables.operations", CableConfig.operationsPerTick(type, type, tier)).withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.infinity_nexus_cables.hops", CableConfig.hops(type, type, tier)).withStyle(ChatFormatting.GRAY));
        if (type == CableType.ENTITY) {
            tooltip.accept(Component.translatable("tooltip.infinity_nexus_cables.entity_size",
                    CableConfig.entityMaxWidth(tier), CableConfig.entityMaxHeight(tier)).withStyle(ChatFormatting.GRAY));
            tooltip.accept(Component.translatable("tooltip.infinity_nexus_cables.entity_categories").withStyle(ChatFormatting.GRAY));
        }
    }
}
