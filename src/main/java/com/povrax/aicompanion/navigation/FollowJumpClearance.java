package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Predicate;

/** Target-aware ceiling policy for rising steps and collision steps. */
final class FollowJumpClearance {
    private FollowJumpClearance() {
    }

    static boolean isRisingStep(double selfY, BlockPos next, boolean collisionJump) {
        return next.getY() > selfY + 0.1 || collisionJump;
    }

    static BlockPos targetStep(BlockPos origin, BlockPos next, Vec3 direction, boolean collisionJump) {
        return collisionJump ? FollowDoorController.front(origin, next, direction) : next;
    }

    static boolean hasTargetClearance(BlockPos targetStep, Predicate<BlockPos> collision) {
        return !collision.test(targetStep.above()) && !collision.test(targetStep.above(2));
    }

    /** Validates the current segment and a rising look-ahead node without using the origin ceiling. */
    static boolean hasClearRisingAhead(CompanionPlayer self, List<BlockPos> route, int nodeIndex) {
        return hasClearRisingAhead(self, route, nodeIndex, nodeIndex + 2);
    }

    static boolean hasClearRisingAhead(CompanionPlayer self, List<BlockPos> route, int nodeIndex, int lastIndex) {
        if (nodeIndex < 0 || nodeIndex >= route.size()) return false;
        ServerLevel level = self.serverLevel();
        BlockPos origin = self.blockPosition();
        BlockPos current = route.get(nodeIndex);
        Vec3 currentDirection = current.getBottomCenter().subtract(self.position());
        BlockPos currentFront = FollowDoorController.front(origin, current, currentDirection);
        boolean currentCollision = FollowTraversal.canJumpCollision(self, current, currentDirection);
        BlockPos currentTarget = targetStep(origin, current, currentDirection, currentCollision);
        if (!hasTargetClearance(currentTarget, pos -> hasCollision(level, pos))
                || !hasTargetClearance(currentFront, pos -> hasCollision(level, pos))) return false;
        for (int index = nodeIndex; index <= lastIndex && index < route.size(); index++) {
            BlockPos node = route.get(index);
            Vec3 direction = node.getBottomCenter().subtract(self.position());
            BlockPos front = FollowDoorController.front(origin, node, direction);
            if (!level.isLoaded(node) || !level.isLoaded(front)
                    || FollowDoorController.isOpenable(level.getBlockState(node))
                    || FollowDoorController.isOpenable(level.getBlockState(front))) return false;
        }
        for (int index = nodeIndex + 1; index <= lastIndex && index < route.size(); index++) {
            BlockPos node = route.get(index);
            Vec3 direction = node.getBottomCenter().subtract(self.position());
            if (node.getY() <= self.getY() + 0.1 || direction.horizontalDistance() > 1.5
                    || FollowNarrowPassage.target(self, route, index) != null) continue;
            boolean collisionJump = FollowTraversal.canJumpCollision(self, node, direction);
            BlockPos target = targetStep(origin, node, direction, collisionJump);
            if (hasTargetClearance(target, pos -> hasCollision(level, pos))) return true;
        }
        return false;
    }

    /** A rising step ignores the origin ceiling and uses only its own two-block clearance. */
    static boolean isCeilingGuardActive(boolean risingStep, boolean originLow,
                                        BlockPos targetStep, Predicate<BlockPos> collision) {
        return risingStep ? !hasTargetClearance(targetStep, collision) : originLow;
    }

    /** FollowModule's origin/next ceiling policy with the same rising-step exception. */
    static boolean isCeilingGuardActive(ServerLevel level, BlockPos origin, BlockPos next,
                                        double selfY, boolean collisionJump, Vec3 direction) {
        boolean rising = isRisingStep(selfY, next, collisionJump);
        BlockPos target = targetStep(origin, next, direction, collisionJump);
        boolean originLow = hasCollision(level, origin.above(2)) || hasCollision(level, next.above(2));
        return isCeilingGuardActive(rising, originLow, target, pos -> hasCollision(level, pos));
    }

    private static boolean hasCollision(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }
}
