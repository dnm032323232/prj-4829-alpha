package com.povrax.aicompanion.core;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CompanionSwimmingPoseTest {
    @Test
    public void solidHeadBlockRetainsSwimmingUntilAboveIsClear() {
        assertTrue(CompanionSwimmingPose.shouldRetainSwimming(true, false));
        assertFalse(CompanionSwimmingPose.shouldRetainSwimming(true, true));
        assertFalse(CompanionSwimmingPose.shouldRetainSwimming(false, false));
    }
}
