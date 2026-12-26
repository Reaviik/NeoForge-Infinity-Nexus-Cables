package com.Infinity.Nexus.Cables.blocks;

import com.Infinity.Nexus.InfinityNexusCables;
import com.Infinity.Nexus.Cables.components.CableTier;
import com.Infinity.Nexus.Cables.components.CableType;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(InfinityNexusCables.MOD_ID);

    public static final List<DeferredBlock<CableBlock>> ALL_CABLES = buildCables();

    private static List<DeferredBlock<CableBlock>> buildCables() {
        List<DeferredBlock<CableBlock>> cables = new ArrayList<>();
        for (CableType type : CableType.values()) {
            for (CableTier tier : CableTier.values()) {
                cables.add(BLOCKS.registerBlock(cableName(type, tier), props -> new CableBlock(type, tier,
                        props.mapColor(MapColor.COLOR_GRAY).strength(0.5F).sound(BlockSoundSets.METAL).noOcclusion()
                                .forceSolidOn()
                                .dynamicShape()
                                .isRedstoneConductor((state, level, pos) -> false)
                                .isSuffocating((state, level, pos) -> false)
                                .isViewBlocking((state, level, pos, nearPlane) -> false))));
            }
        }
        return List.copyOf(cables);
    }

    private static String cableName(CableType type, CableTier tier) {
        return "cable_" + type.name().toLowerCase(Locale.ROOT) + "_t" + (tier.ordinal() + 1);
    }
}
