package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AirControlControllerTest {
    @Test
    public void lockStoresTakeoffYawInSharedStateAndCancelReleasesIt() {
        AirControlController controller = new AirControlController();
        CompanionBlackboard board = new CompanionBlackboard();
        assertFalse(controller.isLocked(board));
        controller.lock(board, new Vec3(1.0, 0.0, 0.0));
        assertTrue(controller.isLocked(board));
        assertEquals(-90.0F, board.airLockedYaw, 1.0E-6F);
        assertEquals(-90.0F, AirControlController.yaw(new Vec3(1.0, 0.0, 0.0)), 1.0E-6F);
        assertEquals(0.0F, AirControlController.yaw(new Vec3(0.0, 0.0, 1.0)), 1.0E-6F);
        controller.cancel(board);
        assertFalse(controller.isLocked(board));
        assertEquals(0.0F, board.airLockedYaw, 0.0F);
    }

    @Test
    public void zeroDirectionDoesNotStartAirLock() {
        AirControlController controller = new AirControlController();
        CompanionBlackboard board = new CompanionBlackboard();
        controller.lock(board, Vec3.ZERO);
        assertFalse(controller.isLocked(board));
    }

    @Test
    public void holdRequiresLockedAirborneNonWaterState() {
        assertTrue(AirControlController.shouldHold(true, false, false));
        assertFalse(AirControlController.shouldHold(true, true, false));
        assertFalse(AirControlController.shouldHold(true, false, true));
        assertFalse(AirControlController.shouldHold(false, false, false));
    }
}
