package com.povrax.aicompanion.navigation;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowLadderControllerTest {
    @Test
    public void ladderFallbackRequiresTargetMoreThanOneAndHalfBlocksHigher() {
        assertFalse(FollowLadderController.isHigherTarget(64.0, 65.5));
        assertFalse(FollowLadderController.isHigherTarget(64.0, 64.0));
        assertTrue(FollowLadderController.isHigherTarget(64.0, 65.5001));
        assertTrue(FollowLadderController.isHigherTarget(64.0, 70.0));
    }
}
