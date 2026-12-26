package com.Infinity.Nexus.Cables.blocks;

import com.Infinity.Nexus.InfinityNexusCables;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(BuiltInRegistries.BLOCK_ENTITY_TYPE, InfinityNexusCables.MOD_ID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CableBlockEntity>> CABLE =
            BLOCK_ENTITIES.register("cable", () -> new BlockEntityType<>(
                    CableBlockEntity::new,
                    ModBlocks.ALL_CABLES.stream().map(block -> (Block) block.get()).toArray(Block[]::new)
            ));
}
