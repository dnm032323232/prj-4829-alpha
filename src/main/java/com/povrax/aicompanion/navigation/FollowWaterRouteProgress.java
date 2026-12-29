package com.povrax.aicompanion.navigation;

import net.minecraft.world.phys.Vec3;

/** Detects a land-target water route that has made less than 0.2 blocks of progress. */
final class FollowWaterRouteProgress {
    static final int REFRESH_TICKS = 15;
    private static final double PROGRESS_DISTANCE_SQR = 0.04;
    private Vec3 anchor;
    private long lastProgressTick = Long.MIN_VALUE;

    boolean shouldRefresh(Vec3 position, boolean targetOnLand, long tick) {
        if (!targetOnLand) {
            reset();
            return false;
        }
        if (anchor == null || position.distanceToSqr(anchor) >= PROGRESS_DISTANCE_SQR) {
            anchor = position;
            lastProgressTick = tick;
            return false;
        }
        if (!shouldRefresh(tick - lastProgressTick)) return false;
        reset();
        return true;
    }

    static boolean shouldRefresh(long elapsedTicks) {
        return elapsedTicks >= REFRESH_TICKS;
    }

    void reset() {
        anchor = null;
        lastProgressTick = Long.MIN_VALUE;
    }
}
