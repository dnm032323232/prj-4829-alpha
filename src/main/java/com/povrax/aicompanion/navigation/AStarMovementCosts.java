package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Movement rules and octile costs for the asynchronous local A* search. */
final class AStarMovementCosts {
    private static final int MAX_DROP = 3;
    private static final int MAX_RISE = 1;
    private static final int[][] DIRECTIONS = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1},
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
    };
    private static final int[][] CARDINALS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int SEGMENT_DISTANCE = 14;
    private static final int MIN_SEGMENT_DISTANCE = 12;
    private static final int MAX_SEGMENT_Y = 4;

    private AStarMovementCosts() {
    }

    /** Immutable world data captured on the server thread. */
    record Snapshot(Set<BlockPos> loaded, Set<BlockPos> solid, Set<BlockPos> hazards,
                    Set<BlockPos> water) {
    }

    /** Return only transitions that are safe to enter; no Level access occurs here. */
    static List<BlockPos> neighbours(Snapshot snapshot, BlockPos pos) {
        List<BlockPos> result = new ArrayList<>(48);
        Set<BlockPos> seen = new HashSet<>();
        for (int[] direction : DIRECTIONS) {
            for (int dy = -MAX_DROP; dy <= MAX_RISE; dy++) {
                BlockPos next = pos.offset(direction[0], dy, direction[1]);
                if (canMove(snapshot, pos, next) && seen.add(next)) {
                    result.add(next);
                }
            }
        }
        // A one-block-wide pit can be crossed without making the pathfinder walk into it.
        for (int[] direction : CARDINALS) {
            BlockPos middle = pos.offset(direction[0], 0, direction[1]);
            if (!isPassable(snapshot, middle) || !isPassable(snapshot, middle.above())) {
                continue;
            }
            for (int dy = -1; dy <= 1; dy++) {
                BlockPos next = pos.offset(direction[0] * 2, dy, direction[1] * 2);
                if (canMove(snapshot, pos, next) && seen.add(next)) {
                    result.add(next);
                }
            }
        }
        return result;
    }

    private static boolean canMove(Snapshot snapshot, BlockPos from, BlockPos to) {
        int dy = to.getY() - from.getY();
        if (dy > MAX_RISE || dy < -MAX_DROP || !isNode(snapshot, to)) {
            return false;
        }
        int dx = to.getX() - from.getX();
        int dz = to.getZ() - from.getZ();
        if (dx != 0 && dz != 0 && !cornerClear(snapshot, from, dx, dz)) {
            return false;
        }
        return dy >= 0 || columnClear(snapshot, from, to);
    }

    /** Both orthogonal side cells must be open so a diagonal cannot cut a wall corner. */
    private static boolean cornerClear(Snapshot snapshot, BlockPos from, int dx, int dz) {
        BlockPos xSide = from.offset(dx, 0, 0);
        BlockPos zSide = from.offset(0, 0, dz);
        return isPassable(snapshot, xSide) && isPassable(snapshot, xSide.above())
                && isPassable(snapshot, zSide) && isPassable(snapshot, zSide.above());
    }

    /** For a drop, do not pass through a solid column above the landing position. */
    private static boolean columnClear(Snapshot snapshot, BlockPos from, BlockPos to) {
        for (int y = from.getY(); y > to.getY(); y--) {
            if (!isOpen(snapshot, new BlockPos(to.getX(), y, to.getZ()))) {
                return false;
            }
        }
        return true;
    }

    /** Water is traversable; dry nodes need support no more than three blocks below. */
    static boolean isNode(Snapshot snapshot, BlockPos pos) {
        if (!isOpen(snapshot, pos) || !isOpen(snapshot, pos.above())) {
            return false;
        }
        return isWater(snapshot, pos) || isWater(snapshot, pos.below()) || hasSupport(snapshot, pos);
    }

    private static boolean hasSupport(Snapshot snapshot, BlockPos pos) {
        for (int distance = 1; distance <= MAX_DROP + 1; distance++) {
            BlockPos below = pos.below(distance);
            if (!snapshot.loaded().contains(below) || snapshot.hazards().contains(below)) {
                return false;
            }
            if (snapshot.solid().contains(below)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isPassable(Snapshot snapshot, BlockPos pos) {
        return isOpen(snapshot, pos);
    }

    private static boolean isOpen(Snapshot snapshot, BlockPos pos) {
        return snapshot.loaded().contains(pos) && !snapshot.solid().contains(pos)
                && !snapshot.hazards().contains(pos);
    }

    private static boolean isWater(Snapshot snapshot, BlockPos pos) {
        return snapshot.water().contains(pos);
    }

    /** Clamp a distant goal to a small, passable segment inside the captured snapshot. */
    static BlockPos clampedGoal(Snapshot snapshot, BlockPos start, BlockPos goal) {
        if (!snapshot.loaded().contains(start)) {
            return null;
        }
        double dx = goal.getX() - start.getX();
        double dy = goal.getY() - start.getY();
        double dz = goal.getZ() - start.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (horizontal <= SEGMENT_DISTANCE && Math.abs(dy) <= MAX_SEGMENT_Y && isNode(snapshot, goal)) {
            return goal;
        }
        double scale = horizontal > SEGMENT_DISTANCE ? SEGMENT_DISTANCE / horizontal : 1.0;
        int desiredY = start.getY() + (int) Math.round(dy * scale);
        desiredY = start.getY() + Math.max(-MAX_SEGMENT_Y,
                Math.min(MAX_SEGMENT_Y, desiredY - start.getY()));
        BlockPos desired = new BlockPos(start.getX() + (int) Math.round(dx * scale), desiredY,
                start.getZ() + (int) Math.round(dz * scale));
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int ox = -2; ox <= 2; ox++) {
            for (int oy = -1; oy <= 1; oy++) {
                for (int oz = -2; oz <= 2; oz++) {
                    BlockPos candidate = desired.offset(ox, oy, oz);
                    if (!isNode(snapshot, candidate)) {
                        continue;
                    }
                    double fromStart = horizontalDistanceSqr(start, candidate);
                    if (horizontal > SEGMENT_DISTANCE
                            && (fromStart < MIN_SEGMENT_DISTANCE * MIN_SEGMENT_DISTANCE
                            || fromStart > SEGMENT_DISTANCE * SEGMENT_DISTANCE)) {
                        continue;
                    }
                    double score = distanceSqr(candidate, desired);
                    if (score < bestDistance) {
                        best = candidate;
                        bestDistance = score;
                    }
                }
            }
        }
        return best;
    }

    private static double distanceSqr(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dy = a.getY() - b.getY();
        double dz = a.getZ() - b.getZ();
        return dx * dx + dy * dy + dz * dz;
    }

    private static double horizontalDistanceSqr(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }

    /** Integer costs keep the priority queue deterministic without floating-point ties. */
    static int cost(BlockPos from, BlockPos to) {
        int dx = Math.abs(to.getX() - from.getX());
        int dz = Math.abs(to.getZ() - from.getZ());
        int horizontal = dx == 0 || dz == 0 ? 10 * (dx + dz) : 14;
        int vertical = to.getY() - from.getY();
        return horizontal + Math.abs(vertical) * 12 + Math.max(0, -vertical) * 4;
    }

    /** Octile heuristic for eight-way movement, with vertical movement priced separately. */
    static int heuristic(BlockPos pos, BlockPos goal) {
        int dx = Math.abs(pos.getX() - goal.getX());
        int dz = Math.abs(pos.getZ() - goal.getZ());
        int dy = Math.abs(pos.getY() - goal.getY());
        return 10 * Math.max(dx, dz) + 4 * Math.min(dx, dz) + dy * 12;
    }
}
