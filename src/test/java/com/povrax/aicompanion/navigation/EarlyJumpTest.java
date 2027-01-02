package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.navigation.terrain.TerrainMoveControl;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class EarlyJumpTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void risingStepsAndOneBlockGapsJumpBeforeTheEdge() {
        assertTrue(TerrainMoveControl.shouldEarlyJump(1, 1, 0, 1.0, 0.8));
        assertTrue(TerrainMoveControl.shouldEarlyJump(2, 0, 0, 0.0, 0.40));
        assertTrue(TerrainMoveControl.shouldEarlyJump(2, 1, 0, 1.0, 0.40));
        assertFalse(TerrainMoveControl.shouldEarlyJump(2, 0, 0, 0.0, 0.46));
        assertFalse(TerrainMoveControl.shouldEarlyJump(3, 0, 0, 0.0, 0.40));
    }

    @Test
    public void collisionStepUpBandIsInclusiveAndBounded() {
        assertTrue(TerrainMoveControl.shouldEarlyJump(1, 0, 0, 0.60, 0.80));
        assertTrue(TerrainMoveControl.shouldEarlyJump(1, 0, 0, 1.10, 0.80));
        assertFalse(TerrainMoveControl.shouldEarlyJump(1, 0, 0, 0.59, 0.80));
        assertFalse(TerrainMoveControl.shouldEarlyJump(1, 0, 0, 1.11, 0.80));
        assertFalse(TerrainMoveControl.shouldEarlyJump(0, 0, 0, 1.0, 0.80));
        assertFalse(TerrainMoveControl.shouldEarlyJump(1, 0, 0, 1.0, Double.NaN));
    }

    @Test
    public void earlyJumpKeepsOnlyUnguardedForwardMomentum() {
        assertTrue(FollowModule.earlyJumpMomentum(true, true, 1.0, false));
        assertFalse(FollowModule.earlyJumpMomentum(false, true, 1.0, false));
        assertFalse(FollowModule.earlyJumpMomentum(true, false, 1.0, false));
        assertFalse(FollowModule.earlyJumpMomentum(true, true, 0.1, false));
        assertFalse(FollowModule.earlyJumpMomentum(true, true, 1.0, true));
    }
}
