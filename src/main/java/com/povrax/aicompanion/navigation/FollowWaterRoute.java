package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Owns the water pathfinder snapshot and node progression independently of movement inputs. */
final class FollowWaterRoute {
    private final VanillaPathfinder pathfinder = new VanillaPathfinder(true);
    private final FollowWaterRouteProgress progress = new FollowWaterRouteProgress();
    private List<BlockPos> route = List.of();
    private int nodeIndex;
    private double previousNodeDistance = -1.0;
    private BlockPos escapeGoal;
    private long escapeRefreshTick = Long.MIN_VALUE;

    Vec3 direction(CompanionPlayer self, ServerPlayer target, BlockPos goal) {
        List<BlockPos> updated = pathfinder.update(self, target, goal);
        if (!updated.equals(route)) {
            route = updated;
            nodeIndex = 0;
            previousNodeDistance = -1.0;
        }
        advanceNode(self);
        BlockPos next = next();
        return FollowWaterController.routeDirection(route, nodeIndex, self.position(),
                next != null && isUnderwater(self.serverLevel(), next));
    }

    Vec3 escapeDirection(CompanionPlayer self, BlockPos goal) {
        long tick = self.serverLevel().getServer().getTickCount();
        boolean goalChanged = !goal.equals(escapeGoal);
        if (goalChanged || escapeRefreshTick == Long.MIN_VALUE
                || tick - escapeRefreshTick >= VanillaPathfinder.REFRESH_INTERVAL_TICKS) {
            List<BlockPos> updated = pathfinder.calculate(self, goal);
            if (goalChanged || !updated.equals(route)) {
                route = updated;
                nodeIndex = 0;
                previousNodeDistance = -1.0;
            }
            escapeGoal = goal.immutable();
            escapeRefreshTick = tick;
        }
        advanceNode(self);
        BlockPos next = next();
        return escapeNodeDirection(self.position(), goal, next,
                next != null && isUnderwater(self.serverLevel(), next));
    }

    boolean escapeStalled(CompanionPlayer self) {
        return progress.shouldRefresh(self.position(), false,
                self.serverLevel().getServer().getTickCount());
    }

    BlockPos currentEscapeGoal() {
        return escapeGoal;
    }

    void rememberEscapeGoal(BlockPos goal) {
        if (goal.equals(escapeGoal)) return;
        escapeGoal = goal.immutable();
        escapeRefreshTick = Long.MIN_VALUE;
    }

    static Vec3 escapeNodeDirection(Vec3 selfPos, BlockPos goal, BlockPos next, boolean underwater) {
        if (next == null) return goal.getCenter().subtract(selfPos);
        return FollowWaterController.routeDirection(List.of(next), 0, selfPos, underwater);
    }

    BlockPos next() {
        return nodeIndex < route.size() ? route.get(nodeIndex) : null;
    }

    boolean needsDirectTarget(boolean moving, double distance, double followDistance) {
        return shouldDirectTarget(route.isEmpty(), pathfinder.isRouteReachable(), moving,
                nodeIndex >= route.size(), distance, followDistance);
    }

    static boolean shouldDirectTarget(boolean empty, boolean reachable, boolean moving, boolean finished,
                                      double distance, double followDistance) {
        return distance > followDistance && (empty || !reachable || !moving || finished);
    }

    boolean shouldRefresh(CompanionPlayer self, ServerPlayer target) {
        return progress.shouldRefresh(self.position(), !target.isInWater(),
                self.serverLevel().getServer().getTickCount());
    }

    static boolean isUnderwater(ServerLevel level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    static Vec3 nodeCenter(BlockPos pos, boolean underwater) {
        return underwater ? pos.getCenter() : pos.getBottomCenter();
    }

    static double nodeApproachDistance(boolean underwater) {
        return underwater ? FollowRouteState.UNDERWATER_NODE_APPROACH_DISTANCE
                : FollowModule.NODE_APPROACH_DISTANCE;
    }

    /** A deep dive follows a valid A* direction; direct target movement is only the fallback. */
    static Vec3 deepDiveDirection(Vec3 selfPos, Vec3 targetPos, Vec3 direction, BlockPos next,
                                  boolean deepTarget, boolean directTarget) {
        if (directTarget || next == null) return targetPos.subtract(selfPos);
        if (deepTarget && direction.lengthSqr() > 1.0E-6) return next.getCenter().subtract(selfPos);
        return direction;
    }

    static boolean shouldClearOnLand(boolean inWater) {
        return !inWater;
    }

    void reset() {
        pathfinder.cancel();
        route = List.of();
        nodeIndex = 0;
        previousNodeDistance = -1.0;
        progress.reset();
        escapeGoal = null;
        escapeRefreshTick = Long.MIN_VALUE;
    }

    private void advanceNode(CompanionPlayer self) {
        ServerLevel level = self.serverLevel();
        while (nodeIndex < route.size()) {
            BlockPos current = route.get(nodeIndex);
            boolean underwater = isUnderwater(level, current);
            Vec3 toCurrent = nodeCenter(current, underwater).subtract(self.position());
            Vec3 toNext = Vec3.ZERO;
            if (nodeIndex + 1 < route.size()) {
                BlockPos next = route.get(nodeIndex + 1);
                toNext = nodeCenter(next, isUnderwater(level, next)).subtract(self.position());
            }
            double distance = underwater ? toCurrent.length() : FollowRouteState.nodeDistance(toCurrent);
            double approach = nodeApproachDistance(underwater);
            if (!FollowRouteState.shouldAdvanceNode(nodeIndex, route.size(), toCurrent, toNext,
                    previousNodeDistance, approach, underwater)) {
                previousNodeDistance = distance;
                return;
            }
            nodeIndex++;
            previousNodeDistance = -1.0;
        }
    }
}
