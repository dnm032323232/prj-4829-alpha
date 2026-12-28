package com.povrax.aicompanion.navigation;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AirControlControllerTest {
    @Test
    public void lockStoresTakeoffYawAndCancelReleasesIt() {
        AirControlController controller = new AirControlController();
        assertFalse(controller.isLocked());
        controller.lock(new Vec3(1.0, 0.0, 0.0));
        assertTrue(controller.isLocked());
        assertEquals(-90.0F, AirControlController.yaw(new Vec3(1.0, 0.0, 0.0)), 1.0E-6F);
        assertEquals(0.0F, AirControlController.yaw(new Vec3(0.0, 0.0, 1.0)), 1.0E-6F);
        controller.cancel();
        assertFalse(controller.isLocked());
    }

    @Test
    public void zeroDirectionDoesNotStartAirLock() {
        AirControlController controller = new AirControlController();
        controller.lock(Vec3.ZERO);
        assertFalse(controller.isLocked());
    }

    @Test
    public void holdRequiresLockedAirborneNonWaterState() {
        assertTrue(AirControlController.shouldHold(true, false, false));
        assertFalse(AirControlController.shouldHold(true, true, false));
        assertFalse(AirControlController.shouldHold(true, false, true));
        assertFalse(AirControlController.shouldHold(false, false, false));
    }
}
