package com.povrax.aicompanion.core;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CompanionFallControllerTest {
    @Test
    public void fallDamagePathRunsOnlyForLiveServerEntities() {
        assertTrue(CompanionFallController.shouldCheckFallDamage(false, false));
        assertFalse(CompanionFallController.shouldCheckFallDamage(true, false));
        assertFalse(CompanionFallController.shouldCheckFallDamage(false, true));
    }
}
