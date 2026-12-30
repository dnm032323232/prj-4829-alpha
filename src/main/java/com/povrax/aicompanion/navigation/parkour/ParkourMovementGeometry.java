package com.povrax.aicompanion.navigation.parkour;

import net.minecraft.world.phys.Vec3;

/** Pure horizontal geometry and velocity shaping for parkour execution. */
public final class ParkourMovementGeometry {
    public static final double FRONT_EDGE_DISTANCE = 0.38;
    public static final double POSITION_TOLERANCE = 0.18;
    public static final double LATERAL_DAMPING = 0.45;
    public static final double TAKE_OFF_FORWARD_MIN = 0.25;
    public static final double TAKE_OFF_FORWARD_MAX = 0.85;
    public static final double TAKE_OFF_LATERAL_TOLERANCE = 0.45;
    public static final double TAKE_OFF_VERTICAL_TOLERANCE = 0.65;
    public static final double ONE_TICK_REAR_RUNWAY = 0.35;
    public static final double REAR_RUNWAY_STEP = 0.75;
    public static final int MAX_REAR_RUNWAY_TICKS = 2;
    @Deprecated public static final double FRONT_EDGE_TOLERANCE = 0.18;
    @Deprecated public static final double FORWARD_TRIGGER_DISTANCE = 0.30;
    private static final double DISTANCE_EPSILON = 1.0E-9;

    private ParkourMovementGeometry() {
    }

    public static Vec3 frontEdge(Vec3 fromCenter, Vec3 direction) {
        return fromCenter.add(horizontalDirection(direction).scale(FRONT_EDGE_DISTANCE));
    }

    /** Rear alignment distances: one tick uses a short backstep; longer run-ups are capped at two ticks. */
    public static Vec3 rearRunway(Vec3 fromCenter, Vec3 direction, int runUpTicks) {
        int ticks = Math.max(runUpTicks, 0);
        double distance = ticks == 0 ? 0.0 : ticks == 1 ? ONE_TICK_REAR_RUNWAY
                : Math.min(ticks, MAX_REAR_RUNWAY_TICKS) * REAR_RUNWAY_STEP;
        return fromCenter.subtract(horizontalDirection(direction).scale(distance));
    }

    public static boolean near(Vec3 position, Vec3 target, double tolerance) {
        return position.distanceTo(target) <= tolerance + DISTANCE_EPSILON;
    }

    /** Trigger across a forward band instead of requiring a single front-edge sample. */
    public static boolean atTakeOffEdge(Vec3 position, Vec3 fromCenter, Vec3 direction) {
        Vec3 dir = horizontalDirection(direction);
        if (dir.horizontalDistanceSqr() <= 1.0E-6) return false;
        Vec3 delta = position.subtract(fromCenter);
        double forward = delta.x * dir.x + delta.z * dir.z;
        double lateralX = delta.x - dir.x * forward, lateralZ = delta.z - dir.z * forward;
        double lateral = Math.hypot(lateralX, lateralZ);
        return forward + DISTANCE_EPSILON >= TAKE_OFF_FORWARD_MIN
                && forward <= TAKE_OFF_FORWARD_MAX + DISTANCE_EPSILON
                && lateral <= TAKE_OFF_LATERAL_TOLERANCE + DISTANCE_EPSILON
                && Math.abs(position.y - fromCenter.y) <= TAKE_OFF_VERTICAL_TOLERANCE + DISTANCE_EPSILON;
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
