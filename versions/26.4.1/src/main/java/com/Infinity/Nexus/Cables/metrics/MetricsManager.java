package com.Infinity.Nexus.Cables.metrics;

import net.minecraft.server.level.ServerLevel;

public final class MetricsManager {
    private MetricsManager() {
    }

    public static MetricsData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(MetricsData.TYPE);
    }
}
