package com.Infinity.Nexus.Cables.networking;

import com.Infinity.Nexus.Cables.blocks.CableBlock;
import com.Infinity.Nexus.Cables.blocks.CableBlockEntity;
import com.Infinity.Nexus.Cables.components.CableType;
import com.Infinity.Nexus.Cables.components.FaceConfig;
import com.Infinity.Nexus.Cables.config.CableConfig;
import com.Infinity.Nexus.Cables.network.CableNetwork;
import com.Infinity.Nexus.Cables.network.RedstoneNetworkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record HopsRequestPacket(BlockPos pos, Direction face, CableType channel) implements CustomPacketPayload {
    public static final Type<HopsRequestPacket> TYPE =
            new Type<>(Identifier.parse("infinity_nexus_cables:hops_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HopsRequestPacket> STREAM_CODEC = StreamCodec.of(
            (buf, pkt) -> {
                buf.writeBlockPos(pkt.pos);
                buf.writeEnum(pkt.face);
                buf.writeEnum(pkt.channel);
            },
            buf -> new HopsRequestPacket(
                    buf.readBlockPos(),
                    buf.readEnum(Direction.class),
                    buf.readEnum(CableType.class)
            )
    );

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(HopsRequestPacket pkt, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            if (player.isSpectator()) return;

            ServerLevel level = player.level();
            if (!level.isLoaded(pkt.pos)) return;

            double reach = player.blockInteractionRange() + 1.0;
            if (player.distanceToSqr(pkt.pos.getX() + 0.5, pkt.pos.getY() + 0.5, pkt.pos.getZ() + 0.5) > reach * reach) {
                return;
            }
            if (!level.mayInteract(player, pkt.pos)) return;
            if (!(level.getBlockEntity(pkt.pos) instanceof CableBlockEntity be)) return;
            if (!be.getBlockState().getValue(CableBlock.getProperty(pkt.face))) return;
            if (level.getBlockState(pkt.pos.relative(pkt.face)).getBlock() instanceof CableBlock) return;

            ctx.reply(build(level, be, pkt.pos, pkt.face, pkt.channel));
        });
    }

    private static HopsResponsePacket build(ServerLevel level, CableBlockEntity be, BlockPos pos, Direction face,
                                            CableType channel) {
        FaceConfig config = be.getFaceConfig(face);
        if (!channelAllowed(be.getCableType(), channel, config) || !isExtract(config, channel)) {
            return new HopsResponsePacket(pos, face, channel, 0, 0, List.of());
        }

        int maxHops = CableConfig.hops(be.getCableType(), channel, be.getCableTier());
        List<HopsResponsePacket.Destination> destinations = new ArrayList<>();
        if (channel == CableType.REDSTONE) {
            collectRedstone(level, pos, destinations);
        } else {
            CableNetwork network = be.getNetwork(level);
            switch (channel) {
                case ITEM -> collect(network.itemInserts(), level, destinations);
                case FLUID -> collect(network.fluidInserts(), level, destinations);
                case ENERGY -> collect(network.energyInserts(), level, destinations);
                case GAS -> collect(network.gasInserts(), level, destinations);
                case ENTITY -> collectEntities(network.entityInserts(), level, destinations);
                default -> {
                }
            }
        }

        Map<BlockPos, HopsResponsePacket.Destination> unique = new LinkedHashMap<>();
        for (HopsResponsePacket.Destination destination : destinations) {
            unique.merge(destination.targetPos(), destination,
                    (first, second) -> first.distance() <= second.distance() ? first : second);
        }

        List<HopsResponsePacket.Destination> result = new ArrayList<>(unique.values());
        result.sort(Comparator.comparingInt(HopsResponsePacket.Destination::distance)
                .thenComparing(HopsResponsePacket.Destination::targetPos));
        int current = result.stream().mapToInt(HopsResponsePacket.Destination::distance).max().orElse(0);
        return new HopsResponsePacket(pos, face, channel, current, maxHops, List.copyOf(result));
    }

    private static boolean channelAllowed(CableType cableType, CableType channel, FaceConfig config) {
        if (channel == CableType.UNIVERSAL) return false;
        if (cableType != CableType.UNIVERSAL && cableType != channel) return false;

        return switch (channel) {
            case ITEM -> config.item().enabled();
            case FLUID -> config.fluid().enabled();
            case ENERGY -> config.energy().enabled();
            case REDSTONE -> config.redstone().enabled();
            case GAS -> config.gas().enabled();
            case ENTITY -> config.entity().enabled();
            default -> false;
        };
    }

    private static boolean isExtract(FaceConfig config, CableType channel) {
        return switch (channel) {
            case ITEM -> config.item().mode() == FaceConfig.Mode.EXTRACT;
            case FLUID -> config.fluid().mode() == FaceConfig.Mode.EXTRACT;
            case ENERGY -> config.energy().mode() == FaceConfig.Mode.EXTRACT;
            case REDSTONE -> config.redstone().mode() == FaceConfig.Mode.EXTRACT;
            case GAS -> config.gas().mode() == FaceConfig.Mode.EXTRACT;
            case ENTITY -> config.entity().mode() == FaceConfig.Mode.EXTRACT;
            default -> false;
        };
    }

    private static void collect(List<? extends CableNetwork.Endpoint<?>> inserts, ServerLevel level,
                                List<HopsResponsePacket.Destination> destinations) {
        for (CableNetwork.Endpoint<?> insert : inserts) {
            destinations.add(destination(level, insert.targetPos(), insert.distance()));
        }
    }

    private static void collectEntities(List<CableNetwork.EntityEndpoint> inserts, ServerLevel level,
                                        List<HopsResponsePacket.Destination> destinations) {
        for (CableNetwork.EntityEndpoint insert : inserts) {
            destinations.add(destination(level, insert.targetPos(), insert.distance()));
        }
    }

    private static void collectRedstone(ServerLevel level, BlockPos pos,
                                        List<HopsResponsePacket.Destination> destinations) {
        for (RedstoneNetworkManager.Connection connection : RedstoneNetworkManager.collectOutputs(level, pos)) {
            destinations.add(destination(level, connection.targetPos(), connection.distance()));
        }
    }

    private static HopsResponsePacket.Destination destination(ServerLevel level, BlockPos targetPos, int distance) {
        BlockState state = level.getBlockState(targetPos);
        ItemStack icon = state.isAir() ? ItemStack.EMPTY : new ItemStack(state.getBlock().asItem());
        return new HopsResponsePacket.Destination(targetPos, distance, icon);
    }

    public static void sendToServer(BlockPos pos, Direction face, CableType channel) {
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(
                new HopsRequestPacket(pos, face, channel));
    }
}
