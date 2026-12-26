package com.Infinity.Nexus.Cables.networking;

import com.Infinity.Nexus.Cables.client.MetricsClientHandler;
import com.Infinity.Nexus.Cables.components.CableType;
import com.Infinity.Nexus.Cables.metrics.MetricsSnapshot;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public record MetricsResponsePacket(
        MetricsSnapshot snapshot,
        boolean canReset,
        boolean canTeleport) implements CustomPacketPayload {
    public static final Type<MetricsResponsePacket> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("infinity_nexus_cables", "metrics_response"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MetricsResponsePacket> STREAM_CODEC = StreamCodec.of(
            (buf, packet) -> {
                writeStats(buf, packet.snapshot.total());
                buf.writeVarInt(packet.snapshot.channels().size());
                for (MetricsSnapshot.ChannelStats channel : packet.snapshot.channels()) {
                    buf.writeEnum(channel.channel());
                    writeStats(buf, channel.stats());
                    buf.writeVarInt(channel.hops().size());
                    for (MetricsSnapshot.HopStats hop : channel.hops()) {
                        buf.writeVarInt(hop.bucket());
                        writeStats(buf, hop.stats());
                    }
                }
                buf.writeVarInt(packet.snapshot.hops().size());
                for (MetricsSnapshot.HopStats hop : packet.snapshot.hops()) {
                    buf.writeVarInt(hop.bucket());
                    writeStats(buf, hop.stats());
                }
                buf.writeVarInt(packet.snapshot.slowProcesses().size());
                for (MetricsSnapshot.SlowProcess process : packet.snapshot.slowProcesses()) {
                    buf.writeEnum(process.channel());
                    buf.writeLong(process.nanos());
                    buf.writeVarInt(process.moved());
                    buf.writeVarInt(process.distance());
                    buf.writeIdentifier(process.dimension());
                    buf.writeBlockPos(process.pos());
                    buf.writeEnum(process.face());
                }
                buf.writeLong(packet.snapshot.slowWindowElapsedMillis());
                buf.writeLong(packet.snapshot.lastActivityEpochMillis());
                buf.writeBoolean(packet.canReset());
                buf.writeBoolean(packet.canTeleport());
            },
            buf -> {
                MetricsSnapshot.Stats total = readStats(buf);
                int channelCount = buf.readVarInt();
                if (channelCount < 0 || channelCount > CableType.values().length) {
                    throw new DecoderException("Invalid metrics channel count: " + channelCount);
                }
                List<MetricsSnapshot.ChannelStats> channels = new ArrayList<>(channelCount);
                for (int index = 0; index < channelCount; index++) {
                    CableType channel = buf.readEnum(CableType.class);
                    MetricsSnapshot.Stats stats = readStats(buf);
                    int channelHopCount = buf.readVarInt();
                    if (channelHopCount < 0 || channelHopCount > MetricsSnapshot.HOP_BUCKETS) {
                        throw new DecoderException("Invalid channel hop count: " + channelHopCount);
                    }
                    List<MetricsSnapshot.HopStats> channelHops = new ArrayList<>(channelHopCount);
                    for (int hopIndex = 0; hopIndex < channelHopCount; hopIndex++) {
                        channelHops.add(new MetricsSnapshot.HopStats(buf.readVarInt(), readStats(buf)));
                    }
                    channels.add(new MetricsSnapshot.ChannelStats(channel, stats, channelHops));
                }

                int hopCount = buf.readVarInt();
                if (hopCount < 0 || hopCount > MetricsSnapshot.HOP_BUCKETS) {
                    throw new DecoderException("Invalid metrics hop bucket count: " + hopCount);
                }
                List<MetricsSnapshot.HopStats> hops = new ArrayList<>(hopCount);
                for (int index = 0; index < hopCount; index++) {
                    hops.add(new MetricsSnapshot.HopStats(buf.readVarInt(), readStats(buf)));
                }

                int processCount = buf.readVarInt();
                if (processCount < 0 || processCount > MetricsSnapshot.MAX_SLOW_PROCESSES) {
                    throw new DecoderException("Invalid metrics process count: " + processCount);
                }
                List<MetricsSnapshot.SlowProcess> processes = new ArrayList<>(processCount);
                for (int index = 0; index < processCount; index++) {
                    processes.add(new MetricsSnapshot.SlowProcess(
                            buf.readEnum(CableType.class),
                            buf.readLong(),
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readIdentifier(),
                            buf.readBlockPos(),
                            buf.readEnum(Direction.class)));
                }

                long slowWindowElapsed = buf.readLong();
                long lastActivity = buf.readLong();
                boolean canReset = buf.readBoolean();
                boolean canTeleport = buf.readBoolean();
                return new MetricsResponsePacket(
                        new MetricsSnapshot(total, channels, hops, processes, slowWindowElapsed, lastActivity),
                        canReset,
                        canTeleport);
            }
    );

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(MetricsResponsePacket packet, IPayloadContext context) {
        context.enqueueWork(() -> MetricsClientHandler.handle(packet));
    }

    private static void writeStats(RegistryFriendlyByteBuf buf, MetricsSnapshot.Stats stats) {
        buf.writeLong(stats.attempts());
        buf.writeLong(stats.operations());
        buf.writeLong(stats.amount());
        buf.writeLong(stats.nanos());
    }

    private static MetricsSnapshot.Stats readStats(RegistryFriendlyByteBuf buf) {
        return new MetricsSnapshot.Stats(
                buf.readLong(),
                buf.readLong(),
                buf.readLong(),
                buf.readLong());
    }
}
