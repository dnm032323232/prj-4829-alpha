package com.povrax.aicompanion.navigation.terrain;

import com.povrax.aicompanion.navigation.terrain.DiagonalStepEvaluator.Edge;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

/** Cardinal traversal and gap-validated parkour edges for server-side terrain search. */
public final class StepAndParkourEvaluator {
    private static final int[][] CARDINAL = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private StepAndParkourEvaluator() {
    }

    public static List<Edge> neighbors(TerrainContext.Access access, BlockPos from) {
        return neighbors(access, from, false);
    }

    public static List<Edge> neighbors(TerrainContext.Access access, BlockPos from, boolean sprint) {
        List<Edge> result = new ArrayList<>(60);
        for (int[] direction : CARDINAL) {
            int dx = direction[0], dz = direction[1];
            for (int dy = -1; dy <= 1; dy++) add(result, traverse(access, from, dx, dz, dy, sprint));
            for (int dist = 2; dist <= 4; dist++) {
                for (int dy = 0; dy <= 1; dy++) {
                    add(result, parkour(access, from, dx, dz, dist, dy, sprint));
                }
            }
        }
        for (int ax = 1; ax <= 2; ax++) for (int az = 1; az <= 2; az++) {
            if (ax == 1 && az == 1) continue;
            for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) {
                for (int dy = 0; dy <= 1; dy++) {
                    add(result, diagonalLeap(access, from, ax * sx, az * sz, dy, sprint));
                }
            }
        }
        return result;
    }

    public static Edge traverse(TerrainContext.Access access, BlockPos from, int dx, int dz, int dy) {
        return traverse(access, from, dx, dz, dy, false);
    }

    public static Edge traverse(TerrainContext.Access access, BlockPos from, int dx, int dz, int dy,
                                boolean sprint) {
        if (Math.abs(dx) + Math.abs(dz) != 1 || Math.abs(dy) > 1) return null;
        BlockPos to = from.offset(dx, dy, dz).immutable();
        if (!canStand(access, from) || !canLand(access, to, dy > 0)
                || dy != 0 && !takeOffClear(access, from)) return null;
        return edge(access, from, to, sprint, false);
    }

    public static Edge parkour(TerrainContext.Access access, BlockPos from, int dx, int dz,
                               int dist, int dy) {
        return parkour(access, from, dx, dz, dist, dy, false);
    }

    public static Edge parkour(TerrainContext.Access access, BlockPos from, int dx, int dz,
                               int dist, int dy, boolean sprint) {
        if (Math.abs(dx) + Math.abs(dz) != 1 || dist < 2 || dist > 4 || dy < 0 || dy > 1) return null;
        BlockPos to = from.offset(dx * dist, dy, dz * dist).immutable();
        if (!canStand(access, from) || !canLand(access, to, true) || !takeOffClear(access, from)
                || !clearGap(access, from, to, false)) return null;
        return edge(access, from, to, sprint, true);
    }

    public static Edge diagonalLeap(TerrainContext.Access access, BlockPos from, int dx, int dz, int dy) {
        return diagonalLeap(access, from, dx, dz, dy, false);
    }

    public static Edge diagonalLeap(TerrainContext.Access access, BlockPos from, int dx, int dz,
                                    int dy, boolean sprint) {
        int ax = Math.abs(dx), az = Math.abs(dz);
        if (dx == 0 || dz == 0 || ax > 2 || az > 2 || Math.max(ax, az) < 2 || dy < 0 || dy > 1) {
            return null;
        }
        BlockPos to = from.offset(dx, dy, dz).immutable();
        if (!canStand(access, from) || !canLand(access, to, true) || !takeOffClear(access, from)
                || !clearGap(access, from, to, true)
                || !DiagonalStepEvaluator.shouldersClear(access, from, to,
                        Integer.signum(dx), Integer.signum(dz))
                || !landingShouldersClear(access, from, to, Integer.signum(dx), Integer.signum(dz))) {
            return null;
        }
        return edge(access, from, to, sprint, true);
    }

    private static boolean canStand(TerrainContext.Access access, BlockPos pos) {
        return TerrainContext.bodyClear(access, pos) && TerrainContext.canWalkOn(access, pos.below());
    }

    private static boolean canLand(TerrainContext.Access access, BlockPos pos, boolean jumping) {
        return TerrainContext.bodyClear(access, pos) && TerrainContext.canWalkOn(access, pos.below())
                && (!jumping || TerrainContext.bodyClear(access, pos.above(2)));
    }

    private static boolean takeOffClear(TerrainContext.Access access, BlockPos pos) {
        return TerrainContext.bodyClear(access, pos.above(2));
    }

    private static boolean clearGap(TerrainContext.Access access, BlockPos from, BlockPos to,
                                    boolean diagonal) {
        int dx = to.getX() - from.getX(), dz = to.getZ() - from.getZ();
        int steps = Math.max(Math.abs(dx), Math.abs(dz));
        int low = Math.min(from.getY(), to.getY()), high = Math.max(from.getY(), to.getY()) + 1;
        for (int i = 1; i < steps; i++) {
            int x = from.getX() + Integer.signum(dx)
                    * (int) Math.round(Math.abs(dx) * (double) i / steps);
            int z = from.getZ() + Integer.signum(dz)
                    * (int) Math.round(Math.abs(dz) * (double) i / steps);
            BlockPos column = new BlockPos(x, low, z);
            if (TerrainContext.canWalkOn(access, column.below()) || !clearColumn(access, column, low, high)) {
                return false;
            }
            if (diagonal) {
                int sx = Integer.signum(dx), sz = Integer.signum(dz);
                if (!clearColumn(access, column.offset(sx, 0, 0), low, high, to.below())
                        || !clearColumn(access, column.offset(0, 0, sz), low, high, to.below())) return false;
            }
        }
        return true;
    }

    private static boolean landingShouldersClear(TerrainContext.Access access, BlockPos from, BlockPos to,
                                                  int sx, int sz) {
        BlockPos xShoulder = to.offset(-sx, 0, 0);
        BlockPos zShoulder = to.offset(0, 0, -sz);
        int low = Math.min(from.getY(), to.getY()), high = Math.max(from.getY(), to.getY());
        for (int y = low; y <= high; y++) {
            if (!TerrainContext.bodyClear(access, new BlockPos(xShoulder.getX(), y, xShoulder.getZ()))
                    || !TerrainContext.bodyClear(access,
                            new BlockPos(zShoulder.getX(), y, zShoulder.getZ()))) return false;
        }
        return true;
    }

    private static boolean clearColumn(TerrainContext.Access access, BlockPos column, int low, int high) {
        return clearColumn(access, column, low, high, null);
    }

    private static boolean clearColumn(TerrainContext.Access access, BlockPos column, int low, int high,
                                       BlockPos allowedSupport) {
        for (int y = low; y <= high; y++) {
            BlockPos pos = new BlockPos(column.getX(), y, column.getZ());
            if ((allowedSupport == null || !pos.equals(allowedSupport))
                    && !TerrainContext.bodyClear(access, pos)) return false;
        }
        return true;
    }

    private static Edge edge(TerrainContext.Access access, BlockPos from, BlockPos to,
                             boolean sprint, boolean parkour) {
        double avoidance = TerrainContext.avoidanceCost(access, to);
        if (avoidance >= TerrainContext.COST_INF) return null;
        double distance = Math.hypot(to.getX() - from.getX(), to.getZ() - from.getZ());
        double unit = sprint || parkour && distance >= 4.0
                ? TerrainContext.SPRINT_ONE_BLOCK_COST : TerrainContext.WALK_ONE_BLOCK_COST;
        double cost = unit * distance + avoidance;
        int dy = to.getY() - from.getY();
        if (dy > 0) cost += TerrainContext.JUMP_ONE_BLOCK_COST;
        if (dy < 0) {
            int fall = Math.min(Math.abs(dy), TerrainContext.FALL_N_BLOCKS_COST.length - 1);
            cost += Math.max(TerrainContext.FALL_N_BLOCKS_COST[fall],
                    TerrainContext.CENTER_AFTER_FALL_COST);
        }
        return new Edge(from.immutable(), to.immutable(), cost);
    }

    private static void add(List<Edge> edges, Edge edge) {
        if (edge != null) edges.add(edge);
    }
}
