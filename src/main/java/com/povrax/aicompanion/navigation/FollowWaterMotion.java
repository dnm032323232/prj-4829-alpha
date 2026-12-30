package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;

/** Shared water forward input and final horizontal-speed policy. */
final class FollowWaterMotion {
    static final float FORWARD_WALK = 0.55F;
    static final float FORWARD_SPRINT = 1.0F;
    static final double MAX_HORIZONTAL_SPEED = 0.15;

    private FollowWaterMotion() {
    }

    static float forwardThrottle(boolean sprinting) {
        return sprinting ? FORWARD_SPRINT : FORWARD_WALK;
    }

    static Vec3 limitHorizontal(Vec3 velocity, boolean sprinting) {
        if (sprinting) return velocity;
        double horizontal = Math.sqrt(velocity.horizontalDistanceSqr());
        if (horizontal <= MAX_HORIZONTAL_SPEED) return velocity;
        double scale = MAX_HORIZONTAL_SPEED / horizontal;
        return new Vec3(velocity.x * scale, velocity.y, velocity.z * scale);
    }

    static boolean isWater(CompanionPlayer self) {
        return self.isInWater() || self.isEyeInFluid(FluidTags.WATER);
    }

    static void capIfNotSprinting(CompanionPlayer self) {
        if (self.getBlackboard().isKnockbackActive() || self.isSprinting()
                || !isWater(self) && !self.getBlackboard().aiShoreExitActive) return;
        self.setDeltaMovement(limitHorizontal(self.getDeltaMovement(), false));
    }
}
