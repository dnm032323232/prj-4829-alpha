package com.povrax.aicompanion.navigation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
/** Bounded coarse surface scout and hysteretic macro waypoint selector. */
public final class MacroHorizonPlanner {
    public static final double NEAR_DISTANCE = 18.0;
    public static final double MAX_DISTANCE = FollowRangePolicy.MAX_RANGE;
    public static final int GRID_STRIDE = 4;
    public static final int MAX_COARSE_NODES = 256;
    public static final double WAYPOINT_DISTANCE = FollowRangePolicy.MIN_WAYPOINT_DISTANCE;
    public static final double MIN_WAYPOINT_DISTANCE = FollowRangePolicy.MIN_WAYPOINT_DISTANCE, MAX_WAYPOINT_DISTANCE = FollowRangePolicy.MAX_WAYPOINT_DISTANCE;
    public static final double HOLD_DISTANCE = 3.5;
    public static final int HOLD_TICKS = 40;
    static final int INVALID_Y = Integer.MIN_VALUE;
    private static final double LOCK_ANGLE_COS = Math.cos(Math.toRadians(45.0));

    /** Returns a safe feet Y, or INVALID_Y for a void, wall, water, or lava column. */
    public interface Access {
        int surfaceY(BlockPos column, int previousY);
    }

    private BlockPos lockedGoal;
    private long lockStarted = Long.MIN_VALUE;
    private List<BlockPos> macroLine = List.of();

    /** Selects a direct near goal or a locked far macro waypoint. */
    public BlockPos update(BlockPos start, BlockPos target, long tick, Access access) {
        double distance = horizontalDistance(start, target);
        if (distance <= NEAR_DISTANCE || !FollowRangePolicy.withinRange(distance)) {
            reset();
            return distance <= NEAR_DISTANCE ? target : start;
        }
        if (lockedGoal != null && (!isForward(start, target, lockedGoal, false)
                || !shouldHold(start, lockedGoal, lockStarted, tick))) {
            lockedGoal = null; lockStarted = Long.MIN_VALUE;
        }
        if (lockedGoal != null) return lockedGoal;
        if (access == null || access.surfaceY(start, start.getY()) == INVALID_Y
                || access.surfaceY(target, target.getY()) == INVALID_Y) { reset(); return start; }
        List<BlockPos> line = scout(start, target, access);
        BlockPos waypoint = chooseWaypoint(start, target, line, access);
        lockedGoal = waypoint;
        lockStarted = tick;
        macroLine = line;
        return waypoint;
    }

    public void reset() {
        lockedGoal = null;
        lockStarted = Long.MIN_VALUE;
        macroLine = List.of();
    }

    public List<BlockPos> macroLine() {
        return macroLine;
    }

    static boolean shouldHold(BlockPos start, BlockPos goal, long lockStarted, long tick) {
        long elapsed = tick - lockStarted;
        return elapsed >= 0 && elapsed < HOLD_TICKS
                && distanceSquared(start, goal) > HOLD_DISTANCE * HOLD_DISTANCE;
    }

    private List<BlockPos> scout(BlockPos start, BlockPos target, Access access) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Map<BlockPos, BlockPos> parents = new HashMap<>();
        Set<BlockPos> visited = new HashSet<>();
        queue.add(start);
        visited.add(start);
        BlockPos best = start;
        while (!queue.isEmpty() && visited.size() <= MAX_COARSE_NODES) {
            BlockPos current = queue.remove();
            if (horizontalDistance(current, target) < horizontalDistance(best, target)) best = current;
            BlockPos goal = targetSurface(current, target, access);
            if (goal != null && !visited.contains(goal)) {
                parents.put(goal, current);
                return rebuild(parents, goal);
            }
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0 || visited.size() >= MAX_COARSE_NODES) continue;
                BlockPos next = current.offset(dx * GRID_STRIDE, 0, dz * GRID_STRIDE);
                if (visited.contains(next)) continue;
                int y = access.surfaceY(next, current.getY());
                if (y == INVALID_Y || !FollowRangePolicy.validHeightStep(current.getY(), y)) continue;
                BlockPos surface = new BlockPos(next.getX(), y, next.getZ());
                if (visited.contains(surface)) continue;
                visited.add(surface);
                parents.put(surface, current);
                queue.add(surface);
                if (horizontalDistance(surface, target) < horizontalDistance(best, target)) best = surface;
            }
        }
        return rebuild(parents, best);
    }

    private static BlockPos targetSurface(BlockPos current, BlockPos target, Access access) {
        if (horizontalDistance(current, target) > GRID_STRIDE * 1.5) return null;
        int y = access.surfaceY(target, current.getY());
        if (y == INVALID_Y || !FollowRangePolicy.validHeightStep(current.getY(), y)) return null;
        return new BlockPos(target.getX(), y, target.getZ());
    }

    private static List<BlockPos> rebuild(Map<BlockPos, BlockPos> parents, BlockPos end) {
        List<BlockPos> reverse = new ArrayList<>();
        BlockPos cursor = end;
        while (cursor != null) {
            reverse.add(cursor);
            cursor = parents.get(cursor);
        }
        Collections.reverse(reverse);
        return List.copyOf(reverse);
    }

    private static BlockPos chooseWaypoint(BlockPos start, BlockPos target, List<BlockPos> line,
                                           Access access) {
        for (int index = 1; index < line.size(); index++) {
            BlockPos node = line.get(index);
            if (isForwardWaypoint(start, target, node)) return node;
        }
        return fallbackWaypoint(start, target, access);
    }

    private static BlockPos fallbackWaypoint(BlockPos start, BlockPos target, Access access) {
        double dx = target.getX() - (double) start.getX();
        double dy = target.getY() - (double) start.getY();
        double dz = target.getZ() - (double) start.getZ();
        double distance = Math.hypot(dx, dz);
        if (distance <= 1.0E-6) return target;
        for (double horizon : new double[]{MIN_WAYPOINT_DISTANCE, (MIN_WAYPOINT_DISTANCE + MAX_WAYPOINT_DISTANCE) / 2.0, MAX_WAYPOINT_DISTANCE}) {
            double scale = Math.min(1.0, horizon / distance);
            BlockPos candidate = start.offset((int) Math.round(dx * scale),
                    (int) Math.round(dy * scale), (int) Math.round(dz * scale));
            int y = access.surfaceY(candidate, start.getY());
            if (y == INVALID_Y || !FollowRangePolicy.validHeightStep(start.getY(), y)) continue;
            BlockPos resolved = new BlockPos(candidate.getX(), y, candidate.getZ());
            if (isForwardWaypoint(start, target, resolved)) return resolved;
        }
        return start;
    }

    public static boolean isForwardWaypoint(BlockPos start, BlockPos target, BlockPos candidate) {
        return isForward(start, target, candidate, true);
    }

    private static boolean isForward(BlockPos start, BlockPos target, BlockPos candidate, boolean bounded) {
        if (start == null || target == null || candidate == null || candidate.equals(start)) return false;
        double horizontal = horizontalDistance(start, candidate);
        if (!FollowRangePolicy.validHeightStep(start.getY(), candidate.getY())) return false;
        if (bounded && !FollowRangePolicy.isWaypointDistance(horizontal)) return false;
        double targetHorizontal = horizontalDistance(start, target);
        if (horizontal <= 1.0E-6 || targetHorizontal <= 1.0E-6) return false;
        double forward = (candidate.getX() - (double) start.getX()) * (target.getX() - (double) start.getX())
                + (candidate.getZ() - (double) start.getZ()) * (target.getZ() - (double) start.getZ());
        if (forward + 1.0E-9 < horizontal * targetHorizontal * LOCK_ANGLE_COS) return false;
        return horizontalDistance(candidate, target) < horizontalDistance(start, target)
                && distanceSquared(candidate, target) < distanceSquared(start, target);
    }

    /** Selects the frontier node nearest the requested local goal. */
    public static BlockPos bestSoFar(List<BlockPos> nodes, BlockPos goal) {
        if (nodes == null || goal == null) return null;
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos node : nodes) {
            if (node == null) continue;
            double dx = node.getX() - (double) goal.getX();
            double dy = node.getY() - (double) goal.getY();
            double dz = node.getZ() - (double) goal.getZ();
            double distance = dx * dx + dy * dy + dz * dz;
            if (distance < bestDistance) {
                best = node;
                bestDistance = distance;
            }
        }
        return best;
    }

    public static List<BlockPos> bestSoFarRoute(List<BlockPos> nodes, BlockPos goal) {
        BlockPos best = bestSoFar(nodes, goal);
        if (best == null) return List.of();
        List<BlockPos> route = new ArrayList<>();
        for (BlockPos node : nodes) {
            route.add(node);
            if (node.equals(best)) return List.copyOf(route);
        }
        return List.of(best);
    }

    public static double horizontalDistance(BlockPos first, BlockPos second) {
        return Math.hypot(second.getX() - (double) first.getX(), second.getZ() - (double) first.getZ());
    }

    static double distanceSquared(BlockPos first, BlockPos second) {
        double dx = second.getX() - (double) first.getX();
        double dy = second.getY() - (double) first.getY();
        double dz = second.getZ() - (double) first.getZ();
        return dx * dx + dy * dy + dz * dz;
    }

    /** Live-server adapter; the scout never adds an entity to the level. */
    public static Access access(ServerLevel level) {
        return new Access() {
            @Override public int surfaceY(BlockPos column, int previousY) {
                return MacroHorizonPlanner.surfaceY(level, column, previousY);
            }
        };
    }

    private static int surfaceY(ServerLevel level, BlockPos column, int previousY) {
        for (int offset : FollowRangePolicy.surfaceScanOffsets()) { int y = previousY + offset;
            BlockPos feet = new BlockPos(column.getX(), y, column.getZ());
            if (safeFeet(level, feet) && solidSupport(level, feet.below())) return y; }
        return INVALID_Y;
    }

    private static boolean safeFeet(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.isLoaded(pos.above()) && clear(level, pos)
                && clear(level, pos.above()) && !hazardous(level, pos);
    }

    private static boolean clear(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && !level.getFluidState(pos).is(FluidTags.WATER);
    }

    private static boolean solidSupport(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static boolean hazardous(ServerLevel level, BlockPos column) {
        for (BlockPos pos : new BlockPos[]{column, column.below(), column.above()}) {
            if (!level.isLoaded(pos)) return true;
            BlockState state = level.getBlockState(pos);
            if (state.is(Blocks.LAVA) || state.is(Blocks.FIRE) || state.is(Blocks.MAGMA_BLOCK)
                    || state.is(Blocks.CACTUS) || level.getFluidState(pos).is(FluidTags.WATER)) return true;
        }
        return false;
    }
}
