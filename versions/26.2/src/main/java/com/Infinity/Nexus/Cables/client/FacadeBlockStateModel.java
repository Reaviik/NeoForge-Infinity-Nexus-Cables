package com.Infinity.Nexus.Cables.client;

import com.Infinity.Nexus.Cables.blocks.CableModelData;
import com.Infinity.Nexus.Cables.components.FacadeData;
import com.Infinity.Nexus.Cables.config.CableClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.DelegateBlockStateModel;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class FacadeBlockStateModel extends DelegateBlockStateModel {
    private final Map<BlockState, BlockStateModel> models;

    public FacadeBlockStateModel(BlockStateModel delegate, Map<BlockState, BlockStateModel> models) {
        super(delegate);
        this.models = models;
    }

    @Override
    public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random,
                             List<BlockStateModelPart> parts) {
        FacadeData facades = level.getModelData(pos).get(CableModelData.FACADES);
        if (facades == null || facades.isEmpty()) {
            super.collectParts(level, pos, state, random, parts);
            return;
        }

        boolean renderCable = CableClientConfig.renderCableUnderFacade();
        if (renderCable) {
            super.collectParts(level, pos, state, random, parts);
        }

        if (facades.isFull()) {
            BlockState coverState = facades.get(Direction.NORTH);
            BlockStateModel cover = coverState == null ? null : this.models.get(coverState);
            if (cover != null) {
                List<BlockStateModelPart> coverParts = new ArrayList<>();
                cover.collectParts(level, pos, coverState, random, coverParts);
                FacadeModelPart full = FacadeModelPart.create(coverParts, null, tintColors(level, pos, coverState));
                if (full != null) {
                    parts.add(full);
                    return;
                }
            }
            if (!renderCable) {
                super.collectParts(level, pos, state, random, parts);
            }
        }

        for (Direction direction : Direction.values()) {
            BlockState coverState = facades.get(direction);
            if (coverState == null) {
                continue;
            }
            BlockStateModel cover = this.models.get(coverState);
            if (cover == null) {
                continue;
            }
            List<BlockStateModelPart> coverParts = new ArrayList<>();
            cover.collectParts(level, pos, coverState, random, coverParts);
            FacadeModelPart part = FacadeModelPart.create(coverParts, direction, tintColors(level, pos, coverState));
            if (part != null) {
                parts.add(part);
            }
        }
    }

    @Override
    public Material.Baked particleMaterial(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        FacadeData facades = level.getModelData(pos).get(CableModelData.FACADES);
        if (facades != null) {
            for (Direction direction : Direction.values()) {
                BlockState coverState = facades.get(direction);
                if (coverState == null) {
                    continue;
                }
                BlockStateModel cover = this.models.get(coverState);
                if (cover != null) {
                    return cover.particleMaterial(level, pos, coverState);
                }
            }
        }
        return super.particleMaterial(level, pos, state);
    }

    @Override
    public int materialFlags(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        FacadeData facades = level.getModelData(pos).get(CableModelData.FACADES);
        if (facades == null || facades.isEmpty()) {
            return super.materialFlags(level, pos, state);
        }

        int flags = CableClientConfig.renderCableUnderFacade() ? super.materialFlags(level, pos, state) : 0;
        if (facades.isFull()) {
            BlockState coverState = facades.get(Direction.NORTH);
            BlockStateModel cover = coverState == null ? null : this.models.get(coverState);
            if (cover != null) {
                return flags | cover.materialFlags(level, pos, coverState);
            }
        }

        for (Direction direction : Direction.values()) {
            BlockState coverState = facades.get(direction);
            if (coverState == null) {
                continue;
            }
            BlockStateModel cover = this.models.get(coverState);
            if (cover != null) {
                flags |= cover.materialFlags(level, pos, coverState);
            }
        }
        return flags;
    }

    private static int[] tintColors(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        List<BlockTintSource> sources = Minecraft.getInstance().getBlockColors().getTintSources(state);
        if (sources.isEmpty()) {
            return new int[0];
        }
        int[] colors = new int[sources.size()];
        for (int i = 0; i < sources.size(); i++) {
            colors[i] = sources.get(i).colorInWorld(state, level, pos);
        }
        return colors;
    }
}
