package com.povrax.aicompanion.navigation;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowProximityControllerTest {
    @Test
    public void waterHoldUsesThreeDimensionalDistanceAndExitHysteresis() {
        assertEquals(Math.sqrt(14.0), FollowProximityController.distance3D(
                Vec3.ZERO, new Vec3(1.0, 2.0, 3.0)), 0.000001);
        assertTrue(FollowProximityController.nextWaterHold(false, 3.0, 3.0));
        assertFalse(FollowProximityController.nextWaterHold(false, 3.01, 3.0));
        assertTrue(FollowProximityController.nextWaterHold(true, 3.7, 3.0));
        assertFalse(FollowProximityController.nextWaterHold(true, 3.71, 3.0));
        assertFalse(FollowProximityController.nextWaterHold(false, Double.NaN, 3.0));
    }

    @Test
    public void heightLimitPreventsHoldingOnLowerStepAndBoundsExitHysteresis() {
        assertEquals(0.35, FollowProximityController.MAX_HEIGHT_DIFFERENCE, 0.0);
        assertTrue(FollowProximityController.nextHold(false, 1.0, 0.35, 3.0));
        assertFalse(FollowProximityController.nextHold(false, 1.0, 0.3501, 3.0));
        assertFalse(FollowProximityController.nextHold(false, 1.0, 1.0, 3.0));
        assertTrue(FollowProximityController.nextHold(true, 3.7, 0.35, 3.0));
        assertFalse(FollowProximityController.nextHold(true, 3.7, 0.3501, 3.0));
        assertFalse(FollowProximityController.nextHold(true, 3.7, -1.0, 3.0));
    }

    @Test
    public void underwaterHoldRemovesVerticalDriftAndSurfaceHoldKeepsJumpVelocity() {
        Vec3 velocity = new Vec3(2.0, -0.4, -4.0);
        Vec3 underwater = FollowProximityController.waterVelocity(velocity, true);
        assertEquals(0.4, underwater.x, 0.000001);
        assertEquals(0.0, underwater.y, 0.0);
        assertEquals(-0.8, underwater.z, 0.000001);
        Vec3 surface = FollowProximityController.waterVelocity(velocity, false);
        assertEquals(-0.4, surface.y, 0.0);
        assertFalse(FollowProximityController.shouldSurfaceHoldResetAndJump(true));
        assertTrue(FollowProximityController.shouldSurfaceHoldResetAndJump(false));
    }
}
