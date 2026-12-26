package com.Infinity.Nexus.Cables.client;

import com.Infinity.Nexus.Cables.CableEventHandler;
import com.Infinity.Nexus.Cables.blocks.CableBlock;
import com.Infinity.Nexus.Cables.blocks.CableBlockEntity;
import com.Infinity.Nexus.Cables.components.CableType;
import com.Infinity.Nexus.Cables.components.FaceConfig;
import com.Infinity.Nexus.Cables.items.FacadeItem;
import com.Infinity.Nexus.Cables.items.WrenchItem;
import com.Infinity.Nexus.Cables.network.CableNetwork;
import com.Infinity.Nexus.InfinityNexusCables;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.LineRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.joml.Vector3f;

import java.util.Map;

@EventBusSubscriber(modid = "infinity_nexus_cables", value = Dist.CLIENT)
public class CableEventHandlerClient {

    private static final RenderPipeline OVERLAY_LINES = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(InfinityNexusCables.MOD_ID, "pipeline/wrench_overlay"))
            .withVertexShader("core/rendertype_lines")
            .withFragmentShader("core/rendertype_lines")
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH)
            .withPrimitiveTopology(PrimitiveTopology.LINES)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .build();
    private static RenderType overlayLines;

    private static final VoxelShape CORE = Shapes.box(5.0 / 16, 5.0 / 16, 5.0 / 16, 11.0 / 16, 11.0 / 16, 11.0 / 16);
    private static final Map<Direction, VoxelShape> ARMS = Map.of(
            Direction.NORTH, Shapes.box(5.0 / 16, 5.0 / 16, 0, 11.0 / 16, 11.0 / 16, 5.0 / 16),
            Direction.SOUTH, Shapes.box(5.0 / 16, 5.0 / 16, 11.0 / 16, 11.0 / 16, 11.0 / 16, 1.0),
            Direction.EAST, Shapes.box(11.0 / 16, 5.0 / 16, 5.0 / 16, 1.0, 11.0 / 16, 11.0 / 16),
            Direction.WEST, Shapes.box(0, 5.0 / 16, 5.0 / 16, 5.0 / 16, 11.0 / 16, 11.0 / 16),
            Direction.UP, Shapes.box(5.0 / 16, 11.0 / 16, 5.0 / 16, 11.0 / 16, 1.0, 11.0 / 16),
            Direction.DOWN, Shapes.box(5.0 / 16, 0, 5.0 / 16, 11.0 / 16, 5.0 / 16, 11.0 / 16)
    );
    private static final Map<Direction, VoxelShape> EXTRACT_FLANGES = Map.of(
            Direction.NORTH, Shapes.box(4.0 / 16, 4.0 / 16, 0, 12.0 / 16, 12.0 / 16, 3.0 / 16),
            Direction.SOUTH, Shapes.box(4.0 / 16, 4.0 / 16, 13.0 / 16, 12.0 / 16, 12.0 / 16, 1.0),
            Direction.EAST, Shapes.box(13.0 / 16, 4.0 / 16, 4.0 / 16, 1.0, 12.0 / 16, 12.0 / 16),
            Direction.WEST, Shapes.box(0, 4.0 / 16, 4.0 / 16, 3.0 / 16, 12.0 / 16, 12.0 / 16),
            Direction.UP, Shapes.box(4.0 / 16, 13.0 / 16, 4.0 / 16, 12.0 / 16, 1.0, 12.0 / 16),
            Direction.DOWN, Shapes.box(4.0 / 16, 0, 4.0 / 16, 12.0 / 16, 3.0 / 16, 12.0 / 16)
    );
    private static final VoxelShape SCAN_AREA = Shapes.box(
            0.002, 0.002, 0.002, 0.998, 0.998, 0.998);
    private static final int INSERT_COLOR = 0xCC55C8FF;
    private static final int EXTRACT_COLOR = 0xCCFFB74D;
    private static final int TARGET_COLOR = 0xFFFFE066;
    private static final int CORE_COLOR = 0x99FFFFFF;
    private static final float LINE_WIDTH = 1.5F;
    private static final long HOPS_TARGET_DURATION_NANOS = 10_000_000_000L;

    private static BlockPos hopsTarget;
    private static long hopsTargetExpiresAt;
    private static ResourceKey<Level> hopsTargetDimension;

    public static void showHopsTarget(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        hopsTarget = pos.immutable();
        hopsTargetExpiresAt = System.nanoTime() + HOPS_TARGET_DURATION_NANOS;
        hopsTargetDimension = minecraft.level != null ? minecraft.level.dimension() : null;
    }

    public static void registerRenderPipelines(RegisterRenderPipelinesEvent event) {
        event.registerStaticPipeline(OVERLAY_LINES, RenderPassLayouts.COLOR_DEPTH);
    }

    private static void renderShape(PoseStack poseStack, VertexConsumer builder, VoxelShape shape,
            double x, double y, double z, int color, float width) {
        PoseStack.Pose pose = poseStack.last();
        shape.forAllEdges((x1, y1, z1, x2, y2, z2) -> {
            Vector3f normal = new Vector3f((float) (x2 - x1), (float) (y2 - y1), (float) (z2 - z1)).normalize();
            builder.addVertex(pose, (float) (x1 + x), (float) (y1 + y), (float) (z1 + z)).setColor(color).setNormal(pose, normal).setLineWidth(width);
            builder.addVertex(pose, (float) (x2 + x), (float) (y2 + y), (float) (z2 + z)).setColor(color).setNormal(pose, normal).setLineWidth(width);
        });
    }

    private static RenderType overlayLines() {
        if (overlayLines == null) {
            overlayLines = RenderType.create("wrench_overlay",
                    RenderSetup.builder(stage -> stage == null
                                    ? OVERLAY_LINES
                                    : RenderPipelines.lines(new RenderPipelines.LinesParameters(
                                            LineRenderPipelineVariant.TRANSLUCENT_NO_DEPTH_WRITE, stage)))
                            .createRenderSetup());
        }
        return overlayLines;
    }

    @SubscribeEvent
    public static void onSubmitCustomGeometry(SubmitCustomGeometryEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) return;

        submitHopsTarget(event, minecraft);

        if (!(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;

        boolean holdingWrench = minecraft.player.getMainHandItem().getItem() instanceof WrenchItem
                || minecraft.player.getOffhandItem().getItem() instanceof WrenchItem;
        if (!holdingWrench) return;

        BlockPos pos = hit.getBlockPos();
        BlockState state = minecraft.level.getBlockState(pos);
        if (!(state.getBlock() instanceof CableBlock)) return;
        if (!(minecraft.level.getBlockEntity(pos) instanceof CableBlockEntity be)) return;

        Direction target = CableEventHandler.resolveTargetFace(state, pos, hit);
        Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
        double x = pos.getX() - camera.x;
        double y = pos.getY() - camera.y;
        double z = pos.getZ() - camera.z;

        event.getSubmitNodeCollector().submitCustomGeometry(event.getPoseStack(), overlayLines(), (pose, buffer) -> {
            PoseStack local = new PoseStack();
            local.last().set(pose);
            renderShape(local, buffer, CORE, x, y, z, CORE_COLOR, LINE_WIDTH);
            for (Direction direction : Direction.values()) {
                if (!state.getValue(CableBlock.getProperty(direction))) continue;

                boolean extract = be.getFaceConfig(direction).hasExtract();
                int color = direction == target ? TARGET_COLOR : extract ? EXTRACT_COLOR : INSERT_COLOR;
                renderShape(local, buffer, ARMS.get(direction), x, y, z, color, LINE_WIDTH);
                if (extract) {
                    renderShape(local, buffer, EXTRACT_FLANGES.get(direction),
                            x, y, z, EXTRACT_COLOR, LINE_WIDTH);
                }

                FaceConfig.EntityChannel entity = be.getFaceConfig(direction).entity();
                boolean entityActive = entity.enabled()
                        && (be.getCableType() == CableType.ENTITY || be.getCableType() == CableType.UNIVERSAL);
                BlockPos targetPos = pos.relative(direction);
                if (!entityActive) continue;
                if (entity.mode() == FaceConfig.Mode.INSERT
                        && !CableNetwork.canEntityOccupy(minecraft.level, targetPos)) continue;

                double targetX = targetPos.getX() - camera.x;
                double targetY = targetPos.getY() - camera.y;
                double targetZ = targetPos.getZ() - camera.z;
                int scanColor = entity.mode() == FaceConfig.Mode.EXTRACT ? EXTRACT_COLOR : INSERT_COLOR;
                renderShape(local, buffer, SCAN_AREA, targetX, targetY, targetZ, scanColor, LINE_WIDTH);
            }
        });
    }

    private static void submitHopsTarget(SubmitCustomGeometryEvent event, Minecraft minecraft) {
        if (hopsTarget == null) {
            return;
        }
        if (System.nanoTime() > hopsTargetExpiresAt) {
            hopsTarget = null;
            hopsTargetDimension = null;
            return;
        }
        if (hopsTargetDimension == null || !hopsTargetDimension.equals(minecraft.level.dimension())) {
            return;
        }

        Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
        double x = hopsTarget.getX() - camera.x;
        double y = hopsTarget.getY() - camera.y;
        double z = hopsTarget.getZ() - camera.z;

        event.getSubmitNodeCollector().submitCustomGeometry(event.getPoseStack(), overlayLines(), (pose, buffer) -> {
            PoseStack local = new PoseStack();
            local.last().set(pose);
            renderShape(local, buffer, SCAN_AREA, x, y, z, TARGET_COLOR, LINE_WIDTH);
        });
    }

    @SubscribeEvent(receiveCanceled = true)
    public static void onEntityInteractCopy(PlayerInteractEvent.EntityInteract event) {
        if (!event.getLevel().isClientSide()) return;
        if (!CableEventHandler.isWrenchCopyInteraction(event.getEntity(), event.getHand())) return;
        copyEntityId(event.getEntity(), event.getTarget());
    }

    @SubscribeEvent(receiveCanceled = true)
    public static void onAttackEntityCopy(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide()) return;
        if (!CableEventHandler.isWrenchCopyInteraction(player, InteractionHand.MAIN_HAND)) return;
        copyEntityId(player, event.getTarget());
    }

    private static void copyEntityId(Player player, Entity entity) {
        Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (id == null) return;

        String value = id.toString();
        Minecraft.getInstance().keyboardHandler.setClipboard(value);
        player.sendOverlayMessage(Component.translatable(
                "message.infinity_nexus_cables.entity_id_copied", value));
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().isClientSide()) return;
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (event.getEntity().isShiftKeyDown()) return;
        if (event.getEntity().getMainHandItem().getItem() instanceof FacadeItem) return;

        var pos = event.getPos();
        var state = event.getLevel().getBlockState(pos);
        if (!(state.getBlock() instanceof CableBlock)) return;
        if (!(event.getLevel().getBlockEntity(pos) instanceof CableBlockEntity be)) return;

        Direction face = CableEventHandler.resolveConfigFace(event.getEntity(), state, pos, event.getHitVec());
        if (face == null) {
            Direction hitDir = event.getHitVec().getDirection();
            if (be.getFaceConfig(hitDir).isDisabled()) {
                face = hitDir;
            }
        }
        if (face == null) return;

        boolean disabled = be.getFaceConfig(face).isDisabled();
        if (!state.getValue(CableBlock.getProperty(face)) && !disabled) return;

        BlockPos neighborPos = pos.relative(face);
        BlockState neighborState = event.getLevel().getBlockState(neighborPos);
        if (neighborState.getBlock() instanceof CableBlock && !disabled) return;

        hopsTarget = null;
        hopsTargetDimension = null;
        Minecraft.getInstance().gui.setScreen(new CableConfigScreen(be, face));
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
    }
}