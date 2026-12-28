package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import org.junit.Test;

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
}
