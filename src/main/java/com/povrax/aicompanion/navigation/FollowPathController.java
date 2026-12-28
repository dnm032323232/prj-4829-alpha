package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionDebugEvents;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Owns the immutable path snapshot and steering state used by the follow module. */
public final class FollowPathController {
    private static final int CACHE_REFRESH_TICKS = 20;
    public static final int CACHE_VERTICAL_RADIUS = 12;
    private final ThetaStarPathfinder pathfinder = new ThetaStarPathfinder();
    private final PurePursuitSteering steering = new PurePursuitSteering();
    private final SwarmFlowField swarm = new SwarmFlowField();
    private final CompanionPathExecutor executor = new CompanionPathExecutor();
    private VoxelWorldCache cache;
    private SwarmFlowField.FlowField flow;
    private int cacheCooldown;
    private int flowCooldown;
    private int debugTick;
    private boolean pathActive;
    private boolean executorActive;
    private long acceptedSerial = -1;
    private List<BlockPos> debugPath = List.of();

    /** Update the asynchronous route and return the current horizontal steering direction. */
    public Vec3 update(CompanionPlayer self, ServerPlayer target) {
        refreshCache(self);
        long tick = self.serverLevel().getServer().getTickCount();
        pathfinder.poll();
        acceptCompletedPath(self, target);
        if (executor.needsNewPath(self, target)
                && (pathfinder.completedSerial() == acceptedSerial || pathfinder.currentPath().isEmpty())) {
            pathfinder.update(cache, self.blockPosition(), target.blockPosition(), tick, true);
        }
        acceptCompletedPath(self, target);
        debugPath = executor.hasRoute() ? executor.path() : pathfinder.currentPath();
        executorActive = executor.hasPath();
        pathActive = executorActive;
        if (executorActive) {
            Vec3 direction = executor.execute(self, target);
            publishDebug(self, target);
            return direction;
        }
        Vec3 direction = Vec3.ZERO;
        if (!executor.hasRoute()) {
            direction = steering.steer(self.position(), pathfinder.currentPath(), this::whiskerBlocked);
            if (direction.horizontalDistanceSqr() < 1.0E-6 && flowCooldown-- <= 0) {
                flow = swarm.build(cache, target.blockPosition());
                flowCooldown = CACHE_REFRESH_TICKS;
            }
            if (direction.horizontalDistanceSqr() < 1.0E-6 && flow != null) {
                direction = flow.direction(self.blockPosition());
            }
        }
        publishDebug(self, target);
        return direction;
    }

    private void acceptCompletedPath(CompanionPlayer self, ServerPlayer target) {
        long serial = pathfinder.completedSerial();
        if (serial < 0 || serial != pathfinder.requestSerial() || serial == acceptedSerial
                || pathfinder.isPending()) {
            return;
        }
        if (!executor.needsNewPath(self, target)) {
            acceptedSerial = serial;
            return;
        }
        List<BlockPos> path = pathfinder.currentPath();
        BlockPos requestedTarget = pathfinder.requestedTarget();
        BlockPos requestedGoal = pathfinder.requestedGoal();
        if (requestedTarget == null || requestedGoal == null || path.isEmpty()
                || !target.blockPosition().equals(requestedTarget)
                || !path.get(path.size() - 1).equals(requestedGoal)) {
            acceptedSerial = serial;
            return;
        }
        if (executor.setPath(self, path, target)) {
            acceptedSerial = serial;
            steering.reset();
            flow = null;
            flowCooldown = 0;
        }
    }

    public boolean hasRoute() {
        return executor.hasRoute() || !debugPath.isEmpty();
    }

    public boolean ownsRoute() {
        return executor.hasRoute();
    }

    public boolean isExecuting() {
        return executorActive;
    }

    public boolean isSearching() {
        return pathfinder.isPending();
    }

    /** Return the node after the closest active route node, if one remains. */
    public BlockPos nextPathNode(Vec3 position) {
        if (debugPath.size() < 2) {
            return null;
        }
        int nearest = 0;
        double nearestDistance = Double.MAX_VALUE;
        for (int i = 0; i < debugPath.size(); i++) {
            double distance = position.distanceToSqr(debugPath.get(i).getBottomCenter());
            if (distance < nearestDistance) {
                nearest = i;
                nearestDistance = distance;
            }
        }
        return nearest + 1 < debugPath.size() ? debugPath.get(nearest + 1) : null;
    }

    public void cancel(CompanionPlayer self) {
        if (!executor.cancel(self)) {
            executorActive = executor.hasPath();
            pathActive = executorActive;
            return;
        }
        pathfinder.cancel();
        steering.reset();
        acceptedSerial = -1;
        executorActive = false;
        pathActive = false;
        flow = null;
        debugPath = List.of();
        cache = null;
        cacheCooldown = 0;
        flowCooldown = 0;
    }

    private void refreshCache(CompanionPlayer self) {
        if (cacheCooldown-- <= 0 || cache == null) {
            cache = VoxelWorldCache.capture(self.serverLevel(), self.blockPosition(),
                    ThetaStarSearch.SEARCH_RADIUS, CACHE_VERTICAL_RADIUS, ThetaStarSearch.SEARCH_RADIUS);
            cacheCooldown = CACHE_REFRESH_TICKS;
            flow = null;
            flowCooldown = 0;
        }
    }

    private void publishDebug(CompanionPlayer self, ServerPlayer target) {
        Vec3 eye = self.getEyePosition();
        CompanionDebugEvents.emitFrame(new CompanionDebugEvents.Frame(
                self.getUUID(), self.getName().getString(), self.position(), self.getBoundingBox(),
                target.position(), debugPath, eye, eye.add(self.getLookAngle().scale(8.0))));
        if (debugTick++ % 20 == 0) {
            CompanionDebugEvents.log("FollowModule", "route=" + debugPath.size()
                    + " pathActive=" + pathActive);
        }
    }

    private boolean whiskerBlocked(Vec3 origin, Vec3 direction, double distance) {
        if (cache == null) {
            return true;
        }
        BlockPos pos = BlockPos.containing(origin.add(direction.scale(distance)));
        return !cache.isOpen(pos) || !cache.isOpen(pos.above());
    }
}
