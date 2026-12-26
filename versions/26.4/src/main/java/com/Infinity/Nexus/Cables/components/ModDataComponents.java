package com.Infinity.Nexus.Cables.components;

import com.Infinity.Nexus.InfinityNexusCables;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModDataComponents {
    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, InfinityNexusCables.MOD_ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BlockState>> FACADE_STATE =
            DATA_COMPONENTS.registerComponentType("facade_state",
                    builder -> builder.persistent(BlockState.CODEC));

    private ModDataComponents() {
    }
}
