package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Route progression policy and bounded stuck/recovery state for the follow module. */
final class FollowRouteState {
    static final int STUCK_THRESHOLD_TICKS = 20;
    static final int RECOVERY_DURATION_TICKS = 20;
    static final int RECOVERY_STUCK_THRESHOLD_TICKS = 10;
    static final double PASSED_NODE_DISTANCE = 1.8;
    static final double UNDERWATER_NODE_APPROACH_DISTANCE = 0.35;
    static final double UNDERWATER_PASSED_NODE_DISTANCE = 0.85;
    static final double UNDERWATER_CENTERED_APPROACH_DISTANCE = 0.28;
    static final double HEIGHT_DIFFERENCE = 0.1;
    private static final double STUCK_DISTANCE_SQR = 0.04;

    /** Start after an already-passed first node when a refreshed route is published. */
    static int initialNodeIndex(List<BlockPos> route, Vec3 position) {
        if (route == null || route.size() < 2) return 0;
        Vec3 first = route.get(0).getBottomCenter(), second = route.get(1).getBottomCenter();
        Vec3 toFirst = first.subtract(position), toSecond = second.subtract(position);
        Vec3 firstHorizontal = new Vec3(toFirst.x, 0.0, toFirst.z);
        Vec3 secondHorizontal = new Vec3(toSecond.x, 0.0, toSecond.z);
        boolean passed = firstHorizontal.dot(secondHorizontal) < 0.0
                || position.distanceTo(second) < first.distanceTo(second);
        return passed ? 1 : 0;
    }
    private Vec3 stuckAnchor;
    private int stuckTicks;
    private int recoveryTicks;
    private Vec3 recoveryAnchor;
    private int recoveryStuckTicks;

    boolean isRecovering() {
        return recoveryTicks > 0;
    }

    void updateStuck(Vec3 position) {
        if (stuckAnchor == null || position.distanceToSqr(stuckAnchor) >= STUCK_DISTANCE_SQR) {
            stuckAnchor = position;
            stuckTicks = 0;
            return;
        }
        if (++stuckTicks >= STUCK_THRESHOLD_TICKS) {
            recoveryTicks = RECOVERY_DURATION_TICKS;
            stuckTicks = 0;
            recoveryAnchor = position;
            recoveryStuckTicks = 0;
        }
    }

    boolean tickRecovery() {
        if (!isRecovering()) {
            return false;
        }
        if (--recoveryTicks <= 0) {
            recoveryTicks = 0;
            recoveryAnchor = null;
            recoveryStuckTicks = 0;
            return true;
        }
        return false;
    }

    /** Returns true when ten stationary recovery ticks require a route progression decision. */
    boolean updateForwardRecoveryStuck(Vec3 position) {
        if (recoveryAnchor == null || position.distanceToSqr(recoveryAnchor) >= STUCK_DISTANCE_SQR) {
            recoveryAnchor = position;
            recoveryStuckTicks = 0;
            return false;
        }
        if (++recoveryStuckTicks < RECOVERY_STUCK_THRESHOLD_TICKS) {
            return false;
        }
        recoveryAnchor = null;
        recoveryStuckTicks = 0;
        recoveryTicks = 0;
        return true;
    }

    void clearRecovery() {
        recoveryTicks = 0;
        recoveryAnchor = null;
        recoveryStuckTicks = 0;
        resetStuck();
    }

    void resetStuck() {
        stuckAnchor = null;
        stuckTicks = 0;
    }

    void reset() {
        clearRecovery();
    }

    static boolean shouldAdvanceNode(int nodeIndex, int routeSize, Vec3 toCurrent, Vec3 toNext,
                                     double previousDistance, double approach) {
        return shouldAdvanceNode(nodeIndex, routeSize, toCurrent, toNext, previousDistance, approach, false);
    }

    static boolean shouldAdvanceNode(int nodeIndex, int routeSize, Vec3 toCurrent, Vec3 toNext,
                                     double previousDistance, double approach, boolean fullThreeDimensional) {
        double distance = fullThreeDimensional ? toCurrent.length() : nodeDistance(toCurrent);
        boolean approached = distance <= approach && (previousDistance < 0.0 || distance <= previousDistance);
        return approached || shouldAdvancePassedNode(nodeIndex, routeSize, toCurrent, toNext,
                fullThreeDimensional ? UNDERWATER_PASSED_NODE_DISTANCE : PASSED_NODE_DISTANCE);
    }

    static boolean shouldHoldRisingNode(double selfY, double nextY) {
        return selfY < nextY - 0.15;
    }

    static boolean shouldAdvanceLandNode(int nodeIndex, int routeSize, Vec3 toCurrent, Vec3 toNext,
                                         double previousDistance, double approach, double selfY, double nextY) {
        return shouldAdvanceLandNode(nodeIndex, routeSize, toCurrent, toNext, previousDistance, approach,
                selfY, nextY, false);
    }

    static boolean shouldAdvanceLandNode(int nodeIndex, int routeSize, Vec3 toCurrent, Vec3 toNext,
                                         double previousDistance, double approach, double selfY, double nextY,
                                         boolean parkourActive) {
        if (parkourActive) {
            double distance = isDownhillNode(selfY, nextY) ? toCurrent.horizontalDistance() : nodeDistance(toCurrent);
            return distance <= approach && (previousDistance < 0.0 || distance <= previousDistance);
        }
        if (isDownhillNode(selfY, nextY)) {
            return shouldAdvanceDownhillNode(nodeIndex, routeSize, toCurrent, toNext, previousDistance, approach);
        }
        boolean passedUpper = nextY > selfY + 0.25
                && shouldAdvancePassedNode(nodeIndex, routeSize, toCurrent, toNext);
        return (passedUpper || !shouldHoldRisingNode(selfY, nextY))
                && shouldAdvanceNode(nodeIndex, routeSize, toCurrent, toNext, previousDistance, approach);
    }

    static boolean isDownhillNode(double selfY, double currentY) {
        return currentY < selfY - HEIGHT_DIFFERENCE;
    }

    static boolean shouldAdvanceDownhillNode(int nodeIndex, int routeSize, Vec3 toCurrent, Vec3 toNext,
                                             double previousDistance, double approach) {
        double distance = toCurrent.horizontalDistance();
        boolean approached = distance <= approach && (previousDistance < 0.0 || distance <= previousDistance);
        return approached || shouldAdvancePassedDownhillNode(nodeIndex, routeSize, toCurrent, toNext);
    }

    static boolean shouldAdvancePassedDownhillNode(int nodeIndex, int routeSize, Vec3 toCurrent, Vec3 toNext) {
        return nodeIndex >= 0 && nodeIndex + 1 < routeSize
                && new Vec3(toCurrent.x, 0.0, toCurrent.z)
                .dot(new Vec3(toNext.x, 0.0, toNext.z)) < 0.0;
    }

    static double nodeDistance(Vec3 toCurrent) {
        return Math.abs(toCurrent.y) > 0.1 ? toCurrent.length() : toCurrent.horizontalDistance();
    }

    static boolean shouldAdvancePassedNode(int nodeIndex, int routeSize, Vec3 toCurrent, Vec3 toNext) {
        return shouldAdvancePassedNode(nodeIndex, routeSize, toCurrent, toNext, PASSED_NODE_DISTANCE);
    }

    static boolean shouldAdvancePassedNode(int nodeIndex, int routeSize, Vec3 toCurrent, Vec3 toNext,
                                           double maxDistance) {
        return nodeIndex >= 0 && nodeIndex + 1 < routeSize
                && toCurrent.dot(toNext) < 0.0 && toCurrent.length() < maxDistance;
    }

    static boolean shouldAdvancePassedNode(int nodeIndex, int routeSize, Vec3 toCurrent, Vec3 toNext,
                                           double maxDistance, boolean parkourActive) {
        return !parkourActive && shouldAdvancePassedNode(nodeIndex, routeSize, toCurrent, toNext, maxDistance);
    }

    static boolean shouldRecoverForward(boolean nearDropEdge, boolean stairOrSlab) {
        return nearDropEdge || stairOrSlab;
    }

    static boolean shouldRecoverForward(boolean nearDropEdge, boolean stairOrSlab, boolean collisionJump) {
        return collisionJump || shouldRecoverForward(nearDropEdge, stairOrSlab);
    }

    static boolean hasHeightChangeInNextTwoNodes(List<BlockPos> route, int nodeIndex, double selfY) {
        if (nodeIndex < 0) {
            return false;
        }
        for (int index = nodeIndex + 1; index <= nodeIndex + 2 && index < route.size(); index++) {
            if (Math.abs(route.get(index).getY() - selfY) > HEIGHT_DIFFERENCE) {
                return true;
            }
        }
        return false;
    }
}
