package com.povrax.aicompanion.navigation;

import java.util.List;

/** Shared follow-range and surface-alignment rules. */
public final class FollowRangePolicy {
    public static final double MAX_RANGE = 1000.0;
    public static final double MIN_WAYPOINT_DISTANCE = 16.0, MAX_WAYPOINT_DISTANCE = 20.0;
    public static final int MAX_STEP_HEIGHT = 2;
    private static final List<Integer> SURFACE_SCAN = List.of(0, 1, -1, 2, -2, 3, -3, 4, -4);

    private FollowRangePolicy() {
    }

    public static boolean withinRange(double distance) {
        return Double.isFinite(distance) && distance >= 0.0 && distance <= MAX_RANGE;
    }

    public static boolean isWaypointDistance(double distance) {
        return distance >= MIN_WAYPOINT_DISTANCE && distance <= MAX_WAYPOINT_DISTANCE;
    }

    /** The surface search may scan +/-4, but a single step may not exceed two blocks. */
    public static boolean validHeightStep(int fromY, int toY) {
        return Math.abs((long) toY - fromY) <= MAX_STEP_HEIGHT;
    }

    /** Nearest-first offsets; the returned list is immutable. */
    public static List<Integer> surfaceScanOffsets() {
        return SURFACE_SCAN;
    }
}
