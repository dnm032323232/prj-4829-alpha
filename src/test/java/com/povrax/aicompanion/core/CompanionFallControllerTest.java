package com.povrax.aicompanion.core;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CompanionFallControllerTest {
    @Test
    public void fallDamageRequiresStrictlyMoreThanThreeBlocks() {
        assertFalse(CompanionFallController.shouldCauseFallDamage(3.0F, true, false));
        assertTrue(CompanionFallController.shouldCauseFallDamage(3.01F, true, false));
    }

    @Test
    public void fallDamageRequiresLandingTransition() {
        assertFalse(CompanionFallController.shouldCauseFallDamage(8.0F, false, false));
        assertFalse(CompanionFallController.shouldCauseFallDamage(8.0F, true, true));
        assertTrue(CompanionFallController.shouldCauseFallDamage(8.0F, true, false));
    }
}
