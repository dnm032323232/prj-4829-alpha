package com.povrax.aicompanion.navigation.terrain;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

/** Strict, corner-safe diagonal edges for server-side terrain search. */
public final class DiagonalStepEvaluator {
    private static final int[][] SIGNS = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private DiagonalStepEvaluator() {
    }

    public record Edge(BlockPos from, BlockPos to, double cost) {
    }

    public static List<Edge> neighbors(TerrainContext.Access access, BlockPos from) {
        return neighbors(access, from, false);
    }

    public static List<Edge> neighbors(TerrainContext.Access access, BlockPos from, boolean sprint) {
        List<Edge> result = new ArrayList<>(12);
        for (int[] sign : SIGNS) {
            for (int dy = -1; dy <= 1; dy++) {
                Edge edge = evaluate(access, from, sign[0], sign[1], dy, sprint);
                if (edge != null) result.add(edge);
            }
        }
        return result;
    }

    public static Edge evaluate(TerrainContext.Access access, BlockPos from, int dx, int dz, int dy) {
        return evaluate(access, from, dx, dz, dy, false);
    }

    public static Edge evaluate(TerrainContext.Access access, BlockPos from, int dx, int dz, int dy,
                                boolean sprint) {
        if (Math.abs(dx) != 1 || Math.abs(dz) != 1 || Math.abs(dy) > 1) return null;
        BlockPos to = from.offset(dx, dy, dz).immutable();
        if (!TerrainContext.bodyClear(access, from) || !TerrainContext.bodyClear(access, to)) return null;
        if (!TerrainContext.canWalkOn(access, to.below()) || !shouldersClear(access, from, to, dx, dz)) {
            return null;
        }
        double avoidance = TerrainContext.avoidanceCost(access, to);
        if (avoidance >= TerrainContext.COST_INF) return null;
        double cost = (sprint ? TerrainContext.SPRINT_ONE_BLOCK_COST : TerrainContext.WALK_ONE_BLOCK_COST)
                * Math.sqrt(2.0) + avoidance;
        if (dy > 0) cost += TerrainContext.JUMP_ONE_BLOCK_COST;
        if (dy < 0) {
            cost += Math.max(TerrainContext.FALL_N_BLOCKS_COST[1], TerrainContext.CENTER_AFTER_FALL_COST);
        }
        return new Edge(from.immutable(), to, cost);
    }

    public static double cost(TerrainContext.Access access, BlockPos from, BlockPos to) {
        return cost(access, from, to, false);
    }

    public static double cost(TerrainContext.Access access, BlockPos from, BlockPos to, boolean sprint) {
        int dx = to.getX() - from.getX();
        int dy = to.getY() - from.getY();
        int dz = to.getZ() - from.getZ();
        if (Math.abs(dx) != 1 || Math.abs(dz) != 1 || Math.abs(dy) > 1) return TerrainContext.COST_INF;
        Edge edge = evaluate(access, from, dx, dz, dy, sprint);
        return edge == null ? TerrainContext.COST_INF : edge.cost();
    }

    public static boolean shouldersClear(TerrainContext.Access access, BlockPos from, BlockPos to,
                                         int dx, int dz) {
        if (Math.abs(dx) != 1 || Math.abs(dz) != 1) return false;
        BlockPos xShoulder = from.offset(dx, 0, 0);
        BlockPos zShoulder = from.offset(0, 0, dz);
        int[] heights = {from.getY(), to.getY()};
        for (int y : heights) {
            if (!columnClear(access, xShoulder, y) || !columnClear(access, zShoulder, y)) return false;
        }
        return true;
    }

    private static boolean columnClear(TerrainContext.Access access, BlockPos column, int y) {
        BlockPos feet = new BlockPos(column.getX(), y, column.getZ());
        return TerrainContext.bodyClear(access, feet);
    }
}
