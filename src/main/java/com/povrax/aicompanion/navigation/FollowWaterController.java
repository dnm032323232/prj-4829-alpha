package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Owns water route snapshots; FollowModule remains the movement-input writer. */
final class FollowWaterController {
    private final VanillaPathfinder pathfinder = new VanillaPathfinder(true);
    private List<BlockPos> route = List.of();
    private int nodeIndex;
    private double previousNodeDistance = -1.0;

    void tick(CompanionBlackboard board, CompanionPlayer self, ServerPlayer target, Vec3 targetPos) {
        boolean waterExit = FollowTraversal.canWaterExit(self, target);
        if (waterExit) {
            reset();
        }
        boolean targetFar = shouldSwim(self.position().distanceTo(targetPos), board.followDistance);
        Vec3 direction;
        boolean moving;
        if (waterExit) {
            direction = FollowTraversal.waterTurnDirection(self, targetPos, true);
            moving = true;
        } else {
            direction = routeDirection(self, target);
            moving = direction.horizontalDistanceSqr() > 1.0E-6;
            if (!moving && (targetFar || target.isInWater())) {
                moving = targetFar || self.position().distanceTo(targetPos) > board.followDistance + 0.05;
                if (moving) {
                    direction = FollowTraversal.waterTurnDirection(self, targetPos, false);
                }
            }
        }
        boolean surface = FollowTraversal.shouldSurface(self, waterExit)
                && (targetFar || waterExit || !self.horizontalCollision);
        if (!waterExit && !target.isInWater() && !moving) {
            surface = false;
        }
        waterInput(self, direction, waterExit, surface, targetFar);
    }

    static boolean shouldSwim(double distance, double followDistance) {
        return distance > followDistance;
    }

    private Vec3 routeDirection(CompanionPlayer self, ServerPlayer target) {
        List<BlockPos> updated = pathfinder.update(self, target);
        if (!updated.equals(route)) {
            route = updated;
            nodeIndex = 0;
            previousNodeDistance = -1.0;
        }
        advanceNode(self);
        return routeDirection(route, nodeIndex, self.position());
    }

    static Vec3 routeDirection(List<BlockPos> route, int nodeIndex, Vec3 selfPos) {
        if (nodeIndex >= route.size()) {
            return Vec3.ZERO;
        }
        return route.get(nodeIndex).getBottomCenter().subtract(selfPos);
    }

    private void advanceNode(CompanionPlayer self) {
        while (nodeIndex < route.size()) {
            Vec3 toCurrent = route.get(nodeIndex).getBottomCenter().subtract(self.position());
            Vec3 toNext = nodeIndex + 1 < route.size()
                    ? route.get(nodeIndex + 1).getBottomCenter().subtract(self.position()) : Vec3.ZERO;
            double distance = toCurrent.horizontalDistance();
            if (!FollowRouteState.shouldAdvanceNode(nodeIndex, route.size(), toCurrent, toNext,
                    previousNodeDistance, FollowModule.NODE_APPROACH_DISTANCE)) {
                previousNodeDistance = distance;
                return;
            }
            nodeIndex++;
            previousNodeDistance = -1.0;
        }
    }

    static void waterInput(CompanionPlayer self, Vec3 direction, boolean waterExit, boolean surface) {
        waterInput(self, direction, waterExit, surface, false);
    }

    static void waterInput(CompanionPlayer self, Vec3 direction, boolean waterExit, boolean surface, boolean forceSwim) {
        boolean moving = direction.horizontalDistanceSqr() > 1.0E-6;
        if (moving) FollowModule.face(self, direction);
        if (moving || forceSwim) {
            if (!waterExit) self.setXRot(FollowTraversal.stabilizeWaterPitch(self, self.getXRot()));
            FollowModule.walk(self, false, false);
        } else FollowModule.clearInputs(self);
        self.setJumping(surface);
        if (surface || forceSwim) self.zza = 1.0F;
    }

    void reset() {
        pathfinder.cancel();
        route = List.of();
        nodeIndex = 0;
        previousNodeDistance = -1.0;
    }
}
