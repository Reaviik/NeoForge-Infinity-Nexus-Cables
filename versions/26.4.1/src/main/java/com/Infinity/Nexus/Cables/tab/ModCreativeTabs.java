package com.Infinity.Nexus.Cables.tab;

import com.Infinity.Nexus.Cables.blocks.CableBlock;
import com.Infinity.Nexus.Cables.components.CableType;
import com.Infinity.Nexus.Cables.config.CableConfig;
import com.Infinity.Nexus.Cables.items.ModItems;
import com.Infinity.Nexus.Cables.network.GasSupport;
import com.Infinity.Nexus.InfinityNexusCables;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, InfinityNexusCables.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = CREATIVE_TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.infinity_nexus_cables"))
            .icon(() -> new ItemStack(ModItems.ALL_CABLES.getLast().get()))
            .displayItems((parameters, output) -> {
                output.accept(ModItems.WRENCH.get());
                if (CableConfig.coversEnabled()) {
                    output.accept(ModItems.FACADE.get());
                }
                ModItems.ALL_CABLES.stream()
                        .filter(item -> GasSupport.isAvailable()
                                || !(item.get().getBlock() instanceof CableBlock cable)
                                || cable.getCableType() != CableType.GAS)
                        .forEach(item -> output.accept(item.get()));
            })
            .build());
}
