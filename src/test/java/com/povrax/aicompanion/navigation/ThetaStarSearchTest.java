package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ThetaStarSearchTest {
    private final ThetaStarSearch search = new ThetaStarSearch();

    @Test
    public void clearRouteIsSplicedToAnyAngleDirectPath() {
        VoxelWorldCache cache = flatCache();
        BlockPos start = new BlockPos(1, 2, 3);
        BlockPos goal = new BlockPos(5, 2, 3);
        ThetaStarSearch.Result result = search.search(cache, start, goal);
        assertEquals(2, result.path().size());
        assertEquals(start, result.path().get(0));
        assertEquals(goal, result.path().get(1));
        assertEquals(goal, result.bestSoFar());
    }

    @Test
    public void coefficientScoresKeepHeuristicAndGSeparate() {
        assertEquals(0.01, ThetaStarSearch.MIN_IMPROVEMENT, 0.0);
        assertEquals(7, ThetaStarSearch.COEFFICIENTS.length);
        assertEquals(10.0 + 6.0 / 1.5, ThetaStarSearch.score(10.0, 6.0, 0), 0.000001);
        assertEquals(10.0 + 6.0 / 10.0, ThetaStarSearch.score(10.0, 6.0, 6), 0.000001);
        assertEquals(3_000, ThetaStarSearch.MAX_EXPANSIONS);
        assertEquals(48, ThetaStarSearch.SEARCH_RADIUS);
        assertTrue(ThetaStarSearch.withinSearchRadius(new BlockPos(0, 0, 0), new BlockPos(48, 0, 0)));
        assertFalse(ThetaStarSearch.withinSearchRadius(new BlockPos(0, 0, 0), new BlockPos(49, 0, 0)));
    }

    @Test
    public void lineOfSightRejectsSolidBodyVoxel() {
        VoxelWorldCache flat = flatCache();
        int[] states = states(flat);
        states[index(3, 2, 3)] = VoxelWorldCache.SOLID;
        VoxelWorldCache blocked = VoxelWorldCache.fromStates(new BlockPos(0, 0, 0),
                7, 5, 7, states);
        assertFalse(search.hasLineOfSight(blocked, new BlockPos(1, 2, 3), new BlockPos(5, 2, 3)));
        assertTrue(search.hasLineOfSight(flat, new BlockPos(1, 2, 3), new BlockPos(5, 2, 3)));
    }

    @Test
    public void flatLineOfSightUsesHalfBlockStandableCorners() {
        assertEquals(0.48, ThetaStarSearch.LOS_CORNER_RADIUS, 0.0);
        VoxelWorldCache flat = flatCache();
        int[] states = states(flat);
        states[index(0, 1, 2)] = VoxelWorldCache.OPEN;
        VoxelWorldCache cornerHole = VoxelWorldCache.fromStates(new BlockPos(0, 0, 0),
                7, 5, 7, states);
        assertFalse(search.hasLineOfSight(cornerHole, new BlockPos(1, 2, 3), new BlockPos(5, 2, 3)));
        assertTrue(search.hasLineOfSight(flat, new BlockPos(1, 2, 3), new BlockPos(5, 2, 3)));
    }

    private static int[] states(VoxelWorldCache source) {
        int[] result = new int[source.volume()];
        for (int z = 0; z < 7; z++) {
            for (int y = 0; y < 5; y++) {
                for (int x = 0; x < 7; x++) {
                    result[index(x, y, z)] = source.state(source.origin().offset(x, y, z));
                }
            }
        }
        return result;
    }

    private static int index(int x, int y, int z) {
        return x + 7 * (y + 5 * z);
    }

    private static VoxelWorldCache flatCache() {
        int[] states = new int[7 * 5 * 7];
        for (int z = 0; z < 7; z++) {
            for (int y = 0; y < 5; y++) {
                for (int x = 0; x < 7; x++) {
                    states[index(x, y, z)] = y == 1 ? VoxelWorldCache.SOLID
                            : y == 2 || y == 3 ? VoxelWorldCache.OPEN : VoxelWorldCache.UNKNOWN;
                }
            }
        }
        return VoxelWorldCache.fromStates(new BlockPos(0, 0, 0), 7, 5, 7, states);
    }
}
