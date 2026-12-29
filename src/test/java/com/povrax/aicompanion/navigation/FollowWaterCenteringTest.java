package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowWaterCenteringTest {
    @Test
    public void narrowPassageDetectsCeilingAndHorizontalSidesOnly() {
        BlockPos pos = new BlockPos(0, 64, 0);
        assertTrue(FollowWaterCentering.isNarrowPassage(pos, Set.of(pos.above())::contains));
        assertTrue(FollowWaterCentering.isNarrowPassage(pos, Set.of(pos.east())::contains));
        assertFalse(FollowWaterCentering.isNarrowPassage(pos, Set.of(pos.below())::contains));
        assertFalse(FollowWaterCentering.isNarrowPassage(pos, candidate -> false));
    }

    @Test
    public void centerDecisionCoversNarrowPassageAndActiveApproach() {
        BlockPos next = new BlockPos(1, 64, 0);
        Vec3 center = next.getCenter();
        assertTrue(FollowWaterCentering.shouldCenter(center.add(0.3, 0.0, 0.0), next, true, false));
        assertFalse(FollowWaterCentering.shouldCenter(center, next, true, false));
        assertTrue(FollowWaterCentering.shouldCenter(center, next, true, true));
        assertFalse(FollowWaterCentering.shouldCenter(center.add(0.3, 0.0, 0.0), next, false, true));
    }

    @Test
    public void centerPullUsesFullThreeDimensionalDeltaAtQuarterStrength() {
        Vec3 velocity = new Vec3(0.2, -0.1, 0.4);
        Vec3 delta = new Vec3(0.6, 0.5, -0.2);
        Vec3 expected = new Vec3(0.3, 0.05, 0.25);
        assertVector(expected, FollowWaterCentering.centeredVelocity(velocity, delta));
        assertEquals(0.25, FollowWaterCentering.CENTER_PULL, 0.0);
    }

    private static void assertVector(Vec3 expected, Vec3 actual) {
        assertEquals(expected.x, actual.x, 0.000001);
        assertEquals(expected.y, actual.y, 0.000001);
        assertEquals(expected.z, actual.z, 0.000001);
    }
}
