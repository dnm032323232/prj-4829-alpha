package com.povrax.aicompanion.navigation;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowRangePolicyTest {
    @Test
    public void rangeAndWaypointBoundariesAreExplicit() {
        assertTrue(FollowRangePolicy.withinRange(0.0));
        assertTrue(FollowRangePolicy.withinRange(1000.0));
        assertFalse(FollowRangePolicy.withinRange(-0.01));
        assertFalse(FollowRangePolicy.withinRange(1000.01));
        assertFalse(FollowRangePolicy.withinRange(Double.NaN));
        assertFalse(FollowRangePolicy.withinRange(Double.POSITIVE_INFINITY));
        assertTrue(FollowRangePolicy.isWaypointDistance(16.0));
        assertTrue(FollowRangePolicy.isWaypointDistance(20.0));
        assertFalse(FollowRangePolicy.isWaypointDistance(15.99));
        assertFalse(FollowRangePolicy.isWaypointDistance(20.01));
    }

    @Test
    public void surfaceScanIsNearestFirstButStepHeightRemainsBounded() {
        assertEquals(List.of(0, 1, -1, 2, -2, 3, -3, 4, -4), FollowRangePolicy.surfaceScanOffsets());
        assertTrue(FollowRangePolicy.validHeightStep(64, 66));
        assertTrue(FollowRangePolicy.validHeightStep(64, 62));
        assertFalse(FollowRangePolicy.validHeightStep(64, 67));
        assertFalse(FollowRangePolicy.validHeightStep(64, 60));
        assertFalse(FollowRangePolicy.validHeightStep(64, 68));
    }
}
