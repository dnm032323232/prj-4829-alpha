package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import net.minecraft.core.BlockPos;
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
    public void ascentTargetSurvivesAirSurfacingAndUpwardIntent() {
        CompanionBlackboard board = new CompanionBlackboard();
        board.airSurfacing = true;
        assertTrue(FollowAscentPolicy.shouldRetainAscentTarget(board, Vec3.ZERO, Vec3.ZERO));
        board.airSurfacing = false;
        assertTrue(FollowAscentPolicy.shouldRetainAscentTarget(board, new Vec3(0.0, 0.02, 0.0), Vec3.ZERO));
        assertTrue(FollowAscentPolicy.shouldRetainAscentTarget(board, Vec3.ZERO, new Vec3(0.0, 0.06, 0.0)));
        assertFalse(FollowAscentPolicy.shouldRetainAscentTarget(board, Vec3.ZERO, new Vec3(0.0, 0.05, 0.0)));
        assertFalse(FollowAscentPolicy.shouldRetainAscentTarget(board, Vec3.ZERO, Vec3.ZERO));
        board.aiAscentTarget = new BlockPos(0, 65, 0);
        assertTrue(FollowAscentPolicy.shouldRetainAscentTarget(board, Vec3.ZERO, Vec3.ZERO, new BlockPos(0, 64, 0)));
    }

    @Test
    public void ceilingAscentRequiresDistanceBeyondFollowThreshold() {
        assertFalse(FollowAscentPolicy.shouldApplyCeilingAscent(5.5, 3.0));
        assertFalse(FollowAscentPolicy.shouldApplyCeilingAscent(4.0, 3.0));
        assertTrue(FollowAscentPolicy.shouldApplyCeilingAscent(5.51, 3.0));
        assertTrue(FollowAscentPolicy.shouldApplyCeilingAscent(1.0, Double.NaN));
        assertTrue(FollowAscentPolicy.shouldApplyCeilingAscent(1.0, Double.POSITIVE_INFINITY));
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
