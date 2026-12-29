package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Owns the water pathfinder snapshot and node progression independently of movement inputs. */
final class FollowWaterRoute {
    private final VanillaPathfinder pathfinder = new VanillaPathfinder(true);
    private final FollowWaterRouteProgress progress = new FollowWaterRouteProgress();
    private List<BlockPos> route = List.of();
    private int nodeIndex;
    private double previousNodeDistance = -1.0;

    Vec3 direction(CompanionPlayer self, ServerPlayer target, BlockPos goal) {
        List<BlockPos> updated = pathfinder.update(self, target, goal);
        if (!updated.equals(route)) {
            route = updated;
            nodeIndex = 0;
            previousNodeDistance = -1.0;
        }
        advanceNode(self);
        return FollowWaterController.routeDirection(route, nodeIndex, self.position());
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

    static boolean shouldClearOnLand(boolean inWater) {
        return !inWater;
    }

    void reset() {
        pathfinder.cancel();
        route = List.of();
        nodeIndex = 0;
        previousNodeDistance = -1.0;
        progress.reset();
    }

    private void advanceNode(CompanionPlayer self) {
        while (nodeIndex < route.size()) {
            Vec3 toCurrent = route.get(nodeIndex).getBottomCenter().subtract(self.position());
            Vec3 toNext = nodeIndex + 1 < route.size()
                    ? route.get(nodeIndex + 1).getBottomCenter().subtract(self.position()) : Vec3.ZERO;
            double distance = FollowRouteState.nodeDistance(toCurrent);
            if (!FollowRouteState.shouldAdvanceNode(nodeIndex, route.size(), toCurrent, toNext,
                    previousNodeDistance, FollowModule.NODE_APPROACH_DISTANCE)) {
                previousNodeDistance = distance;
                return;
            }
            nodeIndex++;
            previousNodeDistance = -1.0;
        }
    }
}
