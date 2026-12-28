package com.povrax.aicompanion.navigation;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowModuleTest {

    @Test
    public void sprintResumesOnlyBeyondFourBlocksOnClearFlatRoute() {
        assertTrue(FollowModule.shouldSprint(4.01, true, false, true));
        assertFalse(FollowModule.shouldSprint(4.0, true, false, true));
        assertFalse(FollowModule.shouldSprint(5.0, true, true, true));
        assertFalse(FollowModule.shouldSprint(5.0, false, false, true));
        assertFalse(FollowModule.shouldSprint(5.0, true, false, false));
    }

    @Test
    public void unsafeTransitionInvalidatesOnlyThePreviouslyValidRoute() {
        assertTrue(FollowModule.shouldInvalidateDirectRoute(true, false));
        assertFalse(FollowModule.shouldInvalidateDirectRoute(false, false));
        assertFalse(FollowModule.shouldInvalidateDirectRoute(true, true));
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
