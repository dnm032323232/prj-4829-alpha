package com.povrax.aicompanion.core;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CompanionDamageControllerTest {
    @Test
    public void projectileHitRequiresClearPreviousIFrameAndSuccessfulHit() {
        assertTrue(CompanionDamageController.isRealProjectileHit(0, true));
        assertFalse(CompanionDamageController.isRealProjectileHit(1, true));
        assertFalse(CompanionDamageController.isRealProjectileHit(20, true));
        assertFalse(CompanionDamageController.isRealProjectileHit(0, false));
    }

    @Test
    public void activeProjectileIFrameIsRejectedBeforeVanillaEffects() {
        assertTrue(CompanionDamageController.rejectProjectile(1));
        assertTrue(CompanionDamageController.rejectProjectile(20));
        assertFalse(CompanionDamageController.rejectProjectile(0));
    }

    @Test
    public void projectileFullHitUsesTwentyTickCounter() {
        assertEquals(20, CompanionDamageController.PROJECTILE_IFRAME_TICKS);
    }
}
