package com.Infinity.Nexus.Cables.client;

import com.Infinity.Nexus.InfinityNexusCables;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

public final class MetricsClientEvents {
    public static final KeyMapping.Category CATEGORY = new KeyMapping.Category(
            Identifier.fromNamespaceAndPath(InfinityNexusCables.MOD_ID, "metrics"));
    public static KeyMapping openMetrics;

    private MetricsClientEvents() {
    }

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(MetricsClientEvents::registerKeys);
    }

    private static void registerKeys(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        openMetrics = new KeyMapping(
                "key.infinity_nexus_cables.metrics",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_K,
                CATEGORY);
        event.register(openMetrics);
    }
}
