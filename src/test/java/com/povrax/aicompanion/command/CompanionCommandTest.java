package com.povrax.aicompanion.command;

import com.povrax.aicompanion.core.CompanionBlackboard;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class CompanionCommandTest {
    @Test
    public void followRangeMaximumIs128AndOtherLimitsRemainExplicit() {
        assertEquals(128.0, CompanionCommand.MAX_FOLLOW_RANGE, 0.0);
        assertEquals(128.0, FollowCommandParser.MAX_FOLLOW_RANGE, 0.0);
        assertEquals(128.0, FollowCommandParser.maximum(true), 0.0);
        assertEquals(64.0, FollowCommandParser.maximum(false), 0.0);
        assertEquals(64.0, CompanionCommand.MAX_FOLLOW_VALUE, 0.0);
        assertEquals(32.0, new CompanionBlackboard().followRange, 0.0);
    }
}
