package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;

/** Shared water forward input and final horizontal/3D-speed policy. */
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

    /** Clamp the complete velocity vector without changing its direction. */
    static Vec3 limit3D(Vec3 velocity, boolean sprinting, double maxSpeed) {
        if (sprinting) return velocity;
        double speed = velocity.length();
        if (speed <= maxSpeed) return velocity;
        double scale = maxSpeed / speed;
        return new Vec3(velocity.x * scale, velocity.y * scale, velocity.z * scale);
    }

    static double nearUnderwaterSpeed(double targetSpeed) {
        return Math.max(0.05, Math.min(0.09, targetSpeed));
    }

    static boolean shouldCapUnderwater3D(boolean underwater, double distance, double followDistance) {
        return underwater && distance <= followDistance + NEAR_DISTANCE_MARGIN;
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
        CompanionBlackboard board = self.getBlackboard();
        if (board.isKnockbackActive() || self.isSprinting()
                || !isWater(self) && !board.aiShoreExitActive) return;
        if (!board.aiShoreExitActive
                && shouldCapUnderwater3D(self.isUnderWater(), distance, board.followDistance)) {
            ServerPlayer target = board.followTarget;
            double targetSpeed = target == null ? 0.0 : target.getDeltaMovement().length();
            self.setDeltaMovement(limit3D(self.getDeltaMovement(), false, nearUnderwaterSpeed(targetSpeed)));
            return;
        }
        double maxSpeed = horizontalSpeedLimit(distance, board.followDistance);
        Vec3 velocity = limitHorizontal(self.getDeltaMovement(), false, maxSpeed);
        self.setDeltaMovement(capUnderwaterVertical(velocity, self.isUnderWater(), board.aiShoreExitActive));
    }
}
