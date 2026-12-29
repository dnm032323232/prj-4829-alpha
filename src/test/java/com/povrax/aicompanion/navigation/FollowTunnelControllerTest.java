package com.povrax.aicompanion.navigation;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowTunnelControllerTest {
    @Test
    public void tunnelRequiresClearFeetAndBlockedHead() {
        assertTrue(FollowTunnelController.isTunnel(true, false));
        assertFalse(FollowTunnelController.isTunnel(false, false));
        assertFalse(FollowTunnelController.isTunnel(true, true));
    }

    @Test
    public void climbableAlwaysOverridesTunnelSwimmingPose() {
        assertFalse(FollowTunnelController.shouldUseTunnelPose(true, true, false, 0.0));
        assertFalse(FollowTunnelController.shouldUseTunnelPose(true, false, true, 1.0));
        assertTrue(FollowTunnelController.shouldUseTunnelPose(false, true, false, 100.0));
    }

    @Test
    public void tunnelPoseStartsWithinOnePointFiveAndContinuesInside() {
        assertTrue(FollowTunnelController.shouldUseTunnelPose(false, true, 1.5 * 1.5));
        assertFalse(FollowTunnelController.shouldUseTunnelPose(false, true, 1.5 * 1.5 + 0.01));
        assertTrue(FollowTunnelController.shouldUseTunnelPose(true, false, 100.0));
        assertFalse(FollowTunnelController.shouldUseTunnelPose(false, false, 0.0));
    }
}
