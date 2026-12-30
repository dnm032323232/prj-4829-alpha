package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Holds sneak/crouch protection while a companion is approaching or standing on magma. */
final class FollowMagmaProtection {
    static final double CONTROLLER_APPROACH_DISTANCE = 1.5;

    private FollowMagmaProtection() {
    }

    static boolean shouldCrouchForMagma(boolean inWater, double distanceToDestination) {
        return inWater && Double.isFinite(distanceToDestination) && distanceToDestination >= 0.0
                && distanceToDestination <= CONTROLLER_APPROACH_DISTANCE;
    }

    static boolean shouldCrouchInWater(boolean swimming, boolean underfoot) {
        return underfoot && !swimming;
    }

    static boolean isUnderfoot(boolean magmaAtFeet, boolean magmaBelow, double heightAboveMagma) {
        return magmaAtFeet || magmaBelow && Double.isFinite(heightAboveMagma) && heightAboveMagma <= 0.0;
    }

    static AABB magmaScanBox(AABB box) {
        return box.inflate(0.25, 0.5, 0.25).expandTowards(0.0, -0.5, 0.0);
    }

    static void protectController(CompanionPlayer self, BlockPos destination) {
        double distance = self.position().distanceTo(destination.getBottomCenter());
        if (!shouldCrouchForMagma(self.isInWater(), distance)) return;
        if (self.hasPose(Pose.SWIMMING)) self.setShiftKeyDown(true);
        else crouch(self);
    }

    /** Applies after normal water input so its input clearing cannot release the protection. */
    static void protectWater(CompanionPlayer self) {
        if (self.getBlackboard().aiShoreExitActive || !self.isInWater()) return;
        ServerLevel level = self.serverLevel();
        AABB box = magmaScanBox(self.getBoundingBox());
        boolean magmaNear = touchesMagma(level, box);
        if (!magmaNear) return;
        BlockPos feet = self.blockPosition();
        BlockPos below = feet.below();
        boolean magmaBelow = isMagma(level, below);
        double height = self.getY() - (below.getY() + 1.0);
        boolean underfoot = isUnderfoot(isMagma(level, feet), magmaBelow, height);
        if (shouldCrouchInWater(self.hasPose(Pose.SWIMMING), underfoot)) crouch(self);
        else self.setShiftKeyDown(true);
    }

    private static boolean touchesMagma(ServerLevel level, AABB box) {
        for (BlockPos pos : BlockPos.betweenClosed(
                BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            if (isMagma(level, pos)) return true;
        }
        return false;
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
