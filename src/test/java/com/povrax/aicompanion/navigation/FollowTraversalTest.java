package com.povrax.aicompanion.navigation;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowTraversalTest {
    @Test
    public void waterExitAcceptsOnlyHalfStepHeight() {
        assertEquals(0.65, FollowTraversal.WATER_EXIT_MAX_HEIGHT, 0.0);
    }

    @Test
    public void waterlinePitchIsLevelOnlyInsideTheDepthBand() {
        assertEquals(0.0F, FollowTraversal.waterPitch(35.0F, 0.10), 0.0F);
        assertEquals(0.0F, FollowTraversal.waterPitch(35.0F,
                FollowTraversal.WATERLINE_DEPTH), 0.0F);
        assertEquals(35.0F, FollowTraversal.waterPitch(35.0F, 0.20), 0.0F);
        assertEquals(35.0F, FollowTraversal.waterPitch(35.0F, 0.0), 0.0F);
    }

    @Test
    public void waterTurnUsesHorizontalSpeedTimesFiveBlocks() {
        Vec3 direction = FollowTraversal.waterTurnDirection(new Vec3(0.0, 0.0, 0.0),
                new Vec3(2.0, 0.0, 0.0), new Vec3(0.0, 0.0, 20.0));
        assertEquals(-10.0, direction.x, 0.000001);
        assertEquals(20.0, direction.z, 0.000001);
        Vec3 stopped = FollowTraversal.waterTurnDirection(new Vec3(0.0, 0.0, 0.0),
                Vec3.ZERO, new Vec3(0.0, 0.0, 20.0));
        assertEquals(0.0, stopped.x, 0.0);
        assertEquals(20.0, stopped.z, 0.0);
    }

    @Test
    public void waterTurnGoesDirectNearShoreOrOnWaterExit() {
        Vec3 self = Vec3.ZERO;
        Vec3 velocity = new Vec3(2.0, 0.0, 0.0);
        Vec3 nearShore = new Vec3(4.0, 0.0, 0.0);
        Vec3 direct = FollowTraversal.waterTurnDirection(self, velocity, nearShore);
        assertEquals(4.0, direct.x, 0.000001);
        assertEquals(0.0, direct.z, 0.000001);

        Vec3 farTarget = new Vec3(0.0, 0.0, 20.0);
        Vec3 exit = FollowTraversal.waterTurnDirection(self, velocity, farTarget, true);
        assertEquals(0.0, exit.x, 0.000001);
        assertEquals(20.0, exit.z, 0.000001);
    }

    @Test
    public void narrowPassageUsesRequestedDistance() {
        assertEquals(2.5, FollowTraversal.NARROW_PASSAGE_DISTANCE, 0.0);
    }

    @Test
    public void stairAndSlabJumpOnlyWhenAscending() {
        assertTrue(FollowTraversal.stairJumpAllowed(false, 64.0, 64.0));
        assertTrue(FollowTraversal.stairJumpAllowed(true, 64.0, 64.11));
        assertFalse(FollowTraversal.stairJumpAllowed(true, 64.0, 64.10));
        assertFalse(FollowTraversal.stairJumpAllowed(true, 64.0, 63.0));
    }

    @Test
    public void glidingRequiresDistanceOpenSkyAndUsableElytra() {
        assertTrue(FollowTraversal.shouldGlide(8.01, true, true));
        assertFalse(FollowTraversal.shouldGlide(8.0, true, true));
        assertFalse(FollowTraversal.shouldGlide(9.0, false, true));
        assertFalse(FollowTraversal.shouldGlide(9.0, true, false));
    }
}
