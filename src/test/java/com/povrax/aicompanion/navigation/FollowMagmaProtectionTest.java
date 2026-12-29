package com.povrax.aicompanion.navigation;

import net.minecraft.world.entity.Pose;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowMagmaProtectionTest {
    @Test
    public void controllerApproachUsesInclusiveOnePointFiveBlockDistance() {
        assertEquals(1.5, FollowMagmaProtection.CONTROLLER_APPROACH_DISTANCE, 0.0);
        assertTrue(FollowMagmaProtection.shouldCrouchForMagma(true, 0.0));
        assertTrue(FollowMagmaProtection.shouldCrouchForMagma(true, 1.5));
        assertFalse(FollowMagmaProtection.shouldCrouchForMagma(true, 1.5001));
        assertFalse(FollowMagmaProtection.shouldCrouchForMagma(false, 0.0));
        assertFalse(FollowMagmaProtection.shouldCrouchForMagma(true, Double.NaN));
    }

    @Test
    public void magmaCrouchInputKeepsCrouchingPoseAndShift() {
        FollowMagmaProtection.ProtectionInput input = FollowMagmaProtection.crouchInput();
        assertEquals(Pose.CROUCHING, input.pose());
        assertTrue(input.shift());
    }

    @Test
    public void waterFallbackProtectsUnderfootAndApproachThroughFourTenths() {
        assertEquals(0.4, FollowMagmaProtection.WATER_APPROACH_HEIGHT, 0.0);
        assertTrue(FollowMagmaProtection.shouldHoldShiftOnMagma(true, true, 0.5));
        assertTrue(FollowMagmaProtection.shouldHoldShiftOnMagma(true, false, 0.0));
        assertTrue(FollowMagmaProtection.shouldHoldShiftOnMagma(true, false, 0.4));
        assertFalse(FollowMagmaProtection.shouldHoldShiftOnMagma(true, false, 0.4001));
        assertFalse(FollowMagmaProtection.shouldHoldShiftOnMagma(true, false, -0.1));
        assertFalse(FollowMagmaProtection.shouldHoldShiftOnMagma(false, true, 0.0));
        assertFalse(FollowMagmaProtection.shouldHoldShiftOnMagma(true, false, Double.NaN));
    }
}
