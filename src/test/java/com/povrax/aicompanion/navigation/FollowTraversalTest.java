package com.povrax.aicompanion.navigation;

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
    public void glidingRequiresDistanceOpenSkyAndUsableElytra() {
        assertTrue(FollowTraversal.shouldGlide(8.01, true, true));
        assertFalse(FollowTraversal.shouldGlide(8.0, true, true));
        assertFalse(FollowTraversal.shouldGlide(9.0, false, true));
        assertFalse(FollowTraversal.shouldGlide(9.0, true, false));
    }
}
