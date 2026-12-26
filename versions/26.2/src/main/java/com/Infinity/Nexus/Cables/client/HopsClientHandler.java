package com.Infinity.Nexus.Cables.client;

import com.Infinity.Nexus.Cables.networking.HopsResponsePacket;
import net.minecraft.client.Minecraft;

public final class HopsClientHandler {
    private HopsClientHandler() {}

    public static void handle(HopsResponsePacket packet) {
        var screen = Minecraft.getInstance().gui.screen();
        if (screen instanceof CableConfigScreen cfgScreen
                && cfgScreen.matchesHops(packet.pos(), packet.face(), packet.channel())) {
            cfgScreen.applyHops(packet.currentHops(), packet.maxHops(), packet.destinations());
        }
    }
}