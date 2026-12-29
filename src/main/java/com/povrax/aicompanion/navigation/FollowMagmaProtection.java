package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.Blocks;

/** Holds sneak/crouch protection while a companion is approaching or standing on magma. */
final class FollowMagmaProtection {
    static final double CONTROLLER_APPROACH_DISTANCE = 1.5;
    static final double WATER_APPROACH_HEIGHT = 0.4;

    private FollowMagmaProtection() {
    }

    static boolean shouldCrouchForMagma(boolean inWater, double distanceToDestination) {
        return inWater && Double.isFinite(distanceToDestination) && distanceToDestination >= 0.0
                && distanceToDestination <= CONTROLLER_APPROACH_DISTANCE;
    }

    static boolean shouldHoldShiftOnMagma(boolean inWater, boolean underfoot, double heightAboveMagma) {
        return inWater && (underfoot || Double.isFinite(heightAboveMagma) && heightAboveMagma >= 0.0
                && heightAboveMagma <= WATER_APPROACH_HEIGHT);
    }

    static void protectController(CompanionPlayer self, BlockPos destination) {
        double distance = self.position().distanceTo(destination.getBottomCenter());
        if (shouldCrouchForMagma(self.isInWater(), distance)) crouch(self);
    }

    /** Applies after normal water input so its input clearing cannot release the protection. */
    static void protectWater(CompanionPlayer self) {
        if (!self.isInWater()) return;
        ServerLevel level = self.serverLevel();
        BlockPos feet = self.blockPosition();
        BlockPos below = feet.below();
        boolean magmaBelow = isMagma(level, below);
        double height = self.getY() - (below.getY() + 1.0);
        boolean underfoot = isMagma(level, feet) || magmaBelow && height <= 0.0;
        if (shouldHoldShiftOnMagma(true, underfoot, magmaBelow ? height : Double.NaN)) crouch(self);
    }

    static ProtectionInput crouchInput() {
        return new ProtectionInput(Pose.CROUCHING, true);
    }

    private static void crouch(CompanionPlayer self) {
        self.getBlackboard().aiSwimming = false;
        self.getBlackboard().aiStandingUnderwater = false;
        self.getBlackboard().aiTunnelSwimming = false;
        self.setSwimming(false);
        ProtectionInput input = crouchInput();
        self.setPose(input.pose());
        self.setShiftKeyDown(input.shift());
    }

    record ProtectionInput(Pose pose, boolean shift) {
    }

    private static boolean isMagma(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).is(Blocks.MAGMA_BLOCK);
    }
}
