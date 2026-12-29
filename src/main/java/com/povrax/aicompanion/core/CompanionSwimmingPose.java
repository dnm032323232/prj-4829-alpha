package com.povrax.aicompanion.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Pose;

/** Keeps a swimming hitbox while a one-block-high tunnel still blocks the head. */
public final class CompanionSwimmingPose {
    private CompanionSwimmingPose() {
    }

    /** Returns true when vanilla swimming update must not replace the requested pose. */
    public static boolean updateSwimming(CompanionPlayer self, boolean aiSwimming) {
        if (self.onClimbable()) {
            standOnClimbable(self);
            return true;
        }
        if (self.isPassenger() || self.getAbilities().flying) return false;
        if (self.getBlackboard().aiTunnelSwimming) {
            self.setSwimming(true);
            self.setPose(Pose.SWIMMING);
            return true;
        }
        if (shouldRetainSwimming(self)) {
            self.setSwimming(true);
            self.setPose(Pose.SWIMMING);
            return true;
        }
        if (shouldStandUnderwater(self.getBlackboard().aiStandingUnderwater, self.isInWater())) {
            self.setSwimming(false);
            self.setPose(Pose.STANDING);
            return true;
        }
        if (aiSwimming && self.isInWater()) {
            self.setSwimming(true);
            return true;
        }
        if (self.hasPose(Pose.SWIMMING) && !self.isInWater()) {
            self.setSwimming(false);
            self.setPose(Pose.STANDING);
            return true;
        }
        return false;
    }

    public static void standOnClimbable(CompanionPlayer self) {
        CompanionBlackboard board = self.getBlackboard();
        board.aiTunnelSwimming = false;
        board.aiSwimming = false;
        self.setSwimming(false);
        self.setPose(Pose.STANDING);
    }

    static boolean shouldStandUnderwater(boolean standingUnderwater, boolean inWater) {
        return standingUnderwater && inWater;
    }

    public static boolean shouldRetainSwimming(CompanionPlayer self) {
        return !self.isPassenger() && !self.getAbilities().flying
                && shouldRetainSwimming(self.hasPose(Pose.SWIMMING), clearAbove(self), self.onClimbable());
    }

    public static boolean shouldRetainSwimming(boolean swimming, boolean clearAbove) {
        return swimming && !clearAbove;
    }

    public static boolean shouldRetainSwimming(boolean swimming, boolean clearAbove, boolean onClimbable) {
        return !onClimbable && shouldRetainSwimming(swimming, clearAbove);
    }

    public static Pose poseAfterWaterEnds(boolean retainSwimming) {
        return retainSwimming ? Pose.SWIMMING : Pose.STANDING;
    }

    private static boolean clearAbove(CompanionPlayer self) {
        BlockPos above = self.blockPosition().above();
        return self.serverLevel().getBlockState(above)
                .getCollisionShape(self.serverLevel(), above).isEmpty();
    }
}
