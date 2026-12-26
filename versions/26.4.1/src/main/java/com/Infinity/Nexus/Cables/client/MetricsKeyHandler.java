package com.Infinity.Nexus.Cables.client;

import com.Infinity.Nexus.InfinityNexusCables;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = InfinityNexusCables.MOD_ID, value = Dist.CLIENT)
public final class MetricsKeyHandler {
    private MetricsKeyHandler() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (MetricsClientEvents.openMetrics == null) {
            return;
        }
        while (MetricsClientEvents.openMetrics.consumeClick()) {
            if (minecraft.gui.screen() == null) {
                minecraft.gui.setScreen(new MetricsScreen());
                return;
            }
        }
    }
}