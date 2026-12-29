package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathType;

import java.util.function.Predicate;

/** Adds clearance-checked vertical edges only between water nodes in the swim-enabled graph. */
final class FollowWaterGraph {
    private FollowWaterGraph() {
    }

    static int addNeighbors(FollowPathEvaluator evaluator, Node[] neighbors, int count, Node current) {
        if (!evaluator.canFloat()) {
            return count;
        }
        BlockPos from = current.asBlockPos();
        count = addVertical(evaluator, neighbors, count, current, from.below());
        return addVertical(evaluator, neighbors, count, current, from.above());
    }

    private static int addVertical(FollowPathEvaluator evaluator, Node[] neighbors, int count,
                                   Node current, BlockPos target) {
        BlockPos from = current.asBlockPos();
        if (!isVerticalTransition(from, target, evaluator::waterAt, evaluator::clearAt)) {
            return count;
        }
        Node candidate = evaluator.nodeAt(target);
        if (candidate.closed || candidate.equals(current)) {
            return count;
        }
        PathType type = evaluator.pathTypeAt(target);
        float base = evaluator.pathMalus(type);
        if (base < 0.0F) {
            return count;
        }
        candidate.type = type;
        candidate.costMalus = Math.max(candidate.costMalus, base);
        for (int index = 0; index < count; index++) {
            if (neighbors[index].equals(candidate)) {
                neighbors[index].costMalus = Math.max(neighbors[index].costMalus, candidate.costMalus);
                return count;
            }
        }
        if (count >= neighbors.length) {
            return count;
        }
        neighbors[count++] = candidate;
        return count;
    }

    /** Both endpoints must contain water; the destination and its head position must be collision-free. */
    static boolean isVerticalTransition(BlockPos from, BlockPos to, Predicate<BlockPos> water,
                                        Predicate<BlockPos> clear) {
        if (from.getX() != to.getX() || from.getZ() != to.getZ()
                || Math.abs(from.getY() - to.getY()) != 1) {
            return false;
        }
        return water.test(from) && water.test(to) && clear.test(to) && clear.test(to.above());
    }
}
