package com.povrax.aicompanion.core;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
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
        if (shouldHoldShoreExitStanding(self.getBlackboard().aiShoreExitActive,
                self.getBlackboard().aiStandingUnderwater)) {
            self.setSwimming(false);
            self.setPose(Pose.STANDING);
            self.getBlackboard().aiSwimming = false;
            return true;
        }
        if (self.isPassenger() || self.getAbilities().flying) return false;
        if (shouldRetainCrouching(inWater(self), self.isShiftKeyDown(), self.hasPose(Pose.CROUCHING))) return true;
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

    static boolean shouldHoldShoreExitStanding(boolean shoreExitActive, boolean standingUnderwater) {
        return shoreExitActive && standingUnderwater;
    }

    static boolean shouldStandUnderwater(boolean standingUnderwater, boolean inWater) {
        return standingUnderwater && inWater;
    }

    public static boolean shouldRetainSwimming(CompanionPlayer self) {
        if (shouldRetainCrouching(inWater(self), self.isShiftKeyDown(), self.hasPose(Pose.CROUCHING))) return false;
        return !self.isPassenger() && !self.getAbilities().flying && !self.onClimbable()
                && (shouldRetainSwimming(self.hasPose(Pose.SWIMMING), clearAbove(self))
                || shouldRetainSwimmingInLowCeiling(self));
    }

    private static boolean shouldRetainSwimmingInLowCeiling(CompanionPlayer self) {
        CompanionBlackboard board = self.getBlackboard();
        boolean waterContext = inWater(self)
                && (board.aiSwimming || board.aiStandingUnderwater || self.hasPose(Pose.SWIMMING));
        BlockPos feet = self.blockPosition();
        return shouldRetainSwimmingInLowCeiling(waterContext, clear(self, feet.above()),
                clear(self, feet.above(2)));
    }

    public static boolean shouldRetainSwimmingInLowCeiling(boolean waterContext, boolean clearAbove,
                                                            boolean clearAboveTwo) {
        return waterContext && (!clearAbove || !clearAboveTwo);
    }

    static boolean shouldRetainCrouching(boolean inWater, boolean shiftKeyDown, boolean crouching) {
        return inWater && shiftKeyDown && crouching;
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

    private static boolean inWater(CompanionPlayer self) {
        return self.isInWater() || self.isEyeInFluid(FluidTags.WATER);
    }

    private static boolean clearAbove(CompanionPlayer self) {
        return clear(self, self.blockPosition().above());
    }

    private static boolean clear(CompanionPlayer self, BlockPos pos) {
        return self.serverLevel().getBlockState(pos)
                .getCollisionShape(self.serverLevel(), pos).isEmpty();
    }
}
