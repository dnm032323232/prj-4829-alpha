package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

/** Controls upward swimming without vanilla's jump and look-angle impulse pair. */
public final class FollowAscentPolicy {
    public static final double NATURAL_SWIM_SPEED = 0.16;
    private boolean controlled;
    private float nodePitch;

    static boolean shouldApplyCeilingAscent(double distance, double followDistance) {
        return !Double.isFinite(followDistance) || distance > followDistance + 2.5;
    }

    static boolean shouldApplyCeilingAscent(CompanionPlayer self) {
        CompanionBlackboard board = self.getBlackboard();
        return board.followTarget == null || shouldApplyCeilingAscent(
                self.position().distanceTo(board.followTarget.position()), board.followDistance);
    }

    /** Level look only for vanilla physics; the node pitch is restored after travel. */
    public void beforeTravel(CompanionPlayer self) {
        try {
            beforeTravelInternal(self);
        } finally {
            FollowWaterMotion.capIfNotSprinting(self);
        }
    }

    private void beforeTravelInternal(CompanionPlayer self) {
        CompanionBlackboard board = self.getBlackboard();
        if (board.aiShoreExitActive) return;
        Vec3 velocity = self.getDeltaMovement();
        Vec3 direction = board.aiAscentDirection;
        controlled = board.aiControlledAscent && self.isInWater() && !board.isKnockbackActive();
        if (self.isInWater() && !board.isKnockbackActive()) {
            Vec3 centered = FollowWaterCentering.ascentCenterVelocity(
                    velocity, self.position(), self.blockPosition(), direction);
            Vec3 ceiling = FollowWaterCentering.ascentCeilingVelocity(self, board.aiAscentTarget, centered, direction);
            self.setDeltaMovement(FollowWaterCentering.ascentCorridorVelocity(self, board.aiAscentTarget, ceiling));
        }
        if (!controlled) {
            if (!self.isInWater() || board.isKnockbackActive()
                    || !shouldRetainAscentTarget(board, velocity, direction, self.blockPosition())) board.aiAscentTarget = null;
            return;
        }
        nodePitch = self.getXRot();
        self.setXRot(0.0F);
        limitRisingVelocity(self);
    }

    public void afterTravel(CompanionPlayer self) {
        try {
            afterTravelInternal(self);
        } finally {
            FollowWaterMotion.capIfNotSprinting(self);
        }
    }

    private void afterTravelInternal(CompanionPlayer self) {
        if (self.getBlackboard().aiShoreExitActive) {
            controlled = false;
            return;
        }
        if (!controlled) return;
        self.setXRot(nodePitch);
        limitRisingVelocity(self);
        controlled = false;
    }

    private static void limitRisingVelocity(CompanionPlayer self) {
        Vec3 velocity = self.getDeltaMovement();
        self.setDeltaMovement(new Vec3(velocity.x, limitRising(velocity.y), velocity.z));
    }

    static boolean shouldRetainAscentTarget(CompanionBlackboard board, Vec3 velocity, Vec3 direction) {
        return shouldRetainAscentTarget(board, velocity, direction, null);
    }
    static boolean shouldRetainAscentTarget(CompanionBlackboard board, Vec3 velocity, Vec3 direction, BlockPos current) {
        return FollowWaterCentering.hasRootAscentIntent(velocity, direction, current, board.aiAscentTarget,
                false, board.airSurfacing);
    }

    static boolean isUpward(Vec3 direction) {
        return direction != null && direction.y > 0.0;
    }

    static double verticalSpeed(Vec3 direction, double fallback) {
        return isUpward(direction) ? NATURAL_SWIM_SPEED : fallback;
    }

    static boolean sprinting(Vec3 direction, boolean fallback) {
        return isUpward(direction) ? false : fallback;
    }

    static float forward(Vec3 direction, float fallback) {
        return isUpward(direction) && direction.horizontalDistanceSqr() <= 1.0E-6 ? 0.0F : fallback;
    }

    static void writeVertical(CompanionPlayer self, Vec3 direction, float forwardInput, boolean sprintInput,
                              boolean jumpInput, boolean shift, double fallbackVerticalSpeed) {
        boolean ascending = isUpward(direction);
        self.setSprinting(sprinting(direction, sprintInput));
        float requested = forward(direction, forwardInput);
        self.zza = requested == 0.0F ? 0.0F : FollowWaterMotion.forwardThrottle(self.isSprinting());
        self.setJumping(!ascending && jumpInput && !self.hasPose(Pose.SWIMMING));
        self.setShiftKeyDown(shift);
        mark(self, direction);
        Vec3 velocity = self.getDeltaMovement();
        self.setDeltaMovement(new Vec3(velocity.x,
                ascending ? NATURAL_SWIM_SPEED : fallbackVerticalSpeed, velocity.z));
    }

    static void mark(CompanionPlayer self, boolean ascending) {
        mark(self, new Vec3(0.0, ascending ? 1.0 : 0.0, 0.0));
    }

    static void mark(CompanionPlayer self, Vec3 direction) {
        self.getBlackboard().aiControlledAscent = isUpward(direction);
        self.getBlackboard().aiAscentDirection = direction == null ? Vec3.ZERO : direction;
    }

    static double limitRising(double velocity) {
        return Math.min(velocity, NATURAL_SWIM_SPEED);
    }
}
