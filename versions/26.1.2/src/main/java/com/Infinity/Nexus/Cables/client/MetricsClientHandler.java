package com.Infinity.Nexus.Cables.client;

import com.Infinity.Nexus.Cables.metrics.MetricsSnapshot;
import com.Infinity.Nexus.Cables.networking.MetricsRequestPacket;
import com.Infinity.Nexus.Cables.networking.MetricsResetPacket;
import com.Infinity.Nexus.Cables.networking.MetricsResponsePacket;

public final class MetricsClientHandler {
    private static final long REFRESH_INTERVAL_MS = 5000L;
    private static final long TIMEOUT_MS = 3000L;

    private static MetricsSnapshot snapshot;
    private static boolean canReset;
    private static boolean canTeleport;
    private static long nextRequestAt;
    private static long awaitingSince = -1L;
    private static long snapshotReceivedAt;

    private MetricsClientHandler() {
    }

    public static void openSession() {
        nextRequestAt = 0L;
        awaitingSince = -1L;
        tick();
    }

    public static void tick() {
        long now = System.currentTimeMillis();
        if (now >= nextRequestAt) {
            request(now);
        }
    }

    public static void requestNow() {
        request(System.currentTimeMillis());
    }

    public static void reset() {
        long now = System.currentTimeMillis();
        MetricsResetPacket.sendToServer();
        awaitingSince = now;
        nextRequestAt = now + REFRESH_INTERVAL_MS;
    }

    public static void handle(MetricsResponsePacket packet) {
        snapshot = packet.snapshot();
        canReset = packet.canReset();
        canTeleport = packet.canTeleport();
        awaitingSince = -1L;
        snapshotReceivedAt = System.currentTimeMillis();
    }

    public static MetricsSnapshot snapshot() {
        return snapshot;
    }

    public static long lastUpdateMillis() {
        return snapshotReceivedAt;
    }

    public static long slowWindowElapsedMillis() {
        if (snapshot == null) {
            return 0L;
        }
        long sinceSnapshot = Math.max(0L, System.currentTimeMillis() - snapshotReceivedAt);
        long elapsed = snapshot.slowWindowElapsedMillis() + sinceSnapshot;
        return Math.max(0L, Math.min(MetricsSnapshot.SLOW_PROCESS_WINDOW_MS, elapsed));
    }

    public static boolean canReset() {
        return canReset;
    }

    public static boolean canTeleport() {
        return canTeleport;
    }

    public static boolean isLoading() {
        return awaitingSince >= 0L;
    }

    public static boolean hasTimedOut() {
        return awaitingSince >= 0L && System.currentTimeMillis() - awaitingSince > TIMEOUT_MS;
    }

    private static void request(long now) {
        MetricsRequestPacket.sendToServer();
        awaitingSince = now;
        nextRequestAt = now + REFRESH_INTERVAL_MS;
    }
}
