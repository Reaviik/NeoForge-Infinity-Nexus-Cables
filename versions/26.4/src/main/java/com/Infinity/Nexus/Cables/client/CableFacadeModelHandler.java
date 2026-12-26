package com.Infinity.Nexus.Cables.client;

import com.Infinity.Nexus.Cables.blocks.CableBlock;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

public final class CableFacadeModelHandler {
    private CableFacadeModelHandler() {
    }

    public static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        Map<BlockState, BlockStateModel> baked = event.getBakingResult().blockStateModels();
        Map<BlockState, BlockStateModel> originals = new HashMap<>(baked);
        Map<BlockStateModel, FacadeBlockStateModel> wrappers = new IdentityHashMap<>();

        for (Map.Entry<BlockState, BlockStateModel> entry : baked.entrySet()) {
            if (!(entry.getKey().getBlock() instanceof CableBlock) || entry.getValue() == null) {
                continue;
            }
            BlockStateModel base = entry.getValue();
            FacadeBlockStateModel wrapper = wrappers.get(base);
            if (wrapper == null) {
                wrapper = new FacadeBlockStateModel(base, originals);
                wrappers.put(base, wrapper);
            }
            entry.setValue(wrapper);
        }
    }
}
