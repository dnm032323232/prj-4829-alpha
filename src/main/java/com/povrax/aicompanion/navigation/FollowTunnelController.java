package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import com.povrax.aicompanion.core.CompanionSwimmingPose;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Pose;

/** Keeps route movement in a swimming pose through one-block-high tunnels, including dry sections. */
final class FollowTunnelController {
    private static final double ENTER_DISTANCE_SQR = 1.5 * 1.5;

    private FollowTunnelController() {
    }

    static void update(CompanionPlayer self, BlockPos next) {
        boolean onClimbable = self.onClimbable();
        if (onClimbable) {
            CompanionSwimmingPose.standOnClimbable(self);
            return;
        }
        boolean currentTunnel = isTunnel(self, self.blockPosition());
        boolean nextTunnel = next != null && isTunnel(self, next);
        double nextDistanceSqr = next == null ? Double.POSITIVE_INFINITY
                : self.position().distanceToSqr(next.getBottomCenter());
        boolean active = shouldUseTunnelPose(onClimbable, currentTunnel, nextTunnel, nextDistanceSqr);
        CompanionBlackboard board = self.getBlackboard();
        boolean wasActive = board.aiTunnelSwimming;
        board.aiTunnelSwimming = active;
        if (active) {
            board.aiSwimming = true;
            board.aiStandingUnderwater = false;
            self.setSwimming(true);
            self.setPose(Pose.SWIMMING); self.setJumping(false);
        } else if (wasActive) {
            FollowWaterController.resetSwimming(self);
        }
    }

    static void reset(CompanionPlayer self) {
        self.getBlackboard().aiTunnelSwimming = false;
    }

    static boolean shouldUseTunnelPose(boolean currentTunnel, boolean nextTunnel, double distanceSqr) {
        return currentTunnel || nextTunnel && distanceSqr <= ENTER_DISTANCE_SQR;
    }

    static boolean shouldUseTunnelPose(boolean onClimbable, boolean currentTunnel, boolean nextTunnel,
                                       double distanceSqr) {
        return !onClimbable && shouldUseTunnelPose(currentTunnel, nextTunnel, distanceSqr);
    }

    static boolean isTunnel(boolean clear, boolean clearAbove) {
        return clear && !clearAbove;
    }

    private static boolean isTunnel(CompanionPlayer self, BlockPos pos) {
        return isTunnel(clear(self, pos), clear(self, pos.above()));
    }

    private static boolean clear(CompanionPlayer self, BlockPos pos) {
        return self.serverLevel().getBlockState(pos)
                .getCollisionShape(self.serverLevel(), pos).isEmpty();
    }
}
