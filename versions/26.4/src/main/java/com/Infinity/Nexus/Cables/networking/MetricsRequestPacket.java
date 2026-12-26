package com.Infinity.Nexus.Cables.networking;

import com.Infinity.Nexus.Cables.metrics.MetricsData;
import com.Infinity.Nexus.Cables.metrics.MetricsManager;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

public record MetricsRequestPacket() implements CustomPacketPayload {
    public static final Type<MetricsRequestPacket> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("infinity_nexus_cables", "metrics_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MetricsRequestPacket> STREAM_CODEC =
            StreamCodec.unit(new MetricsRequestPacket());

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(MetricsRequestPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            reply(context, player);
        });
    }

    public static void reply(IPayloadContext context, ServerPlayer player) {
        MetricsData data = MetricsManager.get(player.level());
        context.reply(new MetricsResponsePacket(
                data.snapshot(),
                player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER),
                player.permissions().hasPermission(Permissions.COMMANDS_ADMIN)));
    }

    public static void sendToServer() {
        ClientPacketDistributor.sendToServer(new MetricsRequestPacket());
    }
}
