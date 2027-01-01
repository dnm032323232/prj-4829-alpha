package com.povrax.aicompanion.navigation.terrain;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TerrainMoveControlTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void shortGapSprintsInTakeoffWindowAndThroughoutAir() {
        assertTrue(TerrainMoveControl.shouldSprintGap(2, 0, false, 0.0));
        assertTrue(TerrainMoveControl.shouldSprintGap(2, 0, false, 0.9));
        assertFalse(TerrainMoveControl.shouldSprintGap(2, 0, false, 0.9001));
        assertTrue(TerrainMoveControl.shouldSprintGap(2, 0, true, 10.0));
        assertTrue(TerrainMoveControl.shouldSprintGap(3, 0, false, 10.0));
        assertFalse(TerrainMoveControl.shouldSprintGap(1, 0, true, 0.0));
        assertFalse(TerrainMoveControl.shouldSprintGap(2, 0, false, Double.NaN));
    }

    @Test
    public void ledgeTakeoffForcesSprintButCannotReviveRejectedDiagonal() {
        assertTrue(TerrainMoveControl.shouldSprintGap(2, 0, false, 10.0, true));
        assertFalse(TerrainMoveControl.shouldSprintGap(2, 0, false, 10.0, false));
        assertFalse(TerrainMoveControl.shouldSprintGap(2, 2, false, 0.0, true));
        assertFalse(TerrainMoveControl.shouldSprintGap(3, 1, false, 0.0, true));
    }

    @Test
    public void landingDampingRequiresCenterAndMinimumHeight() {
        BlockPos landing = new BlockPos(2, 64, 0);
        Vec3 center = landing.getCenter();
        assertTrue(TerrainMoveControl.shouldDampLanding(center, landing));
        assertTrue(TerrainMoveControl.shouldDampLanding(center.add(0.449, 0.0, 0.0), landing));
        assertFalse(TerrainMoveControl.shouldDampLanding(center.add(0.451, 0.0, 0.0), landing));
        assertFalse(TerrainMoveControl.shouldDampLanding(center.add(-0.5, 0.0, 0.0), landing));
        assertTrue(TerrainMoveControl.shouldDampLanding(
                new Vec3(center.x, landing.getY() - 0.15, center.z), landing));
        assertFalse(TerrainMoveControl.shouldDampLanding(
                new Vec3(center.x, landing.getY() - 0.1501, center.z), landing));
        assertFalse(TerrainMoveControl.shouldDampLanding(null, landing));
        assertFalse(TerrainMoveControl.shouldDampLanding(center, null));
    }
}
