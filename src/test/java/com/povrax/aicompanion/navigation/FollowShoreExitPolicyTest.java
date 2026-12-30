package com.povrax.aicompanion.navigation;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowShoreExitPolicyTest {
    @Test
    public void armingRequiresWaterDryGroundedTargetAndEitherExitProof() {
        assertTrue(FollowShoreExitPolicy.shouldArm(true, true, true, 20.0, false));
        assertTrue(FollowShoreExitPolicy.shouldArm(true, true, false, 4.5, true));
        assertFalse(FollowShoreExitPolicy.shouldArm(true, true, false, 4.5001, true));
        assertFalse(FollowShoreExitPolicy.shouldArm(true, true, false, 4.5, false));
        assertFalse(FollowShoreExitPolicy.shouldArm(false, true, true, 2.0, true));
        assertFalse(FollowShoreExitPolicy.shouldArm(true, false, true, 2.0, true));
    }

    @Test
    public void clearingUsesGroundedDryExitTargetWaterAndMissingTarget() {
        assertTrue(FollowShoreExitPolicy.shouldClear(false, true, false, false));
        assertFalse(FollowShoreExitPolicy.shouldClear(false, false, false, false));
        assertTrue(FollowShoreExitPolicy.shouldClear(true, false, true, false));
        assertTrue(FollowShoreExitPolicy.shouldClear(true, false, false, true));
        assertFalse(FollowShoreExitPolicy.shouldClear(true, false, false, false));
    }

    @Test
    public void latchPersistsUntilAnExplicitClearAndCanBeArmed() {
        assertTrue(FollowShoreExitPolicy.nextActive(true, false, false));
        assertFalse(FollowShoreExitPolicy.nextActive(true, true, false));
        assertTrue(FollowShoreExitPolicy.nextActive(false, false, true));
        assertFalse(FollowShoreExitPolicy.nextActive(false, false, false));
    }
}
