package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionDebugEvents;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Owns the water pathfinder snapshot and node progression independently of movement inputs. */
final class FollowWaterRoute {
    private final WaterAStarPathfinder pathfinder = new WaterAStarPathfinder();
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
        self.getBlackboard().aiAscentTarget = pathfinder.hasDirectLine() ? null : next();
        publishRemainingRoute(self, target.position());
        if (pathfinder.hasDirectLine()) return pathfinder.directTarget().subtract(self.position());
        BlockPos next = next();
        return WaterRouteSteering.direction(self, route, nodeIndex,
                next != null && isUnderwater(self.serverLevel(), next));
    }

    Vec3 escapeDirection(CompanionPlayer self, BlockPos goal) {
        long tick = self.serverLevel().getServer().getTickCount();
        boolean goalChanged = !goal.equals(escapeGoal);
        if (goalChanged || escapeRefreshTick == Long.MIN_VALUE
                || tick - escapeRefreshTick >= WaterAStarPathfinder.REFRESH_INTERVAL_TICKS) {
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
        self.getBlackboard().aiAscentTarget = pathfinder.hasDirectLine() ? null : next();
        publishRemainingRoute(self, goal.getCenter());
        if (pathfinder.hasDirectLine()) return pathfinder.directTarget().subtract(self.position());
        if (!pathfinder.isRouteReachable()) return Vec3.ZERO;
        BlockPos next = next();
        if (next == null) return escapeNodeDirection(self.position(), goal, null,
                isUnderwater(self.serverLevel(), goal));
        return WaterRouteSteering.direction(self, route, nodeIndex,
                isUnderwater(self.serverLevel(), next));
    }

    static List<BlockPos> remainingRoute(List<BlockPos> route, int nodeIndex) {
        int start = Math.max(0, Math.min(nodeIndex, route.size()));
        return route.subList(start, route.size());
    }

    private void publishRemainingRoute(CompanionPlayer self, Vec3 target) {
        Vec3 eye = self.getEyePosition();
        CompanionDebugEvents.emitFrame(new CompanionDebugEvents.Frame(
                self.getUUID(), self.getName().getString(), self.position(), self.getBoundingBox(),
                target, remainingRoute(route, nodeIndex), eye, eye.add(self.getLookAngle().scale(8.0))));
    }

    boolean escapeStalled(CompanionPlayer self) {
        return progress.shouldRefresh(self.position(), false,
                self.serverLevel().getServer().getTickCount());
    }

    BlockPos currentEscapeGoal() {
        return escapeGoal;
    }

    void rememberEscapeGoal(BlockPos goal) {
        if (goal == null) {
            escapeGoal = null;
            escapeRefreshTick = Long.MIN_VALUE;
            return;
        }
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

    boolean isEmpty() {
        return route.isEmpty();
    }

    Vec3 movementDirection(Vec3 selfPos, Vec3 targetPos, Vec3 direction, BlockPos next,
                           boolean deepTarget, boolean directTarget) {
        if (pathfinder.hasDirectLine()) return direction;
        return deepDiveDirection(selfPos, targetPos, direction, next, deepTarget, directTarget);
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
        boolean dryTarget = FollowShoreExitPolicy.isTargetOnDryLand(self.serverLevel(), target);
        return !self.getBlackboard().aiShoreExitActive
                && progress.shouldRefresh(self.position(), dryTarget, target.getAbilities().flying && dryTarget,
                self.serverLevel().getServer().getTickCount());
    }

    static boolean isUnderwater(ServerLevel level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    static Vec3 nodeCenter(BlockPos pos, boolean underwater) {
        return nodeCenter(pos, underwater, false);
    }

    static Vec3 nodeCenter(BlockPos pos, boolean underwater, boolean ceilingBlocked) {
        if (!underwater) return pos.getBottomCenter();
        return FollowWaterCentering.swimmerCenter(pos, ceilingBlocked);
    }

    static Vec3 nodeCenter(ServerLevel level, BlockPos pos, boolean underwater) {
        boolean ceilingBlocked = underwater && FollowWaterCentering.hasSolidCeiling(level, pos);
        return nodeCenter(pos, underwater, ceilingBlocked);
    }

    static double nodeApproachDistance(boolean underwater) {
        return underwater ? FollowRouteState.UNDERWATER_NODE_APPROACH_DISTANCE
                : FollowModule.NODE_APPROACH_DISTANCE;
    }

    /** A deep dive follows the selected node/lookahead direction; direct target movement is the fallback. */
    static Vec3 deepDiveDirection(Vec3 selfPos, Vec3 targetPos, Vec3 direction, BlockPos next,
                                  boolean deepTarget, boolean directTarget) {
        if (directTarget || next == null) return targetPos.subtract(selfPos);
        if (deepTarget && direction.lengthSqr() <= 1.0E-6) return Vec3.ZERO;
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
            Vec3 currentCenter = nodeCenter(level, current, underwater);
            Vec3 toCurrent = currentCenter.subtract(self.position());
            BlockPos next = nodeIndex + 1 < route.size() ? route.get(nodeIndex + 1) : null;
            boolean nextUnderwater = next != null && isUnderwater(level, next);
            Vec3 nextCenter = next == null ? null : nodeCenter(level, next, nextUnderwater);
            Vec3 toNext = nextCenter == null ? Vec3.ZERO : nextCenter.subtract(self.position());
            double distance = underwater ? toCurrent.length() : FollowRouteState.nodeDistance(toCurrent);
            double approach = nodeApproachDistance(underwater);
            if (!FollowRouteState.shouldAdvanceNode(nodeIndex, route.size(), toCurrent, toNext,
                    previousNodeDistance, approach, underwater)) {
                previousNodeDistance = distance;
                return;
            }
            if (next != null && shouldHoldForCenteredApproach(self.position(), currentCenter, underwater,
                    FollowSteering.clearLine(self, nextCenter))) {
                previousNodeDistance = distance;
                return;
            }
            nodeIndex++;
            previousNodeDistance = -1.0;
        }
    }

    static boolean shouldHoldForCenteredApproach(Vec3 selfPos, Vec3 currentCenter, boolean underwater,
                                                 boolean nextLineClear) {
        return underwater && !nextLineClear
                && selfPos.distanceTo(currentCenter) > FollowRouteState.UNDERWATER_CENTERED_APPROACH_DISTANCE;
    }
}
