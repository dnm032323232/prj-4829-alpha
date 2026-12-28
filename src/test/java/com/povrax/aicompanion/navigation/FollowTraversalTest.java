package com.povrax.aicompanion.navigation;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowTraversalTest {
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
    public void glidingRequiresDistanceOpenSkyAndUsableElytra() {
        assertTrue(FollowTraversal.shouldGlide(8.01, true, true));
        assertFalse(FollowTraversal.shouldGlide(8.0, true, true));
        assertFalse(FollowTraversal.shouldGlide(9.0, false, true));
        assertFalse(FollowTraversal.shouldGlide(9.0, true, false));
    }
}
