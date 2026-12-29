package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Finds the block or route node that requires centered, no-jump/no-sprint traversal. */
final class FollowNarrowPassage {
    static final double DISTANCE = 3.0;

    private FollowNarrowPassage() {
    }

    static boolean isNarrowPassage(CompanionPlayer self, BlockPos next) {
        return target(self, List.of(next), 0) != null;
    }

    /** Returns the exact block/node center to steer toward, or null when no guard is active. */
    static BlockPos target(CompanionPlayer self, List<BlockPos> route, int nodeIndex) {
        if (route.isEmpty() || nodeIndex < 0 || nodeIndex >= route.size()) {
            return null;
        }
        ServerLevel level = self.serverLevel();
        BlockPos origin = self.blockPosition();
        BlockPos active = route.get(nodeIndex);
        Vec3 activeDirection = active.getBottomCenter().subtract(self.position());
        BlockPos activeFront = FollowDoorController.front(origin, active, activeDirection);
        boolean collisionJump = FollowTraversal.canJumpCollision(self, active, activeDirection);
        boolean risingStep = FollowJumpClearance.isRisingStep(self.getY(), active, collisionJump);
        BlockPos targetStep = FollowJumpClearance.targetStep(origin, active, activeDirection, collisionJump);
        boolean originLow = FollowTraversal.hasLowCeiling(level, origin) || FollowTraversal.hasLowCeiling(level, active)
                || hasCollision(level, activeFront.above(2));
        if (FollowJumpClearance.isCeilingGuardActive(risingStep, originLow, targetStep,
                pos -> hasCollision(level, pos))) {
            return active;
        }
        if (nearbyOpenable(self, level, origin) != null) {
            return active;
        }
        for (int index = nodeIndex; index <= nodeIndex + 2 && index < route.size(); index++) {
            BlockPos node = route.get(index);
            Vec3 direction = node.getBottomCenter().subtract(self.position());
            BlockPos front = FollowDoorController.front(origin, node, direction);
            BlockPos block = nearbyOpenable(self, level, node);
            if (block != null) {
                return block;
            }
            block = nearbyOpenable(self, level, front);
            if (block != null) {
                return block;
            }
        }
        for (int index = nodeIndex + 1; index <= nodeIndex + 2 && index < route.size(); index++) {
            BlockPos node = route.get(index);
            if (isNarrowEntry(self, level, node)) {
                return node;
            }
        }
        return null;
    }

    private static BlockPos nearbyOpenable(CompanionPlayer self, ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos) || !FollowDoorController.isOpenable(level.getBlockState(pos))) {
            return null;
        }
        return suppressesMovement(self.position(), pos) ? pos : null;
    }

    /** The same guard suppresses both jump and sprint in FollowModule. */
    static boolean suppressesMovement(Vec3 playerPos, BlockPos pos) {
        return FollowDoorController.withinRange(playerPos, pos, DISTANCE);
    }

    private static boolean hasCollision(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static boolean isNarrowEntry(CompanionPlayer self, ServerLevel level, BlockPos node) {
        BlockPos origin = self.blockPosition();
        Vec3 direction = node.getBottomCenter().subtract(self.position());
        BlockPos front = FollowDoorController.front(origin, node, direction);
        boolean collisionJump = FollowTraversal.canJumpCollision(self, node, direction);
        boolean risingStep = FollowJumpClearance.isRisingStep(self.getY(), node, collisionJump);
        BlockPos targetStep = FollowJumpClearance.targetStep(origin, node, direction, collisionJump);
        boolean originLow = FollowTraversal.hasLowCeiling(level, node) || hasCollision(level, front.above(2));
        return FollowJumpClearance.isCeilingGuardActive(risingStep, originLow, targetStep,
                pos -> hasCollision(level, pos));
    }
}
