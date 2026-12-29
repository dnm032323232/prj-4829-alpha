package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/** Detects narrow side drops and supplies an idempotent transition-cost malus. */
final class FollowThinRoute {
    static final float THIN_ROUTE_MALUS = 3.0F;
    private static final double DROP_THRESHOLD = 1.5;

    private FollowThinRoute() {
    }

    static boolean hasThinSideGround(PathfindingContext context, BlockPos pos) {
        double currentGround = WalkNodeEvaluator.getFloorLevel(context.level(), pos);
        return hasThinSideGround(pos, currentGround,
                side -> hasCollision(context.level(), side), side -> supportTop(context.level(), side));
    }

    static boolean hasThinSideGround(BlockPos pos, double currentGround,
                                     Predicate<BlockPos> collision, ToDoubleFunction<BlockPos> supportTop) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos side = pos.relative(direction);
            if (collision.test(side)) continue;
            BlockPos support = side.below();
            if (!collision.test(support)) {
                support = side.below(2);
                if (!collision.test(support)) {
                    support = side.below(3);
                    if (!collision.test(support)) return true;
                }
            }
            if (currentGround - supportTop.applyAsDouble(support) > DROP_THRESHOLD) return true;
        }
        return false;
    }

    /** Max aggregation keeps repeated neighbor visits from adding the malus repeatedly. */
    static float transitionMalus(float current, float base) {
        return Math.max(current, base + THIN_ROUTE_MALUS);
    }

    private static boolean hasCollision(BlockGetter level, BlockPos pos) {
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static double supportTop(BlockGetter level, BlockPos pos) {
        VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
        return pos.getY() + (shape.isEmpty() ? 0.0 : shape.max(Direction.Axis.Y));
    }
}
