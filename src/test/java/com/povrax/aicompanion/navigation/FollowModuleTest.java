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
}
