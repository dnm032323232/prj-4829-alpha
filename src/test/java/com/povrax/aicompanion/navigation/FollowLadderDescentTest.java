package com.povrax.aicompanion.navigation;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class FollowLadderDescentTest {
    @Test
    public void controlledDescentCentersHorizontallyWithoutJumpingUpward() {
        Vec3 velocity = FollowLadderDescent.controlledVelocity(new Vec3(1.0, 0.0, -2.0));
        assertEquals(0.2, velocity.x, 0.0);
        assertEquals(-0.15, velocity.y, 0.0);
        assertEquals(-0.4, velocity.z, 0.0);
        assertEquals(-0.15, FollowLadderDescent.controlledVelocity(Vec3.ZERO).y, 0.0);
    }
}
