package com.povrax.aicompanion.navigation.parkour;

import net.minecraft.world.phys.Vec3;

/** Pure horizontal geometry and velocity shaping for parkour execution. */
public final class ParkourMovementGeometry {
    public static final double FRONT_EDGE_DISTANCE = 0.38;
    public static final double FRONT_EDGE_TOLERANCE = 0.18;
    public static final double FORWARD_TRIGGER_DISTANCE = 0.30;
    public static final double REAR_RUNWAY_STEP = 1.0;
    public static final double POSITION_TOLERANCE = 0.18;
    public static final double LATERAL_DAMPING = 0.80;
    private static final double DISTANCE_EPSILON = 1.0E-9;

    private ParkourMovementGeometry() {
    }

    public static Vec3 frontEdge(Vec3 fromCenter, Vec3 direction) {
        return fromCenter.add(horizontalDirection(direction).scale(FRONT_EDGE_DISTANCE));
    }

    public static Vec3 rearRunway(Vec3 fromCenter, Vec3 direction, int runUpTicks) {
        int ticks = Math.max(runUpTicks, 0);
        return fromCenter.subtract(horizontalDirection(direction).scale(ticks * REAR_RUNWAY_STEP));
    }

    public static boolean near(Vec3 position, Vec3 target, double tolerance) {
        return position.distanceTo(target) <= tolerance + DISTANCE_EPSILON;
    }

    /** Collision never bypasses the forward-progress and front-edge gates. */
    public static boolean atTakeOffEdge(Vec3 position, Vec3 fromCenter, Vec3 direction) {
        Vec3 dir = horizontalDirection(direction);
        if (dir.horizontalDistanceSqr() <= 1.0E-6) return false;
        Vec3 delta = position.subtract(fromCenter);
        double forward = delta.x * dir.x + delta.z * dir.z;
        return forward >= FORWARD_TRIGGER_DISTANCE
                && near(position, frontEdge(fromCenter, dir), FRONT_EDGE_TOLERANCE);
    }

    /** Preserves forward and vertical motion while damping only horizontal lateral motion. */
    public static Vec3 dampLateral(Vec3 velocity, Vec3 direction, double factor) {
        Vec3 dir = horizontalDirection(direction);
        if (dir.horizontalDistanceSqr() <= 1.0E-6) return velocity;
        double forward = velocity.x * dir.x + velocity.z * dir.z;
        double lateralX = velocity.x - dir.x * forward;
        double lateralZ = velocity.z - dir.z * forward;
        return new Vec3(dir.x * forward + lateralX * factor, velocity.y,
                dir.z * forward + lateralZ * factor);
    }

    private static Vec3 horizontalDirection(Vec3 direction) {
        Vec3 horizontal = new Vec3(direction.x, 0.0, direction.z);
        return horizontal.horizontalDistanceSqr() <= 1.0E-6 ? Vec3.ZERO : horizontal.normalize();
    }
}
