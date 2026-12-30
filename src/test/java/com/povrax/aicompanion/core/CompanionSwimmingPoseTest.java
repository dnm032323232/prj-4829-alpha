package com.povrax.aicompanion.core;

import net.minecraft.world.entity.Pose;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CompanionSwimmingPoseTest {
    @Test
    public void underwaterStandingOverrideRequiresWaterAndRequest() {
        assertTrue(CompanionSwimmingPose.shouldStandUnderwater(true, true));
        assertFalse(CompanionSwimmingPose.shouldStandUnderwater(true, false));
        assertFalse(CompanionSwimmingPose.shouldStandUnderwater(false, true));
    }

    @Test
    public void shoreExitLatchHoldsOnlyTheRequestedStandingPose() {
        assertTrue(CompanionSwimmingPose.shouldHoldShoreExitStanding(true, true));
        assertFalse(CompanionSwimmingPose.shouldHoldShoreExitStanding(false, true));
        assertFalse(CompanionSwimmingPose.shouldHoldShoreExitStanding(true, false));
    }

    @Test
    public void climbableOverridesSwimmingRetention() {
        assertFalse(CompanionSwimmingPose.shouldRetainSwimming(true, false, true));
        assertFalse(CompanionSwimmingPose.shouldRetainSwimming(false, false, true));
        assertTrue(CompanionSwimmingPose.shouldRetainSwimming(true, false, false));
    }

    @Test
    public void lowCeilingRetainsSwimmingInsteadOfStanding() {
        assertTrue(CompanionSwimmingPose.shouldRetainSwimmingInLowCeiling(true, false, true));
        assertTrue(CompanionSwimmingPose.shouldRetainSwimmingInLowCeiling(true, true, false));
        assertFalse(CompanionSwimmingPose.shouldRetainSwimmingInLowCeiling(true, true, true));
        assertFalse(CompanionSwimmingPose.shouldRetainSwimmingInLowCeiling(false, false, false));
    }

    @Test
    public void magmaCrouchingIsNotReplacedBySwimmingRetention() {
        assertTrue(CompanionSwimmingPose.shouldRetainCrouching(true, true, true));
        assertFalse(CompanionSwimmingPose.shouldRetainCrouching(false, true, true));
        assertFalse(CompanionSwimmingPose.shouldRetainCrouching(true, false, true));
        assertFalse(CompanionSwimmingPose.shouldRetainCrouching(true, true, false));
    }

    @Test
    public void solidHeadBlockRetainsSwimmingUntilAboveIsClear() {
        assertTrue(CompanionSwimmingPose.shouldRetainSwimming(true, false));
        assertFalse(CompanionSwimmingPose.shouldRetainSwimming(true, true));
        assertFalse(CompanionSwimmingPose.shouldRetainSwimming(false, false));
        assertEquals(Pose.SWIMMING, CompanionSwimmingPose.poseAfterWaterEnds(true));
        assertEquals(Pose.STANDING, CompanionSwimmingPose.poseAfterWaterEnds(false));
    }
}
