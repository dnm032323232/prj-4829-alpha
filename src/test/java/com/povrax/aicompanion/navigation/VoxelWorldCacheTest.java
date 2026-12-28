package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class VoxelWorldCacheTest {

    @Test
    public void packsFourTwoBitStatesPerByte() {
        VoxelWorldCache cache = VoxelWorldCache.fromStates(new BlockPos(0, 0, 0), 2, 2, 2,
                0, 1, 2, 3, 1, 1, 2, 0);
        assertEquals(2, cache.packedByteCount());
        assertEquals(VoxelWorldCache.UNKNOWN, cache.state(new BlockPos(0, 0, 0)));
        assertTrue(cache.isOpen(new BlockPos(1, 0, 0)));
        assertTrue(cache.isSolid(new BlockPos(0, 1, 0)));
        assertTrue(cache.isHazard(new BlockPos(1, 1, 0)));
        assertTrue(cache.isOpen(new BlockPos(0, 0, 1)));
        assertEquals(VoxelWorldCache.UNKNOWN, cache.state(new BlockPos(20, 20, 20)));
        assertFalse(cache.isOpen(new BlockPos(20, 20, 20)));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsValuesOutsideTwoBits() {
        VoxelWorldCache.fromStates(new BlockPos(0, 0, 0), 1, 1, 1, 4);
    }

    @Test
    public void collisionBoundsDetermineFloorAndBodyClearance() {
        VoxelWorldCache clear = geometryCache(1.0, Double.NaN);
        BlockPos floor = new BlockPos(1, 1, 1);
        assertEquals(2.0, clear.floorTopY(floor), 0.0);
        assertTrue(clear.isPassable(new BlockPos(1, 2, 1), 2.0));
        assertFalse(clear.isUnjumpableWall(floor));

        VoxelWorldCache blocked = geometryCache(1.0, 1.0);
        assertFalse(blocked.isPassable(new BlockPos(1, 2, 1), 2.0));
        VoxelWorldCache high = geometryCache(1.5, Double.NaN);
        assertTrue(high.isUnjumpableWall(floor));
    }

    private static VoxelWorldCache geometryCache(double floorMax, double bodyMax) {
        int[] states = new int[3 * 5 * 3];
        double[] min = new double[states.length];
        double[] max = new double[states.length];
        Arrays.fill(min, Double.NaN);
        Arrays.fill(max, Double.NaN);
        set(states, min, max, 1, 1, 1, VoxelWorldCache.SOLID, 0.0, floorMax);
        set(states, min, max, 1, 2, 1,
                Double.isNaN(bodyMax) ? VoxelWorldCache.OPEN : VoxelWorldCache.SOLID,
                0.0, bodyMax);
        set(states, min, max, 1, 3, 1, VoxelWorldCache.OPEN, Double.NaN, Double.NaN);
        return VoxelWorldCache.fromGeometry(new BlockPos(0, 0, 0), 3, 5, 3, states, min, max);
    }

    private static void set(int[] states, double[] min, double[] max, int x, int y, int z,
                            int state, double minY, double maxY) {
        int index = x + 3 * (y + 5 * z);
        states[index] = state;
        min[index] = minY;
        max[index] = maxY;
    }
}
