package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class FollowWaterControllerTest {
    @Test
    public void waterGoalLocksToHighestContiguousWaterBlock() {
        BlockPos bottom = new BlockPos(2, 64, 0);
        Set<BlockPos> water = Set.of(bottom, bottom.above(), bottom.above(2));
        assertEquals(bottom.above(2), FollowWaterGoal.topWater(bottom, water::contains, 100));
        assertEquals(bottom.above(2), FollowWaterGoal.topWater(bottom.above(), water::contains, 100));
        BlockPos airAbove = bottom.above(3);
        assertEquals(bottom.above(2), FollowWaterGoal.topWater(airAbove.below(), water::contains, 100));
        assertNull(FollowWaterGoal.topWater(airAbove, water::contains, 100));
        assertTrue(FollowWaterGoal.shouldLock(false, false, true));
        assertTrue(FollowWaterGoal.shouldLock(true, false, false));
        assertFalse(FollowWaterGoal.shouldLock(false, false, false));
    }

    @Test
    public void directSurfaceSteeringRequiresClearLineWithinSixBlocks() {
        assertTrue(FollowWaterController.shouldDirectSurfaceSteer(true, 6.0, true));
        assertFalse(FollowWaterController.shouldDirectSurfaceSteer(true, 6.01, true));
        assertFalse(FollowWaterController.shouldDirectSurfaceSteer(true, 6.0, false));
        assertFalse(FollowWaterController.shouldDirectSurfaceSteer(false, 6.0, true));
    }

    @Test
    public void distantWaterTargetRequestsContinuousSwim() {
        assertTrue(FollowWaterController.shouldSwim(3.01, 3.0));
        assertFalse(FollowWaterController.shouldSwim(3.0, 3.0));
        assertFalse(FollowWaterController.shouldSwim(2.0, 3.0));
    }

    @Test
    public void deepDiveRequiresOnePointThreeFiveDepth() {
        assertTrue(FollowWaterController.shouldDeepDive(1.35, 0.0));
        assertFalse(FollowWaterController.shouldDeepDive(1.349, 0.0));
        assertFalse(FollowWaterController.shouldDeepDive(1.2, 0.0));
        assertFalse(FollowWaterController.shouldDeepDive(0.8, 0.0));
    }

    @Test
    public void underwaterTargetAlwaysUsesControlledUnderwaterMovement() {
        assertTrue(FollowWaterController.shouldUseUnderwaterMovement(false, true, false));
        assertTrue(FollowWaterController.shouldUseUnderwaterMovement(true, false, false));
        assertTrue(FollowWaterController.shouldUseUnderwaterMovement(false, false, true));
        assertFalse(FollowWaterController.shouldUseUnderwaterMovement(false, false, false));
    }

    @Test
    public void diveVerticalSpeedMultipliesDyAndClampsBothDirections() {
        assertEquals(0.12, FollowWaterController.divingVerticalSpeed(1.0), 0.000001);
        assertEquals(-0.12, FollowWaterController.divingVerticalSpeed(-1.0), 0.000001);
        assertEquals(0.06, FollowWaterController.divingVerticalSpeed(0.5), 0.000001);
        assertEquals(0.22, FollowWaterController.divingVerticalSpeed(10.0), 0.000001);
        assertEquals(-0.22, FollowWaterController.divingVerticalSpeed(-10.0), 0.000001);
        assertEquals(0.0, FollowWaterController.divingVerticalSpeed(0.0), 0.0);
    }

    @Test
    public void surfacePoseUsesThreePointEightAndFivePointFiveHysteresis() {
        assertEquals(3.8, FollowWaterController.SURFACE_STAND_DISTANCE, 0.0);
        assertEquals(5.5, FollowWaterController.SURFACE_SWIM_DISTANCE, 0.0);
        assertEquals(20, FollowWaterController.SURFACE_POSE_LOCK_TICKS);
        assertFalse(FollowWaterInput.nextSurfaceSwim(false, 5.5));
        assertTrue(FollowWaterInput.nextSurfaceSwim(false, 5.51));
        assertTrue(FollowWaterInput.nextSurfaceSwim(true, 3.81));
        assertFalse(FollowWaterInput.nextSurfaceSwim(true, 3.8));
        assertFalse(FollowWaterInput.nextSurfaceSwim(false, 4.5));
        assertTrue(FollowWaterInput.nextSurfaceSwim(true, 4.5));
        assertFalse(FollowWaterController.shouldSurfaceSprint(5.5));
        assertTrue(FollowWaterController.shouldSurfaceSprint(5.51));
        assertFalse(FollowWaterController.shouldSurfaceSprint(false, false, 20.0));
        assertTrue(FollowWaterController.shouldSurfaceSprint(true, false, 20.0));
        assertTrue(FollowWaterController.shouldSurfaceSprint(false, true, 20.0));
        assertFalse(FollowWaterController.allowSprint(true, false,
                FollowWaterController.shouldSurfaceSprint(6.0)));
        assertTrue(FollowWaterController.allowSprint(true, true,
                FollowWaterController.shouldSurfaceSprint(6.0)));
    }

    @Test
    public void underwaterPoseMirrorsTargetSwimmingAndStanding() {
        assertEquals(Pose.SWIMMING, FollowWaterController.underwaterPose(true));
        assertEquals(Pose.STANDING, FollowWaterController.underwaterPose(false));
        assertTrue(FollowWaterController.shouldStandUnderwater(false, 3.0));
        assertFalse(FollowWaterController.shouldStandUnderwater(false, 3.01));
        assertFalse(FollowWaterController.shouldStandUnderwater(true, 2.0));
    }

    @Test
    public void underwaterMirrorRequiresCompanionAndPlayerInWater() {
        assertTrue(FollowWaterController.shouldMirrorUnderwaterPose(true, true));
        assertFalse(FollowWaterController.shouldMirrorUnderwaterPose(false, true));
        assertFalse(FollowWaterController.shouldMirrorUnderwaterPose(true, false));
        assertFalse(FollowWaterController.shouldMirrorUnderwaterPose(false, false));
    }

    @Test
    public void dryTargetLocksOnlyForSupportedGroundOrCreativeFlying() {
        assertTrue(FollowWaterController.shouldLockSurfaceSwimming(true, false, true, false));
        assertTrue(FollowWaterController.shouldLockSurfaceSwimming(true, false, false, true));
        assertFalse(FollowWaterController.shouldLockSurfaceSwimming(true, false, false, false));
        assertFalse(FollowWaterController.shouldLockSurfaceSwimming(true, true, true, false));
        assertFalse(FollowWaterController.shouldLockSurfaceSwimming(false, false, true, false));
        assertFalse(FollowWaterController.shouldLockSurfaceSwimming(false, true, false, true));
    }

    @Test
    public void shoreExitLatchSuppressesSurfaceLockWithoutCountdown() {
        assertFalse(FollowWaterController.shouldLockSurfaceSwimming(true, false, true, false, true));
        assertTrue(FollowWaterController.shouldLockSurfaceSwimming(true, false, true, false, false));
        assertTrue(FollowShoreExitPolicy.nextActive(true, false, false));
        assertFalse(FollowShoreExitPolicy.nextActive(true, true, false));
        assertTrue(FollowShoreExitPolicy.nextActive(false, false, true));
        assertFalse(FollowShoreExitPolicy.nextActive(false, false, false));
    }

    @Test
    public void standingWalkModeCannotSprintInWater() {
        assertFalse(FollowWaterController.allowSprint(true, false, true));
        assertFalse(FollowWaterController.allowSprint(true, false, false));
        assertTrue(FollowWaterController.allowSprint(true, true, true));
        assertTrue(FollowWaterController.allowSprint(false, false, true));
    }

    @Test
    public void shoreExitRequiresSupportedLandOrCompanionLeavingWater() {
        BlockPos water = new BlockPos(0, 64, 0);
        BlockPos land = water.east();
        assertTrue(FollowWaterController.shouldShoreExit(true, true, land, pos -> false,
                pos -> pos.equals(land.below())));
        assertFalse(FollowWaterController.shouldShoreExit(true, true, land, pos -> false, pos -> false));
        assertFalse(FollowWaterController.shouldShoreExit(true, true, water, pos -> true, pos -> true));
        assertFalse(FollowWaterController.shouldShoreExit(true, true, null, pos -> true, pos -> true));
        assertTrue(FollowWaterController.shouldShoreExit(false, false, null, pos -> true, pos -> false));
        assertTrue(FollowWaterController.shouldShoreExit(false, true, water, pos -> true, pos -> true));
        assertFalse(FollowWaterController.shouldShoreExit(true, false, land, pos -> false,
                pos -> pos.equals(land.below())));
        assertFalse(FollowWaterController.shouldShoreExit(true, false, null, pos -> true, pos -> false));
    }

    @Test
    public void underwaterSprintIgnoresDirectTargetAndStartsOnlyBeyondThreshold() {
        boolean directTarget = FollowWaterRoute.shouldDirectTarget(true, true, true, false, 5.5, 3.0);
        assertTrue(directTarget);
        assertFalse(FollowWaterController.shouldSprintSwim(5.5, 3.0));
        assertFalse(FollowWaterController.shouldSprintSwim(2.0, 3.0));
        assertTrue(FollowWaterRoute.shouldDirectTarget(true, true, true, false, 5.51, 3.0));
        assertTrue(FollowWaterController.shouldSprintSwim(5.51, 3.0));
    }

    @Test
    public void surfaceNudgeStartsAtFourTenthsBelowAndIsOnlyPointZeroSix() {
        assertTrue(FollowWaterController.needsSurfaceNudge(64.0 - 0.4, 64.0));
        assertFalse(FollowWaterController.needsSurfaceNudge(64.0 - 0.4 + 0.001, 64.0));
        assertEquals(0.06, FollowWaterController.surfaceVerticalSpeed(63.0, 64.0, -0.2), 0.0);
        assertEquals(-0.2, FollowWaterController.surfaceVerticalSpeed(63.7, 64.0, -0.2), 0.0);
        assertEquals(0.3, FollowWaterController.surfaceVerticalSpeed(64.1, 64.0, 0.3), 0.0);
    }

    @Test
    public void dryTargetSurfacePolicyRequiresDeepWaterAndRequestedFollowDistance() {
        assertTrue(FollowWaterController.shouldSurfaceDryTarget(true, true, false, 2.0));
        assertFalse(FollowWaterController.shouldSurfaceDryTarget(true, true, false, 1.99));
        assertFalse(FollowWaterController.shouldSurfaceDryTarget(true, true, true, 3.0));
        assertFalse(FollowWaterController.shouldSurfaceDryTarget(true, false, false, 3.0));
        assertFalse(FollowWaterController.shouldSurfaceDryTarget(false, true, false, 3.0));
        assertEquals(0.08, FollowWaterController.dryTargetVerticalSpeed(true, -0.2), 0.0);
        assertEquals(0.12, FollowWaterController.dryTargetVerticalSpeed(true, 0.12), 0.0);
        assertEquals(-0.02, FollowWaterController.dryTargetVerticalSpeed(false, -0.2), 0.0);
        assertEquals(0.02, FollowWaterController.dryTargetVerticalSpeed(false, 0.3), 0.0);
        assertEquals(-0.02, FollowWaterController.dryTargetVerticalSpeed(false, -0.02), 0.0);
        assertEquals(0.02, FollowWaterController.dryTargetVerticalSpeed(false, 0.02), 0.0);
        assertEquals(0.01, FollowWaterController.dryTargetVerticalSpeed(false, 0.01), 0.0);
    }

    @Test
    public void lowAirThresholdRemainsIndependentOfDeepDivePolicy() {
        assertFalse(FollowAirController.shouldStartAirSurface(300));
        assertTrue(FollowWaterController.shouldDeepDive(1.5, 0.0));
    }

    @Test
    public void verticalRouteDirectionRetainsTheYComponent() {
        BlockPos below = new BlockPos(0, 63, 0);
        BlockPos above = new BlockPos(0, 65, 0);
        Vec3 selfPos = new Vec3(0.5, 64.0, 0.5);

        Vec3 upward = FollowWaterController.routeDirection(List.of(below, above), 1, selfPos);
        Vec3 downward = FollowWaterController.routeDirection(List.of(above, below), 1, selfPos);

        assertEquals(1.0, upward.y, 0.000001);
        assertEquals(-1.0, downward.y, 0.000001);
        assertEquals(0.0, upward.x, 0.000001);
        assertEquals(0.0, upward.z, 0.000001);
    }

    @Test
    public void routeDirectionUsesNextNodeAndStopsAtRouteEnd() {
        List<BlockPos> route = List.of(new BlockPos(0, 64, 0), new BlockPos(2, 64, 0));
        Vec3 selfPos = route.get(0).getBottomCenter();
        Vec3 expected = route.get(1).getBottomCenter().subtract(selfPos);
        Vec3 actual = FollowWaterController.routeDirection(route, 1, selfPos);
        assertEquals(expected.x, actual.x, 0.000001);
        assertEquals(expected.y, actual.y, 0.000001);
        assertEquals(expected.z, actual.z, 0.000001);

        Vec3 finished = FollowWaterController.routeDirection(route, 2, selfPos);
        assertEquals(0.0, finished.x, 0.0);
        assertEquals(0.0, finished.y, 0.0);
        assertEquals(0.0, finished.z, 0.0);
    }

    @Test
    public void underwaterRouteDirectionUsesTheFullBlockCenter() {
        BlockPos node = new BlockPos(0, 64, 0);
        Vec3 selfPos = node.getBottomCenter();
        Vec3 actual = FollowWaterController.routeDirection(List.of(node), 0, selfPos, true);
        Vec3 expected = node.getCenter().subtract(selfPos);

        assertEquals(expected.x, actual.x, 0.000001);
        assertEquals(0.5, actual.y, 0.000001);
        assertEquals(expected.z, actual.z, 0.000001);
    }

    @Test
    public void directTargetFallbackCoversBrokenOrStuckWaterRoutes() {
        assertTrue(FollowWaterRoute.shouldDirectTarget(true, true, true, false, 4.0, 3.0));
        assertTrue(FollowWaterRoute.shouldDirectTarget(false, false, true, false, 4.0, 3.0));
        assertTrue(FollowWaterRoute.shouldDirectTarget(false, true, false, false, 4.0, 3.0));
        assertTrue(FollowWaterRoute.shouldDirectTarget(false, true, true, true, 4.0, 3.0));
        assertFalse(FollowWaterRoute.shouldDirectTarget(false, true, true, false, 4.0, 3.0));
        assertFalse(FollowWaterRoute.shouldDirectTarget(true, false, true, false, 3.0, 3.0));
    }
}
