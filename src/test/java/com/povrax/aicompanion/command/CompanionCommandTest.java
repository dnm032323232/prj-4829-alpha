package com.povrax.aicompanion.command;

import com.povrax.aicompanion.core.CompanionBlackboard;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class CompanionCommandTest {
    @Test
    public void followRangeMaximumIsSixtyFourAndDefaultRemainsThirtyTwo() {
        assertEquals(64.0, CompanionCommand.MAX_FOLLOW_VALUE, 0.0);
        assertEquals(32.0, new CompanionBlackboard().followRange, 0.0);
    }
}
