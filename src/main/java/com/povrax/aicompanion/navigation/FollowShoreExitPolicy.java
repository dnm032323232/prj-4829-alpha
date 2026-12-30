package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/** Owns the persistent shore-exit latch and its dry-ground arming rules. */
final class FollowShoreExitPolicy {
    static final double DIRECT_DISTANCE = FollowTraversal.WATER_EXIT_DIRECT_DISTANCE;

    private FollowShoreExitPolicy() {
    }

    static boolean shouldClear(boolean inWater, boolean grounded, boolean targetInWater,
                               boolean targetNull, boolean inShoreWater) {
        return targetNull || targetInWater || (!inWater && grounded && !inShoreWater);
    }

    static boolean shouldArm(boolean inWater, boolean targetDry, boolean waterExit,
                             double horizontalDistance, boolean groundTowardTarget) {
        return inWater && targetDry
                && (waterExit || horizontalDistance <= DIRECT_DISTANCE && groundTowardTarget);
    }

    static boolean nextActive(boolean active, boolean clear, boolean arm) {
        return !clear && (active || arm);
    }

    static boolean clearIfNeeded(CompanionPlayer self, ServerPlayer target) {
        ServerLevel level = self.serverLevel();
        boolean inShoreWater = hasShoreWater(self.blockPosition(),
                pos -> level.getFluidState(pos).is(FluidTags.WATER));
        boolean clear = shouldClear(self.isInWater(), self.onGround(),
                target != null && target.isInWater(), target == null, inShoreWater);
        if (clear) self.getBlackboard().aiShoreExitActive = false;
        return clear;
    }

    static boolean hasShoreWater(BlockPos feet, Predicate<BlockPos> water) {
        return water.test(feet) || water.test(feet.below());
    }

    /** Update before proximity, route refresh, or A* so an active exit cannot be bypassed. */
    static void prepare(CompanionPlayer self, ServerPlayer target, Vec3 targetPos) {
        CompanionBlackboard board = self.getBlackboard();
        boolean inWater = self.isInWater();
        boolean targetInWater = target != null && target.isInWater();
        boolean clear = clearIfNeeded(self, target);
        boolean targetDry = target != null && !targetInWater && !target.getAbilities().flying;
        Vec3 position = targetPos != null ? targetPos : target == null ? null : target.position();
        double horizontal = position == null ? Double.POSITIVE_INFINITY
                : Math.hypot(position.x - self.getX(), position.z - self.getZ());
        boolean waterExit = !clear && targetDry && FollowTraversal.canWaterExit(self, target);
        boolean ground = !clear && targetDry && horizontal <= DIRECT_DISTANCE
                && hasGroundTowardTarget(self.blockPosition(), self.position(), position, solid(self.serverLevel()));
        board.aiShoreExitActive = nextActive(board.aiShoreExitActive, clear,
                shouldArm(inWater, targetDry, waterExit, horizontal, ground));
    }

    private static Predicate<BlockPos> solid(ServerLevel level) {
        return pos -> level.isLoaded(pos)
                && !level.getBlockState(pos).is(BlockTags.CLIMBABLE)
                && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    static boolean hasGroundTowardTarget(BlockPos origin, Vec3 selfPos, Vec3 targetPos,
                                         Predicate<BlockPos> solid) {
        Vec3 delta = targetPos.subtract(selfPos);
        int[][] directions = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        for (int[] direction : directions) {
            BlockPos ahead = origin.offset(direction[0], 0, direction[1]);
            Vec3 toAhead = ahead.getCenter().subtract(selfPos);
            if (toAhead.x * delta.x + toAhead.z * delta.z > 0.0
                    && (solid.test(ahead.above()) || solid.test(ahead) || solid.test(ahead.below()))) return true;
        }
        return false;
    }
}
