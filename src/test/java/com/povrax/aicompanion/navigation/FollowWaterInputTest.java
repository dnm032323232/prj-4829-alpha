package com.povrax.aicompanion.navigation;

import net.minecraft.world.entity.Pose;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowWaterInputTest {
    @Test
    public void surfaceBobbingUsesFluidHeightAndEyeContact() {
        assertEquals(0.35, FollowWaterInput.SURFACE_BOB_FLUID_HEIGHT, 0.0);
        assertFalse(FollowWaterInput.shouldSurfaceJump(0.349, false));
        assertTrue(FollowWaterInput.shouldSurfaceJump(0.35, false));
        assertTrue(FollowWaterInput.shouldSurfaceJump(0.55, false));
        assertTrue(FollowWaterInput.shouldSurfaceJump(0.20, true));
        assertFalse(FollowWaterInput.shouldSurfaceJump(0.0, false));
    }

    @Test
    public void shoreExitRequestsStandingJumpAndForwardUnlessTunnelRetainsSwimming() {
        FollowWaterInput.ShoreExitInputs open = FollowWaterInput.shoreExitInputs(false);
        assertEquals(Pose.STANDING, open.pose());
        assertFalse(open.swimming());
        assertTrue(open.jumping());
        assertEquals(1.0F, open.forward(), 0.0F);

        FollowWaterInput.ShoreExitInputs tunnel = FollowWaterInput.shoreExitInputs(true);
        assertEquals(Pose.SWIMMING, tunnel.pose());
        assertTrue(tunnel.swimming());
        assertTrue(tunnel.jumping());
        assertEquals(1.0F, tunnel.forward(), 0.0F);
    }

    @Test
    public void surfacePoseLockLastsTenTicksAndHysteresisKeepsMiddleBand() {
        assertEquals(10, FollowWaterInput.nextPoseLock(0, true));
        assertEquals(9, FollowWaterInput.nextPoseLock(10, false));
        assertEquals(0, FollowWaterInput.nextPoseLock(1, false));
        assertEquals(0, FollowWaterInput.nextPoseLock(0, false));
        assertTrue(FollowWaterInput.nextSurfaceSwim(true, 4.5));
        assertFalse(FollowWaterInput.nextSurfaceSwim(false, 4.5));
        assertTrue(FollowWaterInput.nextSurfaceSwim(true, Double.NaN));
        assertFalse(FollowWaterInput.nextSurfaceSwim(false, Double.NaN));
        assertTrue(FollowWaterInput.nextSurfacePose(true, 4.0, 5));
        assertFalse(FollowWaterInput.nextSurfacePose(false, 5.0, 5));
        assertFalse(FollowWaterInput.nextSurfacePose(true, 4.0, 0));
        assertTrue(FollowWaterInput.nextSurfacePose(false, 5.0, 0));
    }

    @Test
    public void ascentCombinesLookAngleSprintSwimForwardAndJump() {
        FollowWaterInput.AscentInput input = FollowWaterInput.ascentInputs();
        assertEquals(-90.0F, input.pitch(), 0.0F);
        assertTrue(input.swimming());
        assertTrue(input.sprinting());
        assertTrue(input.jumping());
        assertEquals(1.0F, input.forward(), 0.0F);
    }
}
