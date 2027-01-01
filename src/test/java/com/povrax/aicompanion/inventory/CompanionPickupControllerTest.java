package com.povrax.aicompanion.inventory;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CompanionPickupControllerTest {
    @Test
    public void pickupSpeedChangesOnlyBeyondFourBlocks() {
        assertEquals(0.65F, CompanionPickupController.throttleForDistance(4.0), 0.0F);
        assertFalse(CompanionPickupController.sprintForDistance(4.0));
        assertEquals(1.0F, CompanionPickupController.throttleForDistance(4.01), 0.0F);
        assertTrue(CompanionPickupController.sprintForDistance(4.01));
    }

    @Test
    public void pickupRemainsIdleOnly() {
        assertTrue(CompanionPickupController.idleFlags(false, false, false, false));
        assertFalse(CompanionPickupController.idleFlags(true, false, false, false));
        assertFalse(CompanionPickupController.idleFlags(false, true, false, false));
        assertFalse(CompanionPickupController.idleFlags(false, false, true, false));
        assertFalse(CompanionPickupController.idleFlags(false, false, false, true));
    }
}
