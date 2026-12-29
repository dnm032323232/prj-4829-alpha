package com.povrax.aicompanion.navigation;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowLadderDescentTest {
    @Test
    public void descentRequiresLowerTargetAndUnreachableWalkingRoute() {
        assertFalse(FollowLadderDescent.isLowerTarget(64.0, 62.5));
        assertTrue(FollowLadderDescent.isLowerTarget(64.0, 62.49));
        assertTrue(FollowLadderDescent.shouldStart(64.0, 62.0, false));
        assertFalse(FollowLadderDescent.shouldStart(64.0, 62.0, true));
        assertFalse(FollowLadderDescent.shouldStart(64.0, 66.0, false));
    }

    @Test
    public void controlledDescentCentersHorizontallyWithoutJumpingUpward() {
        Vec3 velocity = FollowLadderDescent.controlledVelocity(new Vec3(1.0, 0.0, -2.0));
        assertEquals(0.2, velocity.x, 0.0);
        assertEquals(-0.15, velocity.y, 0.0);
        assertEquals(-0.4, velocity.z, 0.0);
        assertEquals(-0.15, FollowLadderDescent.controlledVelocity(Vec3.ZERO).y, 0.0);
    }
}
