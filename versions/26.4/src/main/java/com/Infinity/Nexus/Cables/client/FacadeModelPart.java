package com.Infinity.Nexus.Cables.client;

import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.neoforged.neoforge.client.model.quad.BakedColors;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class FacadeModelPart implements BlockStateModelPart {
    private final List<BakedQuad> unculled;
    private final Map<Direction, List<BakedQuad>> culled;
    private final Material.Baked particleMaterial;
    private final int materialFlags;
    private final boolean ambientOcclusion;

    private FacadeModelPart(List<BakedQuad> unculled, Map<Direction, List<BakedQuad>> culled,
                            Material.Baked particleMaterial, int materialFlags, boolean ambientOcclusion) {
        this.unculled = unculled;
        this.culled = culled;
        this.particleMaterial = particleMaterial;
        this.materialFlags = materialFlags;
        this.ambientOcclusion = ambientOcclusion;
    }

    public static @Nullable FacadeModelPart create(List<BlockStateModelPart> parts, @Nullable Direction onlyFace,
                                                   int[] tintColors) {
        List<BakedQuad> unculled = new ArrayList<>();
        Map<Direction, List<BakedQuad>> culled = new EnumMap<>(Direction.class);
        Material.Baked particleMaterial = null;
        boolean ambientOcclusion = true;

        for (BlockStateModelPart part : parts) {
            if (particleMaterial == null) {
                particleMaterial = part.particleMaterial();
                ambientOcclusion = part.useAmbientOcclusion();
            }
            if (onlyFace != null) {
                addQuads(culled, onlyFace, part.getQuads(onlyFace), tintColors);
            } else {
                addQuads(unculled, part.getQuads(null), tintColors);
                for (Direction direction : Direction.values()) {
                    addQuads(culled, direction, part.getQuads(direction), tintColors);
                }
            }
        }

        if (unculled.isEmpty() && culled.isEmpty()) {
            return null;
        }
        if (particleMaterial == null) {
            return null;
        }

        int flags = 0;
        for (BakedQuad quad : unculled) {
            flags |= quad.materialInfo().flags();
        }
        for (List<BakedQuad> quads : culled.values()) {
            for (BakedQuad quad : quads) {
                flags |= quad.materialInfo().flags();
            }
        }

        Map<Direction, List<BakedQuad>> culledCopy = new EnumMap<>(Direction.class);
        culled.forEach((direction, quads) -> culledCopy.put(direction, List.copyOf(quads)));
        return new FacadeModelPart(List.copyOf(unculled), culledCopy, particleMaterial, flags, ambientOcclusion);
    }

    private static void addQuads(List<BakedQuad> destination, List<BakedQuad> quads, int[] tintColors) {
        if (quads.isEmpty()) {
            return;
        }
        for (BakedQuad quad : quads) {
            destination.add(applyTint(quad, tintColors));
        }
    }

    private static void addQuads(Map<Direction, List<BakedQuad>> destination, Direction direction,
                                 List<BakedQuad> quads, int[] tintColors) {
        if (quads.isEmpty()) {
            return;
        }
        addQuads(destination.computeIfAbsent(direction, ignored -> new ArrayList<>()), quads, tintColors);
    }

    private static BakedQuad applyTint(BakedQuad quad, int[] tintColors) {
        BakedQuad.MaterialInfo info = quad.materialInfo();
        int tintIndex = info.tintIndex();
        if (tintIndex == -1) {
            return quad;
        }

        int tint = tintIndex < tintColors.length ? tintColors[tintIndex] : -1;
        BakedColors colors = quad.bakedColors();
        if (tint != -1) {
            colors = BakedColors.of(
                    ARGB.multiply(colors.color(0), tint),
                    ARGB.multiply(colors.color(1), tint),
                    ARGB.multiply(colors.color(2), tint),
                    ARGB.multiply(colors.color(3), tint));
        }

        BakedQuad.MaterialInfo stripped = new BakedQuad.MaterialInfo(info.sprite(), info.layer(),
                info.itemRenderType(), info.itemGlintRenderType(), info.itemGlintSpecialRenderType(),
                -1, info.shadeDirectionOverride(), info.lightEmission(), info.ambientOcclusion());
        return new BakedQuad(quad.position0(), quad.position1(), quad.position2(), quad.position3(),
                quad.packedUV0(), quad.packedUV1(), quad.packedUV2(), quad.packedUV3(),
                quad.direction(), stripped, quad.bakedNormals(), colors);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable Direction direction) {
        if (direction == null) {
            return unculled;
        }
        return culled.getOrDefault(direction, List.of());
    }

    @Override
    public boolean useAmbientOcclusion() {
        return ambientOcclusion;
    }

    @Override
    public Material.Baked particleMaterial() {
        return particleMaterial;
    }

    @Override
    public int materialFlags() {
        return materialFlags;
    }
}
