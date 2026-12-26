package com.Infinity.Nexus.Cables.networking;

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

public record MetricsResetPacket() implements CustomPacketPayload {
    public static final Type<MetricsResetPacket> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("infinity_nexus_cables", "metrics_reset"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MetricsResetPacket> STREAM_CODEC =
            StreamCodec.unit(new MetricsResetPacket());

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(MetricsResetPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
                MetricsManager.get(player.level()).reset();
            }
            MetricsRequestPacket.reply(context, player);
        });
    }

    public static void sendToServer() {
        ClientPacketDistributor.sendToServer(new MetricsResetPacket());
    }
}
