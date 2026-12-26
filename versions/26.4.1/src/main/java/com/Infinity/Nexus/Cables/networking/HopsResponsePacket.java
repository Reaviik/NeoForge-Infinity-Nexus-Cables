package com.Infinity.Nexus.Cables.networking;

import com.Infinity.Nexus.Cables.client.HopsClientHandler;
import com.Infinity.Nexus.Cables.components.CableType;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public record HopsResponsePacket(
        BlockPos pos,
        Direction face,
        CableType channel,
        int currentHops,
        int maxHops,
        List<Destination> destinations) implements CustomPacketPayload {
    public static final Type<HopsResponsePacket> TYPE =
            new Type<>(Identifier.parse("infinity_nexus_cables:hops_response"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HopsResponsePacket> STREAM_CODEC = StreamCodec.of(
            (buf, pkt) -> {
                buf.writeBlockPos(pkt.pos);
                buf.writeEnum(pkt.face);
                buf.writeEnum(pkt.channel);
                buf.writeVarInt(pkt.currentHops);
                buf.writeVarInt(pkt.maxHops);
                buf.writeVarInt(pkt.destinations.size());
                for (Destination destination : pkt.destinations) {
                    buf.writeBlockPos(destination.targetPos());
                    buf.writeVarInt(destination.distance());
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, destination.icon());
                }
            },
            buf -> {
                BlockPos pos = buf.readBlockPos();
                Direction face = buf.readEnum(Direction.class);
                CableType channel = buf.readEnum(CableType.class);
                int currentHops = buf.readVarInt();
                int maxHops = buf.readVarInt();
                int size = buf.readVarInt();
                if (size < 0 || size > 4096) {
                    throw new DecoderException("Invalid hops destination count: " + size);
                }

                List<Destination> destinations = new ArrayList<>(size);
                for (int index = 0; index < size; index++) {
                    destinations.add(new Destination(
                            buf.readBlockPos(),
                            buf.readVarInt(),
                            ItemStack.OPTIONAL_STREAM_CODEC.decode(buf)
                    ));
                }
                return new HopsResponsePacket(pos, face, channel, currentHops, maxHops, List.copyOf(destinations));
            }
    );

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(HopsResponsePacket pkt, IPayloadContext ctx) {
        ctx.enqueueWork(() -> HopsClientHandler.handle(pkt));
    }

    public record Destination(BlockPos targetPos, int distance, ItemStack icon) {}
}
