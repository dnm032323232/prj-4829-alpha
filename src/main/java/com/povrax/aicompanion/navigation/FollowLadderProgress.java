package com.povrax.aicompanion.navigation;

import net.minecraft.world.phys.Vec3;

/** Tracks movement progress independently for each ladder approach, climb, and exit phase. */
final class FollowLadderProgress {
    static final int TIMEOUT_TICKS = 30;
    private static final double PROGRESS_DISTANCE_SQR = 0.04;
    private Vec3 anchor;
    private long lastProgressTick = Long.MIN_VALUE;

    boolean timedOut(Vec3 position, long tick) {
        if (anchor == null || position.distanceToSqr(anchor) >= PROGRESS_DISTANCE_SQR) {
            anchor = position;
            lastProgressTick = tick;
            return false;
        }
        return shouldTimeout(tick - lastProgressTick);
    }

    void reset() {
        anchor = null;
        lastProgressTick = Long.MIN_VALUE;
    }

    static boolean shouldTimeout(long elapsedTicks) {
        return elapsedTicks >= TIMEOUT_TICKS;
    }
}
