package com.povrax.aicompanion.navigation;

import net.minecraft.world.phys.Vec3;

/** Controls horizontal centering and downward speed for route-owned ladder descent. */
final class FollowLadderDescent {
    static final double DESCENT_SPEED = -0.15;

    private FollowLadderDescent() {
    }

    static Vec3 controlledVelocity(Vec3 centerDelta) {
        return new Vec3(centerDelta.x * 0.2, DESCENT_SPEED, centerDelta.z * 0.2);
    }
}
