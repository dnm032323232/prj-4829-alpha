package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;

/** Shared water forward input and final horizontal-speed policy. */
final class FollowWaterMotion {
    static final float FORWARD_WALK = 0.55F;
    static final float FORWARD_SPRINT = 1.0F;
    static final double MAX_HORIZONTAL_SPEED = 0.09;
    static final double NEAR_HORIZONTAL_SPEED = 0.06;
    static final double NEAR_DISTANCE_MARGIN = 1.5;
    static final double MAX_UNDERWATER_UPWARD_SPEED = 0.10;

    private FollowWaterMotion() {
    }

    static float forwardThrottle(boolean sprinting) {
        return sprinting ? FORWARD_SPRINT : FORWARD_WALK;
    }

    static Vec3 limitHorizontal(Vec3 velocity, boolean sprinting) {
        return limitHorizontal(velocity, sprinting, MAX_HORIZONTAL_SPEED);
    }

    static Vec3 limitHorizontal(Vec3 velocity, boolean sprinting, double maxSpeed) {
        if (sprinting) return velocity;
        double horizontal = Math.sqrt(velocity.horizontalDistanceSqr());
        if (horizontal <= maxSpeed) return velocity;
        double scale = maxSpeed / horizontal;
        return new Vec3(velocity.x * scale, velocity.y, velocity.z * scale);
    }

    static double horizontalSpeedLimit(double distance, double followDistance) {
        return distance <= followDistance + NEAR_DISTANCE_MARGIN
                ? NEAR_HORIZONTAL_SPEED : MAX_HORIZONTAL_SPEED;
    }

    static Vec3 capUnderwaterVertical(Vec3 velocity, boolean underwater, boolean shoreExitActive) {
        if (!underwater || shoreExitActive) return velocity;
        return new Vec3(velocity.x, Math.min(velocity.y, MAX_UNDERWATER_UPWARD_SPEED), velocity.z);
    }

    static boolean isWater(CompanionPlayer self) {
        return self.isInWater() || self.isEyeInFluid(FluidTags.WATER);
    }

    static void capIfNotSprinting(CompanionPlayer self) {
        capIfNotSprinting(self, self.getBlackboard().followTarget == null
                ? Double.POSITIVE_INFINITY : self.distanceTo(self.getBlackboard().followTarget));
    }

    static void capIfNotSprinting(CompanionPlayer self, double distance) {
        if (self.getBlackboard().isKnockbackActive() || self.isSprinting()
                || !isWater(self) && !self.getBlackboard().aiShoreExitActive) return;
        double maxSpeed = horizontalSpeedLimit(distance, self.getBlackboard().followDistance);
        Vec3 velocity = limitHorizontal(self.getDeltaMovement(), false, maxSpeed);
        self.setDeltaMovement(capUnderwaterVertical(velocity, self.isUnderWater(),
                self.getBlackboard().aiShoreExitActive));
    }
}
