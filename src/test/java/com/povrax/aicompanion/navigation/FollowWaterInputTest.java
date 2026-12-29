package com.povrax.aicompanion.navigation;

import net.minecraft.world.entity.Pose;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowWaterInputTest {
    @Test
    public void shoreExitRequestsStandingJumpAndForwardUnlessTunnelRetainsSwimming() {
        FollowWaterInput.ShoreExitInputs open = FollowWaterInput.shoreExitInputs(false);
        assertEquals(Pose.STANDING, open.pose());
        assertFalse(open.swimming());
        assertTrue(open.jumping());
        assertEquals(1.0F, open.forward(), 0.0F);

        FollowWaterInput.ShoreExitInputs tunnel = FollowWaterInput.shoreExitInputs(true);
        assertEquals(Pose.SWIMMING, tunnel.pose());
        assertTrue(tunnel.swimming());
        assertTrue(tunnel.jumping());
        assertEquals(1.0F, tunnel.forward(), 0.0F);
    }
}
