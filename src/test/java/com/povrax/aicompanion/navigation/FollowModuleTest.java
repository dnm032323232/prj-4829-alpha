package com.povrax.aicompanion.navigation;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowModuleTest {

    @Test
    public void sprintRequiresDistantFlatGroundedRoute() {
        assertTrue(FollowModule.shouldSprint(4.51, true, false, false, 0.0));
        assertFalse(FollowModule.shouldSprint(4.5, true, false, false, 0.0));
        assertFalse(FollowModule.shouldSprint(5.0, false, false, false, 0.0));
        assertFalse(FollowModule.shouldSprint(5.0, true, true, false, 0.0));
        assertFalse(FollowModule.shouldSprint(5.0, true, false, true, 0.0));
        assertFalse(FollowModule.shouldSprint(5.0, true, false, false, 0.11));
        assertFalse(FollowModule.shouldSprint(5.0, true, false, false, -0.11));
    }

    @Test
    public void nodeProgressUsesPointSevenFiveApproachAndOvershoot() {
        assertTrue(FollowModule.shouldAdvance(-1.0, 0.75));
        assertTrue(FollowModule.shouldAdvance(0.8, 0.7));
        assertTrue(FollowModule.shouldAdvance(0.7, 0.8));
        assertFalse(FollowModule.shouldAdvance(0.8, 0.9));
        assertFalse(FollowModule.shouldAdvance(-1.0, 0.76));
    }

    @Test
    public void jumpRequiresAscendingNodeWithinPreJumpDistance() {
        assertFalse(FollowModule.shouldJump(64.0, 64.05, 1.0));
        assertFalse(FollowModule.shouldJump(64.0, 64.2, 1.26));
        assertTrue(FollowModule.shouldJump(64.0, 64.2, 1.25));
        assertTrue(FollowModule.shouldJump(64.0, 64.2, 0.5));
        assertFalse(FollowModule.shouldJump(64.0, 64.0, 0.5));
        assertTrue(FollowModule.STUCK_THRESHOLD_TICKS == 20);
        assertTrue(FollowModule.RECOVERY_DURATION_TICKS == 20);
    }

    @Test
    public void closeRangeHoldHasSeparateEnterAndExitDistances() {
        assertTrue(FollowProximityController.nextHold(false, 2.5, 1.0));
        assertFalse(FollowProximityController.nextHold(false, 2.5, 1.01));
        assertFalse(FollowProximityController.nextHold(false, 2.6, 0.0));
        assertTrue(FollowProximityController.nextHold(true, 3.2, 0.0));
        assertFalse(FollowProximityController.nextHold(true, 3.21, 0.0));
        assertTrue(FollowRotation.CLOSE_RANGE_YAW_STEP == 18.0F);
    }
}
