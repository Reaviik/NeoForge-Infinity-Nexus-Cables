package com.Infinity.Nexus.Cables.items;

import com.Infinity.Nexus.InfinityNexusCables;
import com.Infinity.Nexus.Cables.blocks.ModBlocks;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

public class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InfinityNexusCables.MOD_ID);

    public static final DeferredItem<WrenchItem> WRENCH = ITEMS.registerItem("wrench", WrenchItem::new);
    public static final DeferredItem<FacadeItem> FACADE = ITEMS.registerItem("facade", FacadeItem::new);

    public static final List<DeferredItem<CableItem>> ALL_CABLES = ModBlocks.ALL_CABLES.stream()
            .map(block -> ITEMS.registerItem(block.getKey().identifier().getPath(), props -> new CableItem(block.get(), props)))
            .toList();
}
