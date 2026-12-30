package com.povrax.aicompanion.navigation;

import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowWaterInputTest {
    @Test
    public void surfaceBobbingUsesOnlyTheFluidHeightThreshold() {
        assertEquals(0.22, FollowWaterInput.SURFACE_BOB_FLUID_HEIGHT, 0.0);
        assertFalse(FollowWaterInput.shouldSurfaceJump(0.219));
        assertFalse(FollowWaterInput.shouldSurfaceJump(0.20));
        assertTrue(FollowWaterInput.shouldSurfaceJump(0.22));
        assertTrue(FollowWaterInput.shouldSurfaceJump(0.55));
        assertFalse(FollowWaterInput.shouldSurfaceJump(0.0));
    }

    @Test
    public void waterForwardThrottleIsPoint55UnlessSprinting() {
        assertEquals(0.55F, FollowWaterMotion.forwardThrottle(false), 0.0F);
        assertEquals(1.0F, FollowWaterMotion.forwardThrottle(true), 0.0F);
    }

    @Test
    public void shoreExitLatchDoesNotExpireByTickCount() {
        assertTrue(FollowShoreExitPolicy.nextActive(true, false, false));
        assertFalse(FollowShoreExitPolicy.nextActive(true, true, false));
    }

    @Test
    public void surfacePoseLockLastsTwentyTicksAndHysteresisKeepsMiddleBand() {
        assertEquals(20, FollowWaterInput.nextPoseLock(0, true));
        assertEquals(19, FollowWaterInput.nextPoseLock(20, false));
        assertEquals(0, FollowWaterInput.nextPoseLock(1, false));
        assertEquals(0, FollowWaterInput.nextPoseLock(0, false));
        assertTrue(FollowWaterInput.nextSurfaceSwim(true, 4.5));
        assertFalse(FollowWaterInput.nextSurfaceSwim(false, 4.5));
        assertTrue(FollowWaterInput.nextSurfaceSwim(true, Double.NaN));
        assertFalse(FollowWaterInput.nextSurfaceSwim(false, Double.NaN));
        assertTrue(FollowWaterInput.nextSurfacePose(true, 3.8, 5));
        assertFalse(FollowWaterInput.nextSurfacePose(false, 5.51, 5));
        assertFalse(FollowWaterInput.nextSurfacePose(true, 3.8, 0));
        assertTrue(FollowWaterInput.nextSurfacePose(false, 5.51, 0));
    }

    @Test
    public void farSurfaceTargetWAndJumpDifferFromNearTargetBobbing() {
        Vec3 self = new Vec3(0.0, 64.0, 0.0);
        FollowAirController.SurfaceBreathingInput breathing = FollowAirController.surfaceBreathingInput();
        FollowWaterInput.SurfaceAirInput far = FollowWaterInput.surfaceAirInputs(true, self,
                new Vec3(4.0, 60.0, 0.0), 3.0, 0.22, breathing);
        assertEquals(1.0F, far.forward(), 0.0F);
        assertTrue(far.jumping());
        assertFalse(far.sprinting());

        FollowWaterInput.SurfaceAirInput near = FollowWaterInput.surfaceAirInputs(true, self,
                new Vec3(2.0, 60.0, 0.0), 3.0, 0.22, breathing);
        assertEquals(0.0F, near.forward(), 0.0F);
        assertTrue(near.jumping());
        assertFalse(near.sprinting());
        assertEquals(Pose.STANDING, breathing.pose());

        FollowWaterInput.SurfaceAirInput low = FollowWaterInput.surfaceAirInputs(true, self,
                new Vec3(2.0, 60.0, 0.0), 3.0, 0.219, breathing);
        assertEquals(0.0F, low.forward(), 0.0F);
        assertFalse(low.jumping());
    }

    @Test
    public void ascentUsesLevelLookWithoutJumpOrForwardDoubleImpulse() {
        FollowWaterInput.AscentInput input = FollowWaterInput.ascentInputs();
        assertEquals(Pose.SWIMMING, input.pose());
        assertEquals(0.0F, input.pitch(), 0.0F);
        assertTrue(input.swimming());
        assertFalse(input.sprinting());
        assertFalse(input.jumping());
        assertEquals(0.0F, input.forward(), 0.0F);
    }

    @Test
    public void verticalSprintRequiresSteepPitchAndDistanceBeyondTheHorizontalCone() {
        assertEquals(60.0F, FollowWaterInput.VERTICAL_SPRINT_PITCH, 0.0F);
        assertEquals(2.5, FollowWaterInput.VERTICAL_SPRINT_DISTANCE_MARGIN, 0.0);
        assertFalse(FollowWaterInput.shouldVerticalSprint(60.0F, 10.0, 3.0));
        assertFalse(FollowWaterInput.shouldVerticalSprint(-60.0F, 10.0, 3.0));
        assertFalse(FollowWaterInput.shouldVerticalSprint(60.01F, 5.5, 3.0));
        assertFalse(FollowWaterInput.shouldVerticalSprint(30.0F, 10.0, 3.0));
        assertTrue(FollowWaterInput.shouldVerticalSprint(60.01F, 5.51, 3.0));
        assertTrue(FollowWaterInput.shouldVerticalSprint(-60.01F, 5.51, 3.0));
    }

    @Test
    public void swimmingPoseAlwaysSuppressesJumpRequests() {
        assertFalse(FollowWaterInput.allowWaterJump(true, true));
        assertFalse(FollowWaterInput.allowWaterJump(true, false));
        assertTrue(FollowWaterInput.allowWaterJump(false, true));
        assertFalse(FollowWaterInput.allowWaterJump(false, false));
    }

    @Test
    public void shoreHopPreservesHorizontalVelocityAndRaisesLowVerticalSpeed() {
        Vec3 low = new Vec3(0.2, -0.1, -0.3);
        Vec3 hopped = FollowWaterInput.shoreHopVelocity(low);
        assertEquals(low.x, hopped.x, 0.0);
        assertEquals(0.42, hopped.y, 0.0);
        assertEquals(low.z, hopped.z, 0.0);

        Vec3 high = new Vec3(0.2, 0.5, -0.3);
        assertEquals(high.y, FollowWaterInput.shoreHopVelocity(high).y, 0.0);
    }
}
