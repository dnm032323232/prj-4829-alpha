package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathType;

import java.util.function.Predicate;

/** Adds clearance-checked water edges and supported shore exits to the swim graph. */
final class FollowWaterGraph {
    interface Access {
        boolean isFloatAllowed();
        boolean waterAt(BlockPos pos);
        default boolean downwardBubbleAt(BlockPos pos) {
            return false;
        }
        boolean clearAt(BlockPos pos);
        default boolean fitsSwimBox(BlockPos pos) {
            return clearAt(pos);
        }
        default boolean openSurfaceAt(BlockPos pos) {
            return waterAt(pos) && !waterAt(pos.above())
                    && clearAt(pos.above()) && clearAt(pos.above(2));
        }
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
        count = removeForbiddenUpwardEdges(access, neighbors, count, from);
        count = addOpenSurfaceExit(access, neighbors, count, current, from);
        count = addVertical(access, neighbors, count, current, from.below());
        count = addVertical(access, neighbors, count, current, from.above());
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            count = addWater(access, neighbors, count, current, from.relative(direction));
            count = addShore(access, neighbors, count, current, from.relative(direction));
            count = addShore(access, neighbors, count, current, from.relative(direction).above());
        }
        return count;
    }

    private static int removeForbiddenUpwardEdges(Access access, Node[] neighbors, int count, BlockPos from) {
        int write = 0;
        for (int read = 0; read < count; read++) {
            Node neighbor = neighbors[read];
            if (neighbor == null) continue;
            BlockPos to = neighbor.asBlockPos();
            if (isUnsafeWaterDiagonal(access, from, to)) continue;
            boolean openWaterExit = to.equals(from.above()) && !access.waterAt(to)
                    && !access.openSurfaceAt(from);
            if (to.getY() > from.getY() && access.waterAt(to) && !access.fitsSwimBox(to)) continue;
            if (to.getY() > from.getY() && (openWaterExit
                    || access.downwardBubbleAt(from) || access.downwardBubbleAt(to))) {
                continue;
            }
            neighbors[write++] = neighbor;
        }
        for (int index = write; index < count; index++) neighbors[index] = null;
        return write;
    }

    private static int addOpenSurfaceExit(Access access, Node[] neighbors, int count,
                                          Node current, BlockPos from) {
        BlockPos target = from.above();
        if (!access.openSurfaceAt(from) || access.waterAt(target)) return count;
        return add(access, neighbors, count, current, target);
    }

    private static int addVertical(Access access, Node[] neighbors, int count,
                                   Node current, BlockPos target) {
        BlockPos from = current.asBlockPos();
        if (!isVerticalTransition(from, target, access::waterAt, access::clearAt,
                access::downwardBubbleAt, access::fitsSwimBox)) {
            return count;
        }
        return add(access, neighbors, count, current, target);
    }

    private static int addWater(Access access, Node[] neighbors, int count,
                                Node current, BlockPos target) {
        BlockPos from = current.asBlockPos();
        if (!isHorizontalWaterTransition(from, target, access::waterAt, access::clearAt)) {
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

    private static boolean isUnsafeWaterDiagonal(Access access, BlockPos from, BlockPos to) {
        if (!isHorizontalDiagonal(from, to) || !access.waterAt(from) || !access.waterAt(to)) return false;
        return !isDiagonalWaterTransition(from, to, access::waterAt, access::clearAt);
    }

    /** Both orthogonal side voxels must be water and collision-free for a diagonal water edge. */
    static boolean isDiagonalWaterTransition(BlockPos from, BlockPos to, Predicate<BlockPos> water,
                                             Predicate<BlockPos> clear) {
        if (!isHorizontalDiagonal(from, to) || !water.test(from) || !water.test(to)
                || !clear.test(from) || !clear.test(to)) return false;
        int dx = to.getX() - from.getX();
        int dz = to.getZ() - from.getZ();
        BlockPos xSide = from.offset(dx, 0, 0);
        BlockPos zSide = from.offset(0, 0, dz);
        return water.test(xSide) && clear.test(xSide) && water.test(zSide) && clear.test(zSide);
    }

    private static boolean isHorizontalDiagonal(BlockPos from, BlockPos to) {
        return from.getY() == to.getY()
                && Math.abs(to.getX() - from.getX()) == 1
                && Math.abs(to.getZ() - from.getZ()) == 1;
    }

    /** A same-Y water neighbor needs only its destination feet position to be collision-free. */
    static boolean isHorizontalWaterTransition(BlockPos from, BlockPos to, Predicate<BlockPos> water,
                                               Predicate<BlockPos> clear) {
        return from.getY() == to.getY()
                && Math.abs(to.getX() - from.getX()) + Math.abs(to.getZ() - from.getZ()) == 1
                && water.test(from) && water.test(to) && clear.test(to);
    }

    /** Both endpoints must contain water; downward-bubble protection remains destination-specific. */
    static boolean isVerticalTransition(BlockPos from, BlockPos to, Predicate<BlockPos> water,
                                        Predicate<BlockPos> clear, Predicate<BlockPos> downwardBubble) {
        return isVerticalTransition(from, to, water, clear, downwardBubble, clear);
    }

    static boolean isVerticalTransition(BlockPos from, BlockPos to, Predicate<BlockPos> water,
                                        Predicate<BlockPos> clear, Predicate<BlockPos> downwardBubble,
                                        Predicate<BlockPos> fitsSwimBox) {
        if (from.getX() != to.getX() || from.getZ() != to.getZ()
                || Math.abs(from.getY() - to.getY()) != 1) {
            return false;
        }
        if (to.getY() > from.getY() && (downwardBubble.test(from) || downwardBubble.test(to))) {
            return false;
        }
        return water.test(from) && water.test(to) && clear.test(to)
                && (to.getY() < from.getY() || fitsSwimBox.test(to));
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
