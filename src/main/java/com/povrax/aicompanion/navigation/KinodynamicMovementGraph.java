package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Three-dimensional, collision-checked movement graph with bounded parkour transitions. */
public final class KinodynamicMovementGraph {
    public static final int MAX_RISE = 1;
    public static final int MAX_DROP = 3;
    public static final int PARKOUR_DISTANCE = 2;
    public static final int MAX_PARKOUR_DISTANCE = 3;
    public static final double FLAT_JUMP_THRESHOLD = 0.70;
    public static final double WALL_PENALTY = 3.5;
    private static final int[][] DIRECTIONS = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1},
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
    };
    private static final int[][] CARDINALS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** A transition and its kinodynamic cost; parkour moves carry an additional penalty. */
    public record Move(BlockPos to, double cost, boolean parkour) {
    }

    public List<Move> neighbours(VoxelWorldCache cache, BlockPos from) {
        List<Move> result = new ArrayList<>(64);
        Set<BlockPos> seen = new HashSet<>();
        for (int[] direction : DIRECTIONS) {
            for (int dy = -MAX_DROP; dy <= MAX_RISE; dy++) {
                BlockPos to = from.offset(direction[0], dy, direction[1]);
                if (seen.add(to) && canMove(cache, from, to)) {
                    result.add(new Move(to, cost(from, to, false) + wallPenalty(cache, from, to), false));
                }
            }
        }
        addVerticalMoves(cache, from, seen, result);
        addParkourMoves(cache, from, seen, result);
        return result;
    }

    public boolean isStandable(VoxelWorldCache cache, BlockPos pos) {
        if (!cache.isOpen(pos) || !cache.isOpen(pos.above())) {
            return false;
        }
        for (int distance = 1; distance <= MAX_DROP + 1; distance++) {
            BlockPos below = pos.below(distance);
            if (!cache.isKnown(below) || cache.isHazard(below)) {
                return false;
            }
            if (cache.isSolid(below)) {
                double floorTopY = cache.floorTopY(below);
                return !cache.isUnjumpableWall(below) && cache.isPassable(pos, floorTopY);
            }
        }
        return false;
    }

    /** Check only the body volume; unlike isStandable this does not require support. */
    public boolean isBodyClear(VoxelWorldCache cache, BlockPos pos) {
        return cache.isPassable(pos, pos.getY());
    }

    public double cost(BlockPos from, BlockPos to, boolean parkour) {
        double horizontal = Math.sqrt((to.getX() - from.getX()) * (double) (to.getX() - from.getX())
                + (to.getZ() - from.getZ()) * (double) (to.getZ() - from.getZ()));
        double vertical = Math.abs(to.getY() - from.getY());
        return horizontal + vertical * 1.5 + (parkour ? 2.0 : 0.0);
    }

    /** True for the bounded two/three-block, one-block-high parkour ascent. */
    public static boolean isParkourAscent(BlockPos from, BlockPos to) {
        int distance = Math.abs(to.getX() - from.getX()) + Math.abs(to.getZ() - from.getZ());
        return to.getY() - from.getY() == 1 && distance >= PARKOUR_DISTANCE
                && distance <= MAX_PARKOUR_DISTANCE;
    }

    /** True for the special flat three-block transition used by the jump controller. */
    public static boolean isFlatThreeBlockJump(BlockPos from, BlockPos to) {
        int distance = Math.abs(to.getX() - from.getX()) + Math.abs(to.getZ() - from.getZ());
        return to.getY() == from.getY() && distance == MAX_PARKOUR_DISTANCE;
    }

    /** A solid block immediately beyond a landing adds a deterministic wall cost. */
    static double wallPenalty(VoxelWorldCache cache, BlockPos from, BlockPos to) {
        int dx = Integer.signum(to.getX() - from.getX());
        int dz = Integer.signum(to.getZ() - from.getZ());
        if (dx != 0 && dz != 0) {
            return 0.0;
        }
        BlockPos beyond = to.offset(dx, 0, dz);
        return cache.isSolid(beyond) || cache.isSolid(beyond.above()) ? WALL_PENALTY : 0.0;
    }

    private void addVerticalMoves(VoxelWorldCache cache, BlockPos from, Set<BlockPos> seen,
                                  List<Move> result) {
        for (int dy = -MAX_DROP; dy <= MAX_RISE; dy++) {
            if (dy == 0) {
                continue;
            }
            BlockPos to = from.offset(0, dy, 0);
            if (seen.add(to) && canMove(cache, from, to)) {
                result.add(new Move(to, cost(from, to, false), false));
            }
        }
    }

    private void addParkourMoves(VoxelWorldCache cache, BlockPos from, Set<BlockPos> seen,
                                 List<Move> result) {
        for (int[] direction : CARDINALS) {
            BlockPos middle = from.offset(direction[0], 0, direction[1]);
            if (!cache.isOpen(middle) || !cache.isOpen(middle.above())) {
                continue;
            }
            for (int distance = PARKOUR_DISTANCE; distance <= MAX_PARKOUR_DISTANCE; distance++) {
                for (int dy = -1; dy <= MAX_RISE; dy++) {
                    BlockPos to = from.offset(direction[0] * distance, dy,
                            direction[1] * distance);
                    if (!seen.add(to) || !canMove(cache, from, to) || !isStandable(cache, to)
                            || !landingClear(cache, to, direction)) {
                        continue;
                    }
                    if (distance == PARKOUR_DISTANCE && dy == 0 && isStandable(cache, middle)) {
                        continue;
                    }
                    result.add(new Move(to, cost(from, to, true), true));
                }
            }
        }
    }

    /** The landing and the next feet/head cells must both be clear. */
    static boolean landingClear(VoxelWorldCache cache, BlockPos destination, int[] direction) {
        BlockPos beyond = destination.offset(direction[0], 0, direction[1]);
        return cache.isOpen(destination) && cache.isOpen(destination.above())
                && cache.isOpen(beyond) && cache.isOpen(beyond.above());
    }

    private boolean canMove(VoxelWorldCache cache, BlockPos from, BlockPos to) {
        int dy = to.getY() - from.getY();
        if (dy > MAX_RISE || dy < -MAX_DROP || !isStandable(cache, to)) {
            return false;
        }
        int dx = to.getX() - from.getX();
        int dz = to.getZ() - from.getZ();
        if (dx != 0 && dz != 0 && !cornerClear(cache, from, dx, dz)) {
            return false;
        }
        if (!transitionClear(cache, from, to)) {
            return false;
        }
        return dy >= 0 || columnClear(cache, from, to);
    }

    private boolean transitionClear(VoxelWorldCache cache, BlockPos from, BlockPos to) {
        if (cache.isUnjumpableWall(to.below())) {
            return false;
        }
        int dx = to.getX() - from.getX();
        int dz = to.getZ() - from.getZ();
        int steps = Math.max(Math.abs(dx), Math.abs(dz));
        for (int step = 1; step < steps; step++) {
            BlockPos middle = from.offset(dx * step / steps, 0, dz * step / steps);
            if (cache.isUnjumpableWall(middle) || cache.isUnjumpableWall(middle.below())) {
                return false;
            }
        }
        return true;
    }

    private boolean cornerClear(VoxelWorldCache cache, BlockPos from, int dx, int dz) {
        BlockPos xSide = from.offset(dx, 0, 0);
        BlockPos zSide = from.offset(0, 0, dz);
        return cache.isOpen(xSide) && cache.isOpen(xSide.above())
                && cache.isOpen(zSide) && cache.isOpen(zSide.above());
    }

    private boolean columnClear(VoxelWorldCache cache, BlockPos from, BlockPos to) {
        for (int y = from.getY(); y > to.getY(); y--) {
            if (!cache.isOpen(new BlockPos(to.getX(), y, to.getZ()))
                    || !cache.isOpen(new BlockPos(to.getX(), y, to.getZ()).above())) {
                return false;
            }
        }
        return true;
    }
}
