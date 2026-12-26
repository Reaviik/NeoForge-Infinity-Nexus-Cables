package com.Infinity.Nexus;

import com.Infinity.Nexus.Cables.blocks.ModBlocks;
import com.Infinity.Nexus.Cables.blocks.ModBlockEntities;
import com.Infinity.Nexus.Cables.client.MetricsClientEvents;
import com.Infinity.Nexus.Cables.commands.StressCommand;
import com.Infinity.Nexus.Cables.compat.BeehiveHoneyHandler;
import com.Infinity.Nexus.Cables.components.ModDataComponents;
import com.Infinity.Nexus.Cables.config.CableConfig;
import com.Infinity.Nexus.Cables.gametest.CableGameTests;
import com.Infinity.Nexus.Cables.gametest.EntityGameTests;
import com.Infinity.Nexus.Cables.gametest.FacadeGameTests;
import com.Infinity.Nexus.Cables.gametest.MetricsGameTests;
import com.Infinity.Nexus.Cables.gametest.RedstoneGameTests;
import com.Infinity.Nexus.Cables.tab.ModCreativeTabs;
import com.Infinity.Nexus.Cables.items.ModItems;
import com.Infinity.Nexus.Cables.network.GasSupport;
import com.Infinity.Nexus.Cables.networking.HopsRequestPacket;
import com.Infinity.Nexus.Cables.networking.HopsResponsePacket;
import com.Infinity.Nexus.Cables.networking.MetricsRequestPacket;
import com.Infinity.Nexus.Cables.networking.MetricsResetPacket;
import com.Infinity.Nexus.Cables.networking.MetricsResponsePacket;
import com.Infinity.Nexus.Cables.networking.MetricsTeleportPacket;
import com.Infinity.Nexus.Cables.networking.SetFaceConfigPacket;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@Mod(InfinityNexusCables.MOD_ID)
public class InfinityNexusCables {
    public static final String MOD_ID = "infinity_nexus_cables";

    public InfinityNexusCables(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.COMMON, CableConfig.SPEC);
        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModDataComponents.DATA_COMPONENTS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        ModCreativeTabs.CREATIVE_TABS.register(modEventBus);
        GasSupport.load();
        StressCommand.init();
        modEventBus.addListener(this::registerPackets);
        modEventBus.addListener(this::registerCapabilities);
        modEventBus.addListener(FacadeGameTests::register);
        modEventBus.addListener(CableGameTests::register);
        modEventBus.addListener(EntityGameTests::register);
        modEventBus.addListener(RedstoneGameTests::register);
        modEventBus.addListener(MetricsGameTests::register);
        if (FMLEnvironment.getDist() == Dist.CLIENT) {
            MetricsClientEvents.register(modEventBus);
        }
    }

    private void registerPackets(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("7");
        registrar.playToServer(SetFaceConfigPacket.TYPE, SetFaceConfigPacket.STREAM_CODEC, SetFaceConfigPacket::handle);
        registrar.playToServer(HopsRequestPacket.TYPE, HopsRequestPacket.STREAM_CODEC, HopsRequestPacket::handle);
        registrar.playToClient(HopsResponsePacket.TYPE, HopsResponsePacket.STREAM_CODEC, HopsResponsePacket::handle);
        registrar.playToServer(MetricsRequestPacket.TYPE, MetricsRequestPacket.STREAM_CODEC, MetricsRequestPacket::handle);
        registrar.playToClient(MetricsResponsePacket.TYPE, MetricsResponsePacket.STREAM_CODEC, MetricsResponsePacket::handle);
        registrar.playToServer(MetricsResetPacket.TYPE, MetricsResetPacket.STREAM_CODEC, MetricsResetPacket::handle);
        registrar.playToServer(
                MetricsTeleportPacket.TYPE, MetricsTeleportPacket.STREAM_CODEC, MetricsTeleportPacket::handle);
    }

    private void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlock(Capabilities.Item.BLOCK,
                (level, pos, state, blockEntity, side) -> CableConfig.beehiveHoneyInteraction()
                        && state.getBlock() instanceof BeehiveBlock
                        ? new BeehiveHoneyHandler(level, pos)
                        : null,
                Blocks.BEEHIVE, Blocks.BEE_NEST);
    }
}
