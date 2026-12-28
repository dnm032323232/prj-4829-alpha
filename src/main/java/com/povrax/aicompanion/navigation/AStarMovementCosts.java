package com.povrax.aicompanion.navigation;
import net.minecraft.core.BlockPos;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
/** Movement rules and exact 20 TPS costs for the asynchronous local A* search. */
final class AStarMovementCosts {
    public static final double WALK_ONE_BLOCK = 20.0 / 4.317;
    public static final double SPRINT_ONE_BLOCK = 20.0 / 5.612;
    public static final double WALK_IN_WATER = 20.0 / 2.20;
    public static final double SWIM_SPRINT = 20.0 / 2.86;
    public static final double LADDER_UP = 20.0 / 2.35;
    public static final double LADDER_DOWN = 20.0 / 3.00;
    public static final double SNEAK_ONE_BLOCK = 20.0 / 1.30;
    public static final double WALK_OFF_EDGE = WALK_ONE_BLOCK * 0.8;
    public static final double JUMP_PENALTY = 2.0;
    public static final double JUMP_ONE_BLOCK = distanceToTicks(1.25) - distanceToTicks(0.25);
    private static final int MAX_DROP = 3;
    private static final int MAX_RISE = 1;
    private static final int SEGMENT_DISTANCE = 14;
    private static final int MIN_SEGMENT_DISTANCE = 12;
    private static final int MAX_SEGMENT_Y = 4;
    private static final int[][] DIRECTIONS = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
    };
    private static final int[][] CARDINALS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private AStarMovementCosts() {
    }
    /** Immutable world data captured on the server thread. */
    record Snapshot(Set<BlockPos> loaded, Set<BlockPos> solid, Set<BlockPos> hazards,
                    Set<BlockPos> water, Set<BlockPos> climbable, Set<BlockPos> magma) {
        Snapshot(Set<BlockPos> loaded, Set<BlockPos> solid, Set<BlockPos> hazards,
                 Set<BlockPos> water) {
            this(loaded, solid, hazards, water, Set.of(), Set.of());
        }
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
    private static boolean cornerClear(Snapshot snapshot, BlockPos from, int dx, int dz) {
        BlockPos xSide = from.offset(dx, 0, 0);
        BlockPos zSide = from.offset(0, 0, dz);
        return isPassable(snapshot, xSide) && isPassable(snapshot, xSide.above())
                && isPassable(snapshot, zSide) && isPassable(snapshot, zSide.above());
    }
    private static boolean columnClear(Snapshot snapshot, BlockPos from, BlockPos to) {
        for (int y = from.getY(); y > to.getY(); y--) {
            if (!isOpen(snapshot, new BlockPos(to.getX(), y, to.getZ()))) {
                return false;
            }
        }
        return true;
    }
    static boolean isNode(Snapshot snapshot, BlockPos pos) {
        if (!isOpen(snapshot, pos) || !isOpen(snapshot, pos.above())) {
            return false;
        }
        return isWater(snapshot, pos) || isWater(snapshot, pos.below())
                || isClimbable(snapshot, pos) || hasSupport(snapshot, pos);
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
    private static boolean isClimbable(Snapshot snapshot, BlockPos pos) {
        return snapshot.climbable().contains(pos) || snapshot.climbable().contains(pos.below());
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
    /** Exact fractional-tick costs; the local search keeps doubles end to end. */
    static double cost(BlockPos from, BlockPos to) {
        return cost(null, from, to, false);
    }
    static double cost(Snapshot snapshot, BlockPos from, BlockPos to) {
        return cost(snapshot, from, to, false);
    }
    static double cost(Snapshot snapshot, BlockPos from, BlockPos to, boolean sprint) {
        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        int dy = to.getY() - from.getY();
        boolean water = snapshot != null && (snapshot.water().contains(from)
                || snapshot.water().contains(to));
        boolean climbable = snapshot != null && (isClimbable(snapshot, from)
                || isClimbable(snapshot, to));
        boolean magma = snapshot != null && (snapshot.magma().contains(from)
                || snapshot.magma().contains(to));
        if (climbable && dy != 0) {
            return horizontal * (sprint ? SPRINT_ONE_BLOCK : WALK_ONE_BLOCK)
                    + Math.abs(dy) * (dy > 0 ? LADDER_UP : LADDER_DOWN);
        }
        if (water) {
            double base = sprint ? SWIM_SPRINT : WALK_IN_WATER;
            return (horizontal + Math.abs(dy)) * base;
        }
        if (magma) {
            return horizontal * SNEAK_ONE_BLOCK + verticalCost(dy);
        }
        if (dy > 0) {
            return horizontal * (sprint ? SPRINT_ONE_BLOCK : WALK_ONE_BLOCK)
                    + dy * JUMP_ONE_BLOCK + JUMP_PENALTY;
        }
        if (dy < 0) {
            return horizontal * WALK_OFF_EDGE + distanceToTicks(-dy);
        }
        return horizontal * (sprint ? SPRINT_ONE_BLOCK : WALK_ONE_BLOCK);
    }
    private static double verticalCost(int dy) {
        if (dy > 0) {
            return dy * JUMP_ONE_BLOCK + JUMP_PENALTY;
        }
        return dy < 0 ? distanceToTicks(-dy) : 0.0;
    }
    /** Exact 20 TPS vertical-drop integral, including its fractional final tick. */
    public static double distanceToTicks(double distance) {
        if (distance <= 0.0) {
            return 0.0;
        }
        double rem = distance;
        int ticks = 0;
        while (true) {
            double step = (Math.pow(0.98, ticks) - 1.0) * -3.92;
            if (rem <= step) {
                return ticks + (rem / step);
            }
            rem -= step;
            ticks++;
        }
    }
    static double heuristic(BlockPos pos, BlockPos goal) {
        double dx = Math.abs(pos.getX() - goal.getX());
        double dy = Math.abs(pos.getY() - goal.getY());
        double dz = Math.abs(pos.getZ() - goal.getZ());
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        double vertical = pos.getY() > goal.getY() ? distanceToTicks(dy) : dy * JUMP_ONE_BLOCK;
        return horizontal * WALK_ONE_BLOCK + vertical;
    }
}
