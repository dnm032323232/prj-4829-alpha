package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathType;

import java.util.function.Predicate;

/** Adds clearance-checked vertical water edges and supported shore exits to the swim graph. */
final class FollowWaterGraph {
    interface Access {
        boolean isFloatAllowed();
        boolean waterAt(BlockPos pos);
        boolean clearAt(BlockPos pos);
        default boolean solidAt(BlockPos pos) {
            return !clearAt(pos);
        }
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
        count = addVertical(access, neighbors, count, current, from.above());
        count = addSurfaceExit(access, neighbors, count, current, from.above());
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            count = addShore(access, neighbors, count, current, from.relative(direction));
            count = addShore(access, neighbors, count, current, from.relative(direction).above());
        }
        return count;
    }

    private static int addVertical(Access access, Node[] neighbors, int count,
                                   Node current, BlockPos target) {
        BlockPos from = current.asBlockPos();
        if (!isVerticalTransition(from, target, access::waterAt, access::clearAt)) {
            return count;
        }
        return add(access, neighbors, count, current, target);
    }

    private static int addSurfaceExit(Access access, Node[] neighbors, int count,
                                      Node current, BlockPos target) {
        BlockPos from = current.asBlockPos();
        if (!isSurfaceExit(from, target, access::waterAt, access::clearAt)) {
            return count;
        }
        return add(access, neighbors, count, current, target);
    }

    private static int addShore(Access access, Node[] neighbors, int count,
                                Node current, BlockPos target) {
        BlockPos from = current.asBlockPos();
        if (!isShoreTransition(from, target, access::waterAt, access::clearAt, access::solidAt)) {
            return count;
        }
        return add(access, neighbors, count, current, target);
    }

    /** Adds a path node once, retaining the strongest malus from repeated graph visits. */
    private static int add(Access access, Node[] neighbors, int count, Node current, BlockPos target) {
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

    /** The highest water node may step into the clear air block directly above it. */
    static boolean isSurfaceExit(BlockPos from, BlockPos to, Predicate<BlockPos> water,
                                 Predicate<BlockPos> clear) {
        return to.equals(from.above()) && water.test(from) && !water.test(to)
                && clear.test(to) && clear.test(to.above());
    }

    /** A shore node is a horizontal neighbor at the same Y or one block above, with support and two clear blocks. */
    static boolean isShoreTransition(BlockPos from, BlockPos to, Predicate<BlockPos> water,
                                     Predicate<BlockPos> clear, Predicate<BlockPos> solid) {
        int vertical = to.getY() - from.getY();
        if ((vertical != 0 && vertical != 1)
                || Math.abs(to.getX() - from.getX()) + Math.abs(to.getZ() - from.getZ()) != 1) {
            return false;
        }
        return water.test(from) && !water.test(to)
                && solid.test(to.below()) && clear.test(to) && clear.test(to.above());
    }
}
