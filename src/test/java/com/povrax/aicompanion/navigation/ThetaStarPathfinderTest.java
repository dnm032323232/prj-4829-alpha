package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import org.junit.Test;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class ThetaStarPathfinderTest {

    @Test
    public void distantGoalIsSplicedInsideFourteenToSixteenBlocks() {
        VoxelWorldCache cache = flatCache(40);
        ThetaStarPathfinder pathfinder = new ThetaStarPathfinder();
        BlockPos start = new BlockPos(5, 2, 2);
        BlockPos goal = new BlockPos(35, 2, 2);
        BlockPos segment = pathfinder.segmentGoal(cache, start, goal, 15);
        assertNotNull(segment);
        double distance = Math.sqrt((segment.getX() - start.getX()) * (double) (segment.getX() - start.getX())
                + (segment.getZ() - start.getZ()) * (double) (segment.getZ() - start.getZ()));
        assertTrue(distance >= ThetaStarPathfinder.MIN_SEGMENT_BLOCKS);
        assertTrue(distance <= ThetaStarPathfinder.MAX_SEGMENT_BLOCKS);
    }

    private static VoxelWorldCache flatCache(int sizeX) {
        int[] states = new int[sizeX * 5 * 5];
        for (int z = 0; z < 5; z++) {
            for (int y = 0; y < 5; y++) {
                for (int x = 0; x < sizeX; x++) {
                    int index = x + sizeX * (y + 5 * z);
                    states[index] = y == 1 ? VoxelWorldCache.SOLID
                            : y == 2 || y == 3 ? VoxelWorldCache.OPEN : VoxelWorldCache.UNKNOWN;
                }
            }
        }
        return VoxelWorldCache.fromStates(new BlockPos(0, 0, 0), sizeX, 5, 5, states);
    }
}
