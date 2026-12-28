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
    private VoxelWorldCache cache;
    private SwarmFlowField.FlowField flow;
    private int cacheCooldown;
    private int flowCooldown;
    private int debugTick;
    private boolean pathActive;
    private List<BlockPos> debugPath = List.of();

    /** Update the asynchronous route and return the current horizontal steering direction. */
    public Vec3 update(CompanionPlayer self, ServerPlayer target) {
        refreshCache(self);
        long tick = self.serverLevel().getServer().getTickCount();
        List<BlockPos> path = pathfinder.update(cache, self.blockPosition(), target.blockPosition(), tick);
        debugPath = path;
        pathActive = true;
        Vec3 direction = steering.steer(self.position(), path, this::whiskerBlocked);
        if (direction.horizontalDistanceSqr() < 1.0E-6 && flowCooldown-- <= 0) {
            flow = swarm.build(cache, target.blockPosition());
            flowCooldown = CACHE_REFRESH_TICKS;
        }
        if (direction.horizontalDistanceSqr() < 1.0E-6 && flow != null) {
            direction = flow.direction(self.blockPosition());
        }
        publishDebug(self, target);
        return direction;
    }

    public boolean hasRoute() {
        return !debugPath.isEmpty();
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

    public void cancel() {
        pathfinder.cancel();
        steering.reset();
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
