package com.povrax.aicompanion.navigation.parkour;

import net.minecraft.world.phys.Vec3;

/** Pure horizontal geometry and velocity shaping for parkour execution. */
public final class ParkourMovementGeometry {
    public static final double FRONT_EDGE_DISTANCE = 0.38;
    public static final double FRONT_EDGE_TOLERANCE = 0.18;
    public static final double FORWARD_TRIGGER_DISTANCE = 0.30;
    public static final double REAR_RUNWAY_STEP = 0.85;
    public static final double POSITION_TOLERANCE = 0.18;
    public static final double LATERAL_DAMPING = 0.80;

    private ParkourMovementGeometry() {
    }

    public static Vec3 frontEdge(Vec3 fromCenter, Vec3 direction) {
        return fromCenter.add(direction.scale(FRONT_EDGE_DISTANCE));
    }

    public static Vec3 rearRunway(Vec3 fromCenter, Vec3 direction, int runUpTicks) {
        int ticks = Math.min(Math.max(runUpTicks, 0), 2);
        return fromCenter.subtract(direction.scale(ticks * REAR_RUNWAY_STEP));
    }

    public static boolean near(Vec3 position, Vec3 target, double tolerance) {
        return position.subtract(target).horizontalDistance() <= tolerance;
    }

    /** Collision never bypasses the forward-progress and front-edge gates. */
    public static boolean atTakeOffEdge(Vec3 position, Vec3 fromCenter, Vec3 direction) {
        Vec3 delta = position.subtract(fromCenter);
        double forward = delta.x * direction.x + delta.z * direction.z;
        return forward >= FORWARD_TRIGGER_DISTANCE
                && near(position, frontEdge(fromCenter, direction), FRONT_EDGE_TOLERANCE);
    }

    /** Preserves forward and vertical motion while damping only horizontal lateral motion. */
    public static Vec3 dampLateral(Vec3 velocity, Vec3 direction, double factor) {
        double forward = velocity.x * direction.x + velocity.z * direction.z;
        double lateralX = velocity.x - direction.x * forward;
        double lateralZ = velocity.z - direction.z * forward;
        return new Vec3(direction.x * forward + lateralX * factor, velocity.y,
                direction.z * forward + lateralZ * factor);
    }
}
