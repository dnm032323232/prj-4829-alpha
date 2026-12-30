package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowShoreExitPolicyTest {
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
    public void shallowShoreRequiresWaterSurfaceAndSolidBottom() {
        assertTrue(FollowShoreExitPolicy.isShallowShore(true, false, true));
        assertFalse(FollowShoreExitPolicy.isShallowShore(false, false, true));
        assertFalse(FollowShoreExitPolicy.isShallowShore(true, true, true));
        assertFalse(FollowShoreExitPolicy.isShallowShore(true, false, false));
    }

    @Test
    public void shallowArmingRequiresWaterDryTargetAndShallowWater() {
        assertTrue(FollowShoreExitPolicy.shouldArmShallowShore(true, true, true));
        assertFalse(FollowShoreExitPolicy.shouldArmShallowShore(false, true, true));
        assertFalse(FollowShoreExitPolicy.shouldArmShallowShore(true, false, true));
        assertFalse(FollowShoreExitPolicy.shouldArmShallowShore(true, true, false));
    }

    @Test
    public void ceilingContactWithSubmergedFeetIsNeverDryLand() {
        assertFalse(FollowShoreExitPolicy.isTargetOnDryLand(null, null));
        assertTrue(FollowShoreExitPolicy.isTargetOnDryLand(false, false, false));
        assertFalse(FollowShoreExitPolicy.isTargetOnDryLand(true, false, false));
        assertFalse(FollowShoreExitPolicy.isTargetOnDryLand(false, true, false));
        assertFalse(FollowShoreExitPolicy.isTargetOnDryLand(false, false, true));
        assertTrue(FollowShoreExitPolicy.isTargetInWater(false, false, true));
        assertTrue(FollowShoreExitPolicy.isTargetUnderwater(false, false, true));
        assertFalse(FollowShoreExitPolicy.isTargetUnderwater(true, false, true));
        assertFalse(FollowShoreExitPolicy.isTargetUnderwater(false, false, false));
        assertTrue(FollowShoreExitPolicy.isTargetUnderwater(false, true, false));
    }

    @Test
    public void latchPersistsUntilAnExplicitClearAndCanBeArmed() {
        assertTrue(FollowShoreExitPolicy.nextActive(true, false, false));
        assertFalse(FollowShoreExitPolicy.nextActive(true, true, false));
        assertTrue(FollowShoreExitPolicy.nextActive(false, false, true));
        assertFalse(FollowShoreExitPolicy.nextActive(false, false, false));
    }
}
