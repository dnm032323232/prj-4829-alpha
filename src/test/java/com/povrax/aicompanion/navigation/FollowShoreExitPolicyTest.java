package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowShoreExitPolicyTest {
    @Test
    public void armingRequiresWaterDryTargetAndEitherExitProof() {
        assertTrue(FollowShoreExitPolicy.shouldArm(true, true, true, 20.0, false));
        assertTrue(FollowShoreExitPolicy.shouldArm(true, true, false, 4.5, true));
        assertFalse(FollowShoreExitPolicy.shouldArm(true, true, false, 4.5001, true));
        assertFalse(FollowShoreExitPolicy.shouldArm(true, true, false, 4.5, false));
        assertFalse(FollowShoreExitPolicy.shouldArm(false, true, true, 2.0, true));
        assertFalse(FollowShoreExitPolicy.shouldArm(true, false, true, 2.0, true));
    }

    @Test
    public void clearingRequiresDryGroundWithoutShoreWaterOrExplicitTargetClear() {
        assertTrue(FollowShoreExitPolicy.shouldClear(false, true, false, false, false));
        assertFalse(FollowShoreExitPolicy.shouldClear(false, false, false, false, false));
        assertTrue(FollowShoreExitPolicy.shouldClear(true, false, true, false, false));
        assertTrue(FollowShoreExitPolicy.shouldClear(true, false, false, true, false));
        assertFalse(FollowShoreExitPolicy.shouldClear(true, false, false, false, false));
        assertFalse(FollowShoreExitPolicy.shouldClear(false, true, false, false, true));
        assertTrue(FollowShoreExitPolicy.shouldClear(false, true, true, false, true));
        assertTrue(FollowShoreExitPolicy.shouldClear(false, true, false, true, true));
    }

    @Test
    public void shoreWaterProbeChecksFeetAndBlockBelow() {
        BlockPos feet = new BlockPos(0, 64, 0);
        assertTrue(FollowShoreExitPolicy.hasShoreWater(feet, pos -> pos.equals(feet)));
        assertTrue(FollowShoreExitPolicy.hasShoreWater(feet, pos -> pos.equals(feet.below())));
        assertFalse(FollowShoreExitPolicy.hasShoreWater(feet, pos -> false));
    }

    @Test
    public void latchPersistsUntilAnExplicitClearAndCanBeArmed() {
        assertTrue(FollowShoreExitPolicy.nextActive(true, false, false));
        assertFalse(FollowShoreExitPolicy.nextActive(true, true, false));
        assertTrue(FollowShoreExitPolicy.nextActive(false, false, true));
        assertFalse(FollowShoreExitPolicy.nextActive(false, false, false));
    }
}
