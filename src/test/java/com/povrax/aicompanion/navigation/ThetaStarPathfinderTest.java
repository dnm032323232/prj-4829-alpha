package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ThetaStarPathfinderTest {

    @Test
    public void shortRouteTargetsTheActualStandableGoal() {
        VoxelWorldCache cache = flatCache(60);
        ThetaStarPathfinder pathfinder = new ThetaStarPathfinder();
        BlockPos start = new BlockPos(5, 2, 2);
        BlockPos goal = new BlockPos(45, 2, 2);
        assertEquals(goal, pathfinder.segmentGoal(cache, start, goal));
        assertEquals(goal, pathfinder.segmentGoal(cache, start, goal, 15));
    }

    @Test
    public void distantRouteUsesAReachableTwentyFourBlockSegment() {
        VoxelWorldCache cache = flatCache(60);
        ThetaStarPathfinder pathfinder = new ThetaStarPathfinder();
        BlockPos start = new BlockPos(5, 2, 2);
        BlockPos goal = new BlockPos(55, 2, 2);
        BlockPos segment = pathfinder.segmentGoal(cache, start, goal);
        assertNotNull(segment);
        double distance = Math.sqrt((segment.getX() - start.getX()) * (double) (segment.getX() - start.getX())
                + (segment.getZ() - start.getZ()) * (double) (segment.getZ() - start.getZ()));
        assertTrue(Math.abs(distance - ThetaStarPathfinder.SEGMENT_BLOCKS) <= 1.0);
        assertTrue(segment.getX() < goal.getX());
    }

    @Test
    public void shortRouteDoesNotReplaceAnUnstandableGoalWithASegment() {
        VoxelWorldCache cache = flatCache(60);
        ThetaStarPathfinder pathfinder = new ThetaStarPathfinder();
        assertNull(pathfinder.segmentGoal(cache, new BlockPos(5, 2, 2), new BlockPos(20, 1, 2)));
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
