package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/** A ground-free, three-dimensional A* over water voxels. */
final class WaterAStarPathfinder {
    static final int REFRESH_INTERVAL_TICKS = 15;
    static final int MAX_VISITED_NODES = 1200;
    private static final List<BlockPos> EMPTY = List.of();
    private static final double TARGET_MOVE_THRESHOLD = 2.5;
    private static final int SNAP_RADIUS = 2;
    private List<BlockPos> route = EMPTY;
    private boolean routeReachable;
    private boolean directLine;
    private Vec3 directTarget;
    private BlockPos lastGoal;
    private Vec3 lastTargetPosition;
    private long lastRefreshTick = Long.MIN_VALUE;
    private ServerLevel routeLevel;

    List<BlockPos> update(CompanionPlayer self, ServerPlayer target, BlockPos goal) {
        if (target == null) {
            cancel();
            return route;
        }
        ServerLevel level = self.serverLevel();
        if (routeLevel != level) {
            routeLevel = level;
            lastGoal = null;
            lastTargetPosition = null;
            lastRefreshTick = Long.MIN_VALUE;
        }
        boolean flyingTarget = target.getAbilities().flying && FollowShoreExitPolicy.isTargetOnDryLand(level, target);
        boolean targetUnderwater = FollowShoreExitPolicy.isTargetUnderwater(level, target);
        if (flyingTarget && goal == null) {
            route = EMPTY;
            routeReachable = false;
            directLine = false;
            directTarget = null;
            lastGoal = null;
            lastTargetPosition = null;
            lastRefreshTick = Long.MIN_VALUE;
            return route;
        }
        Vec3 targetPosition = flyingTarget ? goal.getCenter() : targetUnderwater ? target.getEyePosition() : target.position();
        BlockPos requestedGoal = goal != null ? goal : BlockPos.containing(targetPosition);
        long tick = level.getServer().getTickCount();
        boolean recalculate = shouldRecalculate(directLine, flyingTarget,
                shouldRefresh(lastTargetPosition, targetPosition, lastRefreshTick, tick), !requestedGoal.equals(lastGoal));
        if (shouldRefresh(self.getBlackboard().aiShoreExitActive, recalculate)) {
            route = calculate(self, requestedGoal, targetPosition, !targetUnderwater && !flyingTarget);
            lastGoal = requestedGoal.immutable();
            lastTargetPosition = targetPosition;
            lastRefreshTick = tick;
        }
        return route;
    }

    static boolean shouldRecalculate(boolean directLine, boolean flyingTarget, boolean refresh, boolean goalChanged) {
        return directLine && !flyingTarget || refresh || goalChanged;
    }

    static boolean shouldRefresh(boolean shoreExitActive, boolean refresh) {
        return !shoreExitActive && refresh;
    }

    static boolean shouldSnapAirLine(boolean allowAirLine, boolean goalWater) {
        return allowAirLine || !goalWater;
    }

    List<BlockPos> calculate(CompanionPlayer self, BlockPos goal) {
        return calculate(self, goal, goal.getCenter(), false);
    }

    private List<BlockPos> calculate(CompanionPlayer self, BlockPos goal, Vec3 targetPosition,
                                     boolean allowAirLine) {
        WaterVoxelGraph.Access access = new WaterVoxelGraph.ServerAccess(self);
        directLine = false;
        directTarget = null;
        routeReachable = false;
        boolean direct = allowAirLine ? access.directLine(self.getEyePosition(), targetPosition)
                : access.clearLine(self.getEyePosition(), targetPosition);
        if (direct) {
            directLine = true;
            directTarget = targetPosition;
            routeReachable = true;
            route = EMPTY;
            return route;
        }
        BlockPos start = nearestNode(access, self.blockPosition(), self.position(), SNAP_RADIUS,
                self.blockPosition().getCenter(), true);
        boolean snapAirLine = shouldSnapAirLine(allowAirLine, access.waterAt(goal));
        Vec3 endLineFrom = snapAirLine ? targetPosition : goal.getCenter();
        BlockPos end = nearestNode(access, goal, targetPosition, SNAP_RADIUS, endLineFrom, snapAirLine);
        if (start == null || end == null) {
            route = EMPTY;
            return route;
        }
        route = findPath(access, start, end);
        routeReachable = !route.isEmpty();
        return route;
    }

    static List<BlockPos> findPath(WaterVoxelGraph.Access access, BlockPos start, BlockPos goal) {
        if (!WaterVoxelGraph.isNode(access, start) || !WaterVoxelGraph.isNode(access, goal)) return EMPTY;
        if (start.equals(goal)) return List.of(start.immutable());
        Map<BlockPos, Double> costs = new HashMap<>();
        Map<BlockPos, BlockPos> parents = new HashMap<>();
        Set<BlockPos> closed = new HashSet<>();
        PriorityQueue<QueueEntry> open = new PriorityQueue<>(
                Comparator.comparingDouble((QueueEntry entry) -> entry.f));
        costs.put(start, 0.0);
        open.add(new QueueEntry(start, heuristic(start, goal), 0.0));
        int visited = 0;
        while (!open.isEmpty() && visited < MAX_VISITED_NODES) {
            QueueEntry current = open.poll();
            if (!closed.add(current.pos)) continue;
            visited++;
            if (current.pos.equals(goal)) return reconstruct(parents, start, goal);
            for (WaterVoxelGraph.Edge edge : WaterVoxelGraph.neighbors(access, current.pos)) {
                BlockPos next = edge.to();
                if (closed.contains(next)) continue;
                double tentative = current.g + edge.cost();
                if (tentative >= costs.getOrDefault(next, Double.POSITIVE_INFINITY)) continue;
                costs.put(next, tentative);
                parents.put(next, current.pos);
                open.add(new QueueEntry(next, tentative + heuristic(next, goal), tentative));
            }
        }
        return EMPTY;
    }

    static BlockPos nearestNode(WaterVoxelGraph.Access access, BlockPos origin, Vec3 reference, int radius) {
        return nearestNode(access, origin, reference, radius, null, false);
    }

    private static BlockPos nearestNode(WaterVoxelGraph.Access access, BlockPos origin, Vec3 reference, int radius,
                                        Vec3 lineFrom, boolean allowAirLine) {
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-radius, -radius, -radius),
                origin.offset(radius, radius, radius))) {
            if (!WaterVoxelGraph.isNode(access, pos)) continue;
            if (lineFrom != null) {
                Vec3 center = pos.getCenter();
                boolean line = allowAirLine ? access.directLine(lineFrom, center) : access.clearLine(lineFrom, center);
                if (!line) continue;
            }
            double distance = reference.distanceToSqr(pos.getCenter());
            if (distance < bestDistance) {
                bestDistance = distance;
                best = pos.immutable();
            }
        }
        return best;
    }

    static boolean clearLine(WaterVoxelGraph.Access access, Vec3 from, Vec3 to) {
        return access.clearLine(from, to);
    }

    private static List<BlockPos> reconstruct(Map<BlockPos, BlockPos> parents, BlockPos start, BlockPos goal) {
        List<BlockPos> nodes = new ArrayList<>();
        BlockPos cursor = goal;
        while (cursor != null) {
            nodes.add(cursor.immutable());
            if (cursor.equals(start)) break;
            cursor = parents.get(cursor);
        }
        if (nodes.isEmpty() || !nodes.get(nodes.size() - 1).equals(start)) return EMPTY;
        Collections.reverse(nodes);
        return List.copyOf(nodes);
    }

    private static double heuristic(BlockPos from, BlockPos to) {
        double dx = from.getX() - to.getX();
        double dy = from.getY() - to.getY();
        double dz = from.getZ() - to.getZ();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static boolean shouldRefresh(Vec3 previous, Vec3 current, long previousTick, long tick) {
        return previous == null || tick - previousTick >= REFRESH_INTERVAL_TICKS
                || previous.distanceToSqr(current) > TARGET_MOVE_THRESHOLD * TARGET_MOVE_THRESHOLD;
    }

    boolean isRouteReachable() {
        return routeReachable;
    }

    boolean hasDirectLine() {
        return directLine;
    }

    Vec3 directTarget() {
        return directTarget;
    }

    void cancel() {
        route = EMPTY;
        routeReachable = false;
        directLine = false;
        directTarget = null;
        lastGoal = null;
        lastTargetPosition = null;
        lastRefreshTick = Long.MIN_VALUE;
        routeLevel = null;
    }

    private record QueueEntry(BlockPos pos, double f, double g) {
    }
}
