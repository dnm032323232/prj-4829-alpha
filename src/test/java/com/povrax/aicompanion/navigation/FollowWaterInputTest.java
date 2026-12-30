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
    public void lockedShoreExitAlwaysWritesStandingJumpAndForward() {
        FollowWaterInput.ShoreExitInputs locked = FollowWaterInput.lockedShoreExitInputs();
        assertEquals(Pose.STANDING, locked.pose());
        assertFalse(locked.swimming());
        assertTrue(locked.jumping());
        assertEquals(1.0F, locked.forward(), 0.0F);
    }

    @Test
    public void shoreExitLockStartsAtTwentyAndClearsOnLand() {
        assertEquals(20, FollowWaterInput.shoreExitLockTicks(true));
        assertEquals(0, FollowWaterInput.shoreExitLockTicks(false));
        assertEquals(20, FollowWaterInput.SHORE_EXIT_LOCK_TICKS);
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
    public void ascentVerticalSpeedIsCappedAtNaturalSwimSpeed() {
        assertEquals(0.16, FollowWaterInput.ASCENT_VERTICAL_LIMIT, 0.0);
        assertEquals(0.16, FollowWaterInput.ascentVerticalSpeed(0.8), 0.0);
        assertEquals(0.1, FollowWaterInput.ascentVerticalSpeed(0.1), 0.0);
        assertEquals(-0.2, FollowWaterInput.ascentVerticalSpeed(-0.2), 0.0);
    }

    @Test
    public void verticalSprintKeepsDownwardInputButRemovesUpwardDoubleImpulse() {
        FollowWaterInput.VerticalSprintInput down = FollowWaterInput.verticalSprintInputs(-0.66);
        assertEquals(Pose.SWIMMING, down.pose());
        assertEquals(90.0F, down.pitch(), 0.0F);
        assertTrue(down.pitch() > 0.0F);
        assertTrue(down.sprinting());
        assertFalse(down.jumping());
        assertFalse(down.shift());
        assertEquals(1.0F, down.forward(), 0.0F);

        FollowWaterInput.VerticalSprintInput up = FollowWaterInput.verticalSprintInputs(0.66);
        assertEquals(Pose.SWIMMING, up.pose());
        assertEquals(0.0F, up.pitch(), 0.0F);
        assertFalse(up.sprinting());
        assertFalse(up.jumping());
        assertFalse(up.shift());
        assertEquals(1.0F, up.forward(), 0.0F);
    }

    @Test
    public void verticalSprintThresholdRequiresStrictlyGreaterThanPoint65() {
        assertEquals(0.65, FollowWaterInput.VERTICAL_SPRINT_THRESHOLD, 0.0);
        assertFalse(FollowWaterInput.shouldVerticalSprint(-0.65));
        assertFalse(FollowWaterInput.shouldVerticalSprint(0.65));
        assertFalse(FollowWaterInput.shouldVerticalSprint(-0.26));
        assertFalse(FollowWaterInput.shouldVerticalSprint(0.26));
        assertFalse(FollowWaterInput.shouldVerticalSprint(0.0));
        assertTrue(FollowWaterInput.shouldVerticalSprint(-0.6501));
        assertTrue(FollowWaterInput.shouldVerticalSprint(0.6501));
    }

    @Test
    public void onlyFullyVerticalDirectionsUseNinetyDegreePitch() {
        assertFalse(FollowWaterInput.isVerticalDirection(new Vec3(1.0, -0.7, 0.0)));
        assertFalse(FollowWaterInput.isVerticalDirection(new Vec3(0.01, 0.7, 0.0)));
        assertTrue(FollowWaterInput.isVerticalDirection(new Vec3(0.0, -0.7, 0.0)));
        assertTrue(FollowWaterInput.isVerticalDirection(new Vec3(0.0, 0.7, 0.0)));
    }
}
