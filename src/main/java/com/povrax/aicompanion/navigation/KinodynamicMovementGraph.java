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
    private static final int[][] DIRECTIONS = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1},
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
    };
    private static final int[][] CARDINALS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** A transition and its kinodynamic cost; parkour moves carry an additional penalty. */
    public record Move(BlockPos to, double cost, boolean parkour) {
    }

    public List<Move> neighbours(VoxelWorldCache cache, BlockPos from) {
        List<Move> result = new ArrayList<>(48);
        Set<BlockPos> seen = new HashSet<>();
        for (int[] direction : DIRECTIONS) {
            for (int dy = -MAX_DROP; dy <= MAX_RISE; dy++) {
                BlockPos to = from.offset(direction[0], dy, direction[1]);
                if (seen.add(to) && canMove(cache, from, to)) {
                    result.add(new Move(to, cost(from, to, false), false));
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
                return true;
            }
        }
        return false;
    }

    public double cost(BlockPos from, BlockPos to, boolean parkour) {
        double horizontal = Math.sqrt((to.getX() - from.getX()) * (double) (to.getX() - from.getX())
                + (to.getZ() - from.getZ()) * (double) (to.getZ() - from.getZ()));
        double vertical = Math.abs(to.getY() - from.getY());
        return horizontal + vertical * 1.5 + (parkour ? 2.0 : 0.0);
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
            if (!cache.isOpen(middle) || !cache.isOpen(middle.above())
                    || isStandable(cache, middle)) {
                continue;
            }
            for (int dy = -1; dy <= MAX_RISE; dy++) {
                BlockPos to = from.offset(direction[0] * PARKOUR_DISTANCE, dy,
                        direction[1] * PARKOUR_DISTANCE);
                if (seen.add(to) && canMove(cache, from, to) && isStandable(cache, to)) {
                    result.add(new Move(to, cost(from, to, true), true));
                }
            }
        }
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
        return dy >= 0 || columnClear(cache, from, to);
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
