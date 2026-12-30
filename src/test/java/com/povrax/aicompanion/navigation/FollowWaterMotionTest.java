package com.povrax.aicompanion.navigation;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowWaterMotionTest {
    @Test
    public void nonSprintingCapPreservesDirectionAndVerticalVelocity() {
        Vec3 velocity = new Vec3(0.3, -0.4, 0.4);
        Vec3 capped = FollowWaterMotion.limitHorizontal(velocity, false);

        assertEquals(0.09, Math.sqrt(capped.horizontalDistanceSqr()), 0.000001);
        assertEquals(-0.4, capped.y, 0.0);
        assertEquals(velocity.x / velocity.z, capped.x / capped.z, 0.000001);
    }

    @Test
    public void sprintingAndAlreadySlowVelocityAreNotChanged() {
        Vec3 fast = new Vec3(1.0, 0.3, -1.0);
        Vec3 slow = new Vec3(0.05, -0.2, 0.05);

        assertVector(fast, FollowWaterMotion.limitHorizontal(fast, true));
        assertVector(slow, FollowWaterMotion.limitHorizontal(slow, false));
    }

    @Test
    public void nearPlayerCapIsPointZeroSixInsideTheDistanceBand() {
        assertEquals(0.06, FollowWaterMotion.horizontalSpeedLimit(4.5, 3.0), 0.0);
        assertEquals(0.06, FollowWaterMotion.horizontalSpeedLimit(4.49, 3.0), 0.0);
        assertEquals(0.09, FollowWaterMotion.horizontalSpeedLimit(4.5001, 3.0), 0.0);

        Vec3 velocity = new Vec3(0.3, 0.2, -0.3);
        Vec3 near = FollowWaterMotion.limitHorizontal(velocity, false,
                FollowWaterMotion.horizontalSpeedLimit(4.5, 3.0));
        Vec3 far = FollowWaterMotion.limitHorizontal(velocity, false,
                FollowWaterMotion.horizontalSpeedLimit(4.5001, 3.0));
        assertEquals(0.06, Math.sqrt(near.horizontalDistanceSqr()), 0.000001);
        assertEquals(0.09, Math.sqrt(far.horizontalDistanceSqr()), 0.000001);
        assertEquals(velocity.y, near.y, 0.0);
        assertEquals(velocity.y, far.y, 0.0);
    }

    @Test
    public void underwaterVerticalCapLimitsOnlyUpwardMotionUnlessShoreExitActive() {
        Vec3 rising = new Vec3(0.03, 0.4, -0.02);
        Vec3 capped = FollowWaterMotion.capUnderwaterVertical(rising, true, false);
        assertEquals(0.03, capped.x, 0.0);
        assertEquals(0.10, capped.y, 0.0);
        assertEquals(-0.02, capped.z, 0.0);

        Vec3 falling = new Vec3(0.03, -0.4, -0.02);
        assertEquals(-0.4, FollowWaterMotion.capUnderwaterVertical(falling, true, false).y, 0.0);
        assertVector(rising, FollowWaterMotion.capUnderwaterVertical(rising, false, false));
        assertVector(rising, FollowWaterMotion.capUnderwaterVertical(rising, true, true));
    }

    @Test
    public void capIsAppliedAfterCenteringWithoutChangingVerticalComponent() {
        Vec3 centered = FollowWaterCentering.centeredVelocity(
                new Vec3(1.0, 0.25, 0.0), new Vec3(-1.0, 0.5, 0.0));
        Vec3 capped = FollowWaterMotion.limitHorizontal(centered, false);

        assertEquals(0.09, Math.sqrt(capped.horizontalDistanceSqr()), 0.000001);
        assertEquals(centered.y, capped.y, 0.0);
    }

    @Test
    public void capSurvivesCorridorAndAscentCorrections() {
        net.minecraft.core.BlockPos current = new net.minecraft.core.BlockPos(0, 64, 0);
        Vec3 corridor = FollowWaterCentering.ascentCorridorVelocity(
                new Vec3(1.0, 0.16, 0.0), new Vec3(1.0, 64.0, 0.5), current, null, true, true, false);
        Vec3 cappedCorridor = FollowWaterMotion.limitHorizontal(corridor, false);
        assertEquals(0.09, Math.sqrt(cappedCorridor.horizontalDistanceSqr()), 0.000001);
        assertEquals(corridor.y, cappedCorridor.y, 0.0);

        Vec3 ascent = FollowWaterCentering.ascentCenterVelocity(
                new Vec3(1.0, 0.16, 0.0), new Vec3(0.2, 64.4, 0.4), current,
                new Vec3(0.3, 0.2, 0.1));
        Vec3 cappedAscent = FollowWaterMotion.limitHorizontal(ascent, false);
        assertEquals(0.09, Math.sqrt(cappedAscent.horizontalDistanceSqr()), 0.000001);
        assertEquals(ascent.y, cappedAscent.y, 0.0);
    }

    @Test
    public void nearUnderwaterCapUsesTargetSpeedAndTheFull3DVector() {
        assertEquals(0.05, FollowWaterMotion.nearUnderwaterSpeed(0.0), 0.0);
        assertEquals(0.07, FollowWaterMotion.nearUnderwaterSpeed(0.07), 0.0);
        assertEquals(0.09, FollowWaterMotion.nearUnderwaterSpeed(0.2), 0.0);
        Vec3 velocity = new Vec3(0.3, 0.4, -0.3);
        Vec3 capped = FollowWaterMotion.limit3D(velocity, false, 0.09);
        assertEquals(0.09, capped.length(), 0.000001);
        assertEquals(velocity.x / velocity.length(), capped.x / capped.length(), 0.000001);
        assertEquals(velocity.y / velocity.length(), capped.y / capped.length(), 0.000001);
        assertVector(velocity, FollowWaterMotion.limit3D(velocity, true, 0.09));
    }

    @Test
    public void underwater3DCapRequiresTheNearDistanceBand() {
        assertTrue(FollowWaterMotion.shouldCapUnderwater3D(true, 4.5, 3.0));
        assertFalse(FollowWaterMotion.shouldCapUnderwater3D(true, 4.5001, 3.0));
        assertFalse(FollowWaterMotion.shouldCapUnderwater3D(false, 4.5, 3.0));
    }

    private static void assertVector(Vec3 expected, Vec3 actual) {
        assertEquals(expected.x, actual.x, 0.000001);
        assertEquals(expected.y, actual.y, 0.000001);
        assertEquals(expected.z, actual.z, 0.000001);
    }
}
