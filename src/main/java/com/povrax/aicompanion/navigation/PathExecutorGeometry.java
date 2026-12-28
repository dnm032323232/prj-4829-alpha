package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Pure node-center, transition and route-deviation calculations for the path executor. */
final class PathExecutorGeometry {
    private PathExecutorGeometry() {
    }

    static CompanionPathExecutor.Transition transitionType(BlockPos current, BlockPos next) {
        int distance = Math.max(Math.abs(next.getX() - current.getX()),
                Math.abs(next.getZ() - current.getZ()));
        int dy = next.getY() - current.getY();
        if (distance >= 2 && distance <= 3) {
            return CompanionPathExecutor.Transition.PARKOUR;
        }
        if (distance == 1 && dy == 1) {
            return CompanionPathExecutor.Transition.ASCEND;
        }
        if (distance == 1 && dy < 0) {
            return CompanionPathExecutor.Transition.DESCEND;
        }
        return CompanionPathExecutor.Transition.TRAVERSE;
    }

    static boolean shouldRequestNewRoute(Vec3 lastTarget, Vec3 target, Vec3 position,
                                         List<BlockPos> route) {
        if (lastTarget == null) {
            return true;
        }
        if (target == null) {
            return false;
        }
        if (lastTarget.distanceTo(target) > CompanionPathExecutor.TARGET_REREQUEST_DISTANCE) {
            return true;
        }
        return !route.isEmpty() && distanceToRoute(position, route)
                > CompanionPathExecutor.ROUTE_DEVIATION_DISTANCE
                * CompanionPathExecutor.ROUTE_DEVIATION_DISTANCE;
    }

    static boolean nearNode(Vec3 position, BlockPos pos) {
        return nearHorizontal(position, pos)
                && Math.abs(position.y - pos.getY()) <= CompanionPathExecutor.NODE_TOLERANCE;
    }

    static boolean nearHorizontal(Vec3 position, BlockPos pos) {
        return Math.abs(position.x - (pos.getX() + 0.5))
                <= CompanionPathExecutor.NODE_TOLERANCE
                && Math.abs(position.z - (pos.getZ() + 0.5))
                <= CompanionPathExecutor.NODE_TOLERANCE;
    }

    static double distanceToRoute(Vec3 position, List<BlockPos> path) {
        if (path.size() == 1) {
            Vec3 center = path.get(0).getBottomCenter();
            return (position.x - center.x) * (position.x - center.x)
                    + (position.z - center.z) * (position.z - center.z);
        }
        double best = Double.MAX_VALUE;
        for (int i = 1; i < path.size(); i++) {
            best = Math.min(best, segmentDistanceSqr(position,
                    path.get(i - 1).getBottomCenter(), path.get(i).getBottomCenter()));
        }
        return best;
    }

    private static double segmentDistanceSqr(Vec3 point, Vec3 start, Vec3 end) {
        double dx = end.x - start.x;
        double dz = end.z - start.z;
        double length = dx * dx + dz * dz;
        double t = length < 1.0E-6 ? 0.0
                : ((point.x - start.x) * dx + (point.z - start.z) * dz) / length;
        t = Math.max(0.0, Math.min(1.0, t));
        double x = start.x + t * dx - point.x;
        double z = start.z + t * dz - point.z;
        return x * x + z * z;
    }
}
