package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathType;

import java.util.function.Predicate;

/** Adds clearance-checked vertical edges only between water nodes in the swim-enabled graph. */
final class FollowWaterGraph {
    interface Access {
        boolean isFloatAllowed();
        boolean waterAt(BlockPos pos);
        boolean clearAt(BlockPos pos);
        Node nodeAt(BlockPos pos);
        PathType pathTypeAt(BlockPos pos);
        float pathMalus(PathType type);
    }

    private FollowWaterGraph() {
    }

    static int addNeighbors(FollowPathEvaluator evaluator, Node[] neighbors, int count, Node current) {
        return addNeighbors(neighbors, count, current, evaluator);
    }

    static int addNeighbors(Node[] neighbors, int count, Node current, Access access) {
        if (!access.isFloatAllowed()) {
            return count;
        }
        BlockPos from = current.asBlockPos();
        count = addVertical(access, neighbors, count, current, from.below());
        return addVertical(access, neighbors, count, current, from.above());
    }

    private static int addVertical(Access access, Node[] neighbors, int count,
                                   Node current, BlockPos target) {
        BlockPos from = current.asBlockPos();
        if (!isVerticalTransition(from, target, access::waterAt, access::clearAt)) {
            return count;
        }
        Node candidate = access.nodeAt(target);
        if (candidate.closed || candidate.equals(current)) {
            return count;
        }
        PathType type = access.pathTypeAt(target);
        float base = access.pathMalus(type);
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
