package com.Infinity.Nexus;

import com.Infinity.Nexus.Cables.blocks.CableBlock;
import com.Infinity.Nexus.Cables.blocks.ModBlocks;
import com.Infinity.Nexus.Cables.client.CableEventHandlerClient;
import com.Infinity.Nexus.Cables.client.CableFacadeModelHandler;
import com.Infinity.Nexus.Cables.components.CableColors;
import com.Infinity.Nexus.Cables.config.CableClientConfig;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

import java.util.List;

@Mod(value = InfinityNexusCables.MOD_ID, dist = Dist.CLIENT)
@EventBusSubscriber(modid = InfinityNexusCables.MOD_ID, value = Dist.CLIENT)
public class InfinityNexusCablesClient {
    public InfinityNexusCablesClient(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.CLIENT, CableClientConfig.SPEC);
        modEventBus.addListener(CableFacadeModelHandler::onModifyBakingResult);
        modEventBus.addListener(CableEventHandlerClient::registerRenderPipelines);
    }

    @SubscribeEvent
    public static void registerBlockTintSources(RegisterColorHandlersEvent.BlockTintSources event) {
        Block[] blocks = ModBlocks.ALL_CABLES.stream().map(block -> (Block) block.get()).toArray(Block[]::new);
        event.register(List.of(
                state -> tint(state, false),
                state -> tint(state, true)), blocks);
    }

    private static int tint(BlockState state, boolean accent) {
        if (!(state.getBlock() instanceof CableBlock cable)) return 0xFFFFFFFF;
        return accent ? CableColors.accent(cable.getCableType()) : CableColors.base(cable.getCableType());
    }
}
