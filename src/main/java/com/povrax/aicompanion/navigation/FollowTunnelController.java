package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import com.povrax.aicompanion.core.CompanionSwimmingPose;
import com.povrax.aicompanion.navigation.aquatic.AquaticPoseAndTravel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

/** Keeps route movement in a swimming pose through one-block-high tunnels, including dry sections. */
final class FollowTunnelController {
    private static final double ENTER_DISTANCE_SQR = 1.5 * 1.5;

    private FollowTunnelController() {}

    static void update(CompanionPlayer self, BlockPos next) {
        boolean onClimbable = self.onClimbable();
        if (onClimbable) { CompanionSwimmingPose.standOnClimbable(self); return; }
        boolean currentTunnel = isTunnel(self, self.blockPosition());
        boolean nextTunnel = next != null && isTunnel(self, next);
        double nextDistanceSqr = next == null ? Double.POSITIVE_INFINITY
                : self.position().distanceToSqr(next.getBottomCenter());
        boolean active = shouldUseTunnelPose(onClimbable, currentTunnel, nextTunnel, nextDistanceSqr);
        CompanionBlackboard board = self.getBlackboard();
        boolean wasActive = board.aiTunnelSwimming;
        board.aiTunnelSwimming = active;
        if (active) AquaticPoseAndTravel.updateTunnelSwimming(self, true);
        else if (wasActive) AquaticPoseAndTravel.resetSwimming(self);
    }

    static void reset(CompanionPlayer self) { self.getBlackboard().aiTunnelSwimming = false; }

    static boolean shouldCenterNext(CompanionPlayer self, BlockPos current, BlockPos next) {
        return next != null && shouldCenterNext(self.getBlackboard().aiTunnelSwimming,
                isNarrowPassage(self, current), isNarrowPassage(self, next));
    }

    static boolean shouldCenterNext(boolean tunnelSwimming, boolean currentNarrow, boolean nextNarrow) {
        return tunnelSwimming || currentNarrow || nextNarrow;
    }

    private static boolean isNarrowPassage(CompanionPlayer self, BlockPos pos) {
        ServerLevel level = self.serverLevel();
        if (hasCollision(level, pos.above())) return true;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (hasCollision(level, pos.relative(direction))) return true;
        }
        return false;
    }

    private static boolean hasCollision(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    static boolean shouldUseTunnelPose(boolean currentTunnel, boolean nextTunnel, double distanceSqr) {
        return currentTunnel || nextTunnel && distanceSqr <= ENTER_DISTANCE_SQR;
    }

    static boolean shouldUseTunnelPose(boolean onClimbable, boolean currentTunnel, boolean nextTunnel,
                                       double distanceSqr) {
        return !onClimbable && shouldUseTunnelPose(currentTunnel, nextTunnel, distanceSqr);
    }

    static boolean isTunnel(boolean clear, boolean clearAbove) { return clear && !clearAbove; }

    private static boolean isTunnel(CompanionPlayer self, BlockPos pos) {
        return isTunnel(clear(self, pos), clear(self, pos.above()));
    }

    private static boolean clear(CompanionPlayer self, BlockPos pos) {
        return self.serverLevel().getBlockState(pos)
                .getCollisionShape(self.serverLevel(), pos).isEmpty();
    }
}
