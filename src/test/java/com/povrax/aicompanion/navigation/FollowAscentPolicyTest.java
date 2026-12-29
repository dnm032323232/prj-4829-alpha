package com.povrax.aicompanion.navigation;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowAscentPolicyTest {
    @Test
    public void upwardPolicyUsesNaturalSpeedAndSuppressesVerticalInputPair() {
        Vec3 verticalUp = new Vec3(0.0, 1.0, 0.0);
        assertTrue(FollowAscentPolicy.isUpward(verticalUp));
        assertEquals(0.16, FollowAscentPolicy.verticalSpeed(verticalUp, 0.22), 0.0);
        assertEquals(0.0F, FollowAscentPolicy.forward(verticalUp, 1.0F), 0.0F);
        assertFalse(FollowAscentPolicy.sprinting(verticalUp, true));
        assertEquals(0.16, FollowAscentPolicy.limitRising(0.8), 0.0);
        assertEquals(0.1, FollowAscentPolicy.limitRising(0.1), 0.0);
        assertEquals(-0.2, FollowAscentPolicy.limitRising(-0.2), 0.0);

        Vec3 diagonalUp = new Vec3(1.0, 1.0, 0.0);
        assertEquals(1.0F, FollowAscentPolicy.forward(diagonalUp, 1.0F), 0.0F);
        assertEquals(0.16, FollowAscentPolicy.verticalSpeed(diagonalUp, 0.22), 0.0);
    }

    @Test
    public void downwardAndHorizontalFallbacksRemainUnchanged() {
        Vec3 down = new Vec3(0.0, -1.0, 0.0);
        assertFalse(FollowAscentPolicy.isUpward(down));
        assertEquals(-0.22, FollowAscentPolicy.verticalSpeed(down, -0.22), 0.0);
        assertTrue(FollowAscentPolicy.sprinting(down, true));
        assertEquals(1.0F, FollowAscentPolicy.forward(down, 1.0F), 0.0F);

        Vec3 horizontal = new Vec3(1.0, 0.0, 0.0);
        assertEquals(0.06, FollowAscentPolicy.verticalSpeed(horizontal, 0.06), 0.0);
        assertTrue(FollowAscentPolicy.sprinting(horizontal, true));
        assertEquals(1.0F, FollowAscentPolicy.forward(horizontal, 1.0F), 0.0F);
    }
}
