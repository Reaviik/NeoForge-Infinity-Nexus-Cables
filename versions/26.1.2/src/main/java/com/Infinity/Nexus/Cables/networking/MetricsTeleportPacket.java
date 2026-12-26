package com.Infinity.Nexus.Cables.networking;

import com.Infinity.Nexus.Cables.metrics.MetricsData;
import com.Infinity.Nexus.Cables.metrics.MetricsManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.Set;

public record MetricsTeleportPacket(Identifier dimension, BlockPos pos) implements CustomPacketPayload {
    public static final Type<MetricsTeleportPacket> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("infinity_nexus_cables", "metrics_teleport"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MetricsTeleportPacket> STREAM_CODEC =
            StreamCodec.composite(
                    Identifier.STREAM_CODEC, MetricsTeleportPacket::dimension,
                    BlockPos.STREAM_CODEC, MetricsTeleportPacket::pos,
                    MetricsTeleportPacket::new);

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(MetricsTeleportPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!player.permissions().hasPermission(Permissions.COMMANDS_ADMIN)) {
                return;
            }

            ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, packet.dimension);
            MinecraftServer server = player.level().getServer();
            if (server == null) {
                return;
            }
            ServerLevel target = server.getLevel(dimension);
            if (target == null) {
                return;
            }
            if (!MetricsManager.get(player.level()).hasSlowProcessAt(dimension, packet.pos)) {
                return;
            }

            player.teleportTo(
                    target,
                    packet.pos.getX() + 0.5D,
                    safeY(target, packet.pos),
                    packet.pos.getZ() + 0.5D,
                    Set.of(),
                    player.getYRot(),
                    player.getXRot(),
                    true);
        });
    }

    public static void sendToServer(Identifier dimension, BlockPos pos) {
        ClientPacketDistributor.sendToServer(new MetricsTeleportPacket(dimension, pos));
    }

    private static double safeY(ServerLevel level, BlockPos pos) {
        for (int offset = 1; offset <= 3; offset++) {
            BlockPos feet = pos.above(offset);
            BlockPos head = feet.above();
            if (level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                    && level.getFluidState(feet).isEmpty()
                    && level.getBlockState(head).getCollisionShape(level, head).isEmpty()
                    && level.getFluidState(head).isEmpty()) {
                return feet.getY();
            }
        }
        return pos.getY() + 1.0D;
    }
}
