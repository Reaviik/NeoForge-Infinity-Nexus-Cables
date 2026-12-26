package com.Infinity.Nexus.Cables.client;

import com.Infinity.Nexus.Cables.networking.HopsResponsePacket;
import net.minecraft.client.Minecraft;

public final class HopsClientHandler {
    private HopsClientHandler() {}

    public static void handle(HopsResponsePacket packet) {
        if (Minecraft.getInstance().screen instanceof CableConfigScreen screen
                && screen.matchesHops(packet.pos(), packet.face(), packet.channel())) {
            screen.applyHops(packet.currentHops(), packet.maxHops(), packet.destinations());
        }
    }
}
