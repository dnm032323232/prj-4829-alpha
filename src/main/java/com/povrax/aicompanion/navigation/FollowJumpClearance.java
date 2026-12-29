package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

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
