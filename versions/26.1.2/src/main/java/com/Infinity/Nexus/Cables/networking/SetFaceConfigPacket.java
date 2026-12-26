package com.Infinity.Nexus.Cables.networking;

import com.Infinity.Nexus.Cables.blocks.CableBlockEntity;
import com.Infinity.Nexus.Cables.components.FaceConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

public record SetFaceConfigPacket(BlockPos pos, Direction face, FaceConfig config) implements CustomPacketPayload {
    public static final Type<SetFaceConfigPacket> TYPE = new Type<>(Identifier.parse("infinity_nexus_cables:set_face_config"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SetFaceConfigPacket> STREAM_CODEC = StreamCodec.of(
        (buf, pkt) -> {
            buf.writeBlockPos(pkt.pos);
            buf.writeEnum(pkt.face);
            FaceConfig.STREAM_CODEC.encode(buf, pkt.config);
        },
        buf -> new SetFaceConfigPacket(
            buf.readBlockPos(),
            buf.readEnum(Direction.class),
            FaceConfig.STREAM_CODEC.decode(buf)
        )
    );

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SetFaceConfigPacket pkt, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) {
                if (pkt.config == null || pkt.face != pkt.config.face()) return;
                if (player.isSpectator()) return;

                ServerLevel level = player.level();
                if (!level.isLoaded(pkt.pos)) return;

                double reach = player.blockInteractionRange() + 1.0;
                if (player.distanceToSqr(pkt.pos.getX() + 0.5, pkt.pos.getY() + 0.5, pkt.pos.getZ() + 0.5) > reach * reach) return;
                if (!level.mayInteract(player, pkt.pos)) return;

                if (level.getBlockEntity(pkt.pos) instanceof CableBlockEntity be) {
                    be.setFaceConfig(pkt.face, pkt.config);
                }
            }
        });
    }

    public static void sendToServer(BlockPos pos, Direction face, FaceConfig config) {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player != null) {
            player.connection.send(new SetFaceConfigPacket(pos, face, config));
        }
    }
}