package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.Set;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowWaterShoreExitTest {
    @Test
    public void groundedShoreExitRequiresDryGroundedTargetAndIgnoresRouteEmptiness() {
        BlockPos next = new BlockPos(1, 64, 0);
        assertTrue(FollowWaterController.shouldGroundedShoreExit(true, true, 20.0, false, null, false));
        assertFalse(FollowWaterController.shouldGroundedShoreExit(false, true, 4.5, true, null, true));
        assertTrue(FollowWaterController.shouldGroundedShoreExit(true, false, 4.5, true, null, true));
        assertTrue(FollowWaterController.shouldGroundedShoreExit(true, false, 4.5, false, null, true));
        assertFalse(FollowWaterController.shouldGroundedShoreExit(true, false, 4.51, true, null, true));
        assertTrue(FollowWaterController.shouldGroundedShoreExit(true, false, 4.5, false, next, true));
        assertFalse(FollowWaterController.shouldGroundedShoreExit(true, false, 4.5, true, null, false));
    }

    @Test
    public void groundProbeUsesForwardNeighborsIncludingRaisedShoreStep() {
        BlockPos origin = new BlockPos(0, 64, 0);
        Vec3 self = origin.getCenter();
        Vec3 diagonal = new Vec3(3.0, 64.5, 4.0);
        Set<BlockPos> eastGround = Set.of(origin.offset(1, 0, 0).below());
        assertTrue(FollowWaterController.hasGroundTowardTarget(origin, self, diagonal, eastGround::contains));
        Set<BlockPos> raisedEastGround = Set.of(origin.offset(1, 0, 0).above());
        assertTrue(FollowWaterController.hasGroundTowardTarget(origin, self, diagonal, raisedEastGround::contains));
        Set<BlockPos> southGround = Set.of(origin.offset(0, 0, 1).below());
        assertTrue(FollowWaterController.hasGroundTowardTarget(origin, self, diagonal, southGround::contains));
        Set<BlockPos> diagonalGround = Set.of(origin.offset(1, 0, 1).below());
        assertTrue(FollowWaterController.hasGroundTowardTarget(origin, self, diagonal, diagonalGround::contains));
        assertFalse(FollowWaterController.hasGroundTowardTarget(origin, self,
                new Vec3(-3.0, 64.5, 4.0), eastGround::contains));
    }
}
