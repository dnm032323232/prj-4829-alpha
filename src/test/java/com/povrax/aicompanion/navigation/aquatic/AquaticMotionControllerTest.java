package com.povrax.aicompanion.navigation.aquatic;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AquaticMotionControllerTest {
    @Test
    public void diveSpeedScalesAndClamps() {
        assertEquals(0.12, AquaticMotionController.divingVerticalSpeed(1.0), 0.000001);
        assertEquals(-0.12, AquaticMotionController.divingVerticalSpeed(-1.0), 0.000001);
        assertEquals(0.22, AquaticMotionController.divingVerticalSpeed(10.0), 0.000001);
        assertEquals(-0.22, AquaticMotionController.divingVerticalSpeed(-10.0), 0.000001);
        assertEquals(0.0, AquaticMotionController.divingVerticalSpeed(Double.NaN), 0.0);
    }

    @Test
    public void ascentCapLimitsOnlyUpwardMotion() {
        assertEquals(0.16, AquaticMotionController.upwardAscentCap(0.22), 0.000001);
        assertEquals(0.16, AquaticMotionController.upwardAscentCap(0.16), 0.000001);
        assertEquals(-0.22, AquaticMotionController.upwardAscentCap(-0.22), 0.000001);
    }

    @Test
    public void sprintThresholdIsStrict() {
        assertFalse(AquaticMotionController.shouldSprintSwim(5.5, 3.0));
        assertTrue(AquaticMotionController.shouldSprintSwim(5.5001, 3.0));
    }

    @Test
    public void nearFarSpeedCapsUseApprovedConvention() {
        assertEquals(0.06, AquaticMotionController.horizontalSpeedLimit(4.5, 3.0), 0.0);
        assertEquals(0.09, AquaticMotionController.horizontalSpeedLimit(4.5001, 3.0), 0.0);
        assertEquals(0.06, AquaticMotionController.horizontalSpeedLimit(0.0, 3.0), 0.0);
    }

    @Test
    public void horizontalCapPreservesVerticalComponent() {
        Vec3 capped = AquaticMotionController.capHorizontal(new Vec3(1.0, -0.22, 0.0), 0.09);
        assertEquals(0.09, capped.x, 0.000001);
        assertEquals(-0.22, capped.y, 0.000001);
        assertEquals(0.0, capped.z, 0.000001);
        assertEquals(Vec3.ZERO, AquaticMotionController.capHorizontal(Vec3.ZERO, 0.09));
    }

    @Test
    public void full3DCapScalesTheWholeVector() {
        Vec3 capped = AquaticMotionController.cap3D(new Vec3(0.3, 0.4, 0.0), 0.25);
        assertEquals(0.25, capped.length(), 0.000001);
        assertEquals(0.15, capped.x, 0.000001);
        assertEquals(0.2, capped.y, 0.000001);
        assertEquals(Vec3.ZERO, AquaticMotionController.cap3D(Vec3.ZERO, 0.25));
    }

    @Test
    public void surfaceClampAndShoreHopAreExplicit() {
        assertEquals(0.02, AquaticMotionController.clampSurfaceVy(0.2), 0.000001);
        assertEquals(-0.02, AquaticMotionController.clampSurfaceVy(-0.2), 0.000001);
        assertEquals(0.01, AquaticMotionController.clampSurfaceVy(0.01), 0.000001);
        Vec3 hop = AquaticMotionController.shoreHopVelocity(new Vec3(0.1, 0.1, 0.2));
        assertEquals(0.1, hop.x, 0.000001);
        assertEquals(0.42, hop.y, 0.000001);
        assertEquals(0.2, hop.z, 0.000001);
        assertEquals(0.5, AquaticMotionController.shoreHopVelocity(new Vec3(0.0, 0.5, 0.0)).y, 0.000001);
    }

    @Test
    public void underwaterVerticalSpeedIsProportionalAndClamped() {
        assertEquals(0.07, AquaticMotionController.underwaterVerticalSpeed(0.5), 0.000001);
        assertEquals(0.14, AquaticMotionController.underwaterVerticalSpeed(1.0), 0.000001);
        assertEquals(-0.14, AquaticMotionController.underwaterVerticalSpeed(-1.0), 0.000001);
        assertEquals(0.16, AquaticMotionController.underwaterVerticalSpeed(10.0), 0.000001);
        assertEquals(-0.16, AquaticMotionController.underwaterVerticalSpeed(-10.0), 0.000001);
        assertEquals(0.0, AquaticMotionController.underwaterVerticalSpeed(Double.NaN), 0.0);
    }

    @Test
    public void steeringVelocityUsesNormalized3DDirectionAndDampsLateralDrift() {
        Vec3 normalized = AquaticMotionController.steeringVelocity(Vec3.ZERO,
                new Vec3(0.5, 2.0, 0.0), 0.0, 0.6, false);
        assertEquals(0.6 * 0.5 / Math.sqrt(4.25), normalized.x, 0.000001);
        assertEquals(0.0, normalized.z, 0.000001);
        Vec3 damped = AquaticMotionController.steeringVelocity(new Vec3(0.0, 0.0, 0.2),
                new Vec3(1.0, 0.0, 0.0), 0.0, 0.06, false);
        assertTrue(damped.x > 0.0);
        assertTrue(damped.z > 0.0 && damped.z < 0.2);
        assertEquals(0.06, damped.horizontalDistance(), 0.000001);
        assertEquals(Vec3.ZERO, AquaticMotionController.steeringVelocity(
                new Vec3(0.2, 0.0, 0.1), Vec3.ZERO, 0.0, 0.06, false));
    }

    @Test
    public void underwaterMotionContinuesDuringAscentButDryTargetUsesSurface() {
        assertTrue(AquaticMotionController.isUnderwaterMotion(true, false, false));
        assertTrue(AquaticMotionController.isUnderwaterMotion(false, true, false));
        assertFalse(AquaticMotionController.isUnderwaterMotion(false, true, true));
        assertFalse(AquaticMotionController.isUnderwaterMotion(false, false, false));
    }

    @Test
    public void shoreLatchCanBeArmedAndReset() {
        AquaticMotionController controller = new AquaticMotionController();
        assertFalse(controller.isShoreExitActive());
        controller.armShoreExit();
        assertTrue(controller.isShoreExitActive());
        controller.reset();
        assertFalse(controller.isShoreExitActive());
    }

    @Test
    public void shoreReleaseRequiresDryGroundOrTargetCancellation() {
        assertTrue(AquaticMotionController.shouldClearShore(false, true, false, false, false));
        assertFalse(AquaticMotionController.shouldClearShore(true, true, false, false, false));
        assertFalse(AquaticMotionController.shouldClearShore(false, true, false, false, true));
        assertFalse(AquaticMotionController.shouldClearShore(false, false, false, false, false));
        assertTrue(AquaticMotionController.shouldClearShore(true, false, true, false, true));
        assertTrue(AquaticMotionController.shouldClearShore(true, false, false, true, true));
    }
}
