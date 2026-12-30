package com.povrax.aicompanion.navigation;

import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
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
    public void swimmingMagmaProtectionKeepsPoseAndOnlyUnderfootCrouches() {
        assertFalse(FollowMagmaProtection.shouldCrouchInWater(true, true));
        assertFalse(FollowMagmaProtection.shouldCrouchInWater(true, false));
        assertTrue(FollowMagmaProtection.shouldCrouchInWater(false, true));
        assertFalse(FollowMagmaProtection.shouldCrouchInWater(false, false));
    }

    @Test
    public void underfootIncludesFeetAndOnlyNonPositiveMagmaHeight() {
        assertTrue(FollowMagmaProtection.isUnderfoot(true, false, Double.NaN));
        assertTrue(FollowMagmaProtection.isUnderfoot(false, true, 0.0));
        assertTrue(FollowMagmaProtection.isUnderfoot(false, true, -0.1));
        assertFalse(FollowMagmaProtection.isUnderfoot(false, true, 0.1));
        assertFalse(FollowMagmaProtection.isUnderfoot(false, false, 0.0));
        assertFalse(FollowMagmaProtection.isUnderfoot(false, true, Double.NaN));
    }

    @Test
    public void magmaScanInflatesSidesAndExtendsHalfBlockBelow() {
        AABB scan = FollowMagmaProtection.magmaScanBox(new AABB(0.0, 64.0, 0.0, 1.0, 65.0, 1.0));
        assertEquals(-0.25, scan.minX, 0.0);
        assertEquals(1.25, scan.maxX, 0.0);
        assertEquals(63.0, scan.minY, 0.0);
        assertEquals(65.5, scan.maxY, 0.0);
        assertEquals(-0.25, scan.minZ, 0.0);
        assertEquals(1.25, scan.maxZ, 0.0);
    }
}
