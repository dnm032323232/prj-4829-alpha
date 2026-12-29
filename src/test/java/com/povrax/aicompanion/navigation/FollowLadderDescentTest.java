package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.Set;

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
    public void safeGroundSkipsClimbableCollisionAndFindsTheLadderBase() {
        BlockPos top = new BlockPos(0, 66, 0);
        BlockPos ground = new BlockPos(0, 63, 0);
        Set<BlockPos> ladder = Set.of(new BlockPos(0, 64, 0), new BlockPos(0, 65, 0),
                new BlockPos(0, 66, 0));
        double safeY = FollowLadderDescent.safeGroundY(top, -64,
                pos -> pos.equals(ground) || ladder.contains(pos), ladder::contains,
                pos -> !pos.equals(ground));
        assertEquals(64.0, safeY, 0.0);
        assertEquals(-64.0, FollowLadderDescent.safeGroundY(top, -64,
                pos -> false, pos -> false, pos -> true), 0.0);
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
