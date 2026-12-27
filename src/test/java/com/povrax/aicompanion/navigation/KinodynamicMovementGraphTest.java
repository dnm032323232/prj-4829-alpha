package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class KinodynamicMovementGraphTest {
    private final KinodynamicMovementGraph graph = new KinodynamicMovementGraph();

    @Test
    public void standableNodesRequireSupportAndOpenBody() {
        VoxelWorldCache cache = flatCache();
        BlockPos from = new BlockPos(2, 2, 2);
        assertTrue(graph.isStandable(cache, from));
        int[] states = states(cache);
        states[index(2, 1, 2)] = VoxelWorldCache.OPEN;
        VoxelWorldCache unsupported = VoxelWorldCache.fromStates(new BlockPos(0, 0, 0),
                5, 5, 5, states);
        assertFalse(graph.isStandable(unsupported, from));
    }

    @Test
    public void parkourCrossesAnUnsupportedGapButNotAWall() {
        VoxelWorldCache flat = flatCache();
        int[] gapStates = states(flat);
        gapStates[index(2, 1, 2)] = VoxelWorldCache.OPEN;
        VoxelWorldCache gap = VoxelWorldCache.fromStates(new BlockPos(0, 0, 0),
                5, 5, 5, gapStates);
        List<KinodynamicMovementGraph.Move> moves = graph.neighbours(gap, new BlockPos(1, 2, 2));
        assertTrue(moves.stream().anyMatch(move -> move.parkour()
                && move.to().equals(new BlockPos(3, 2, 2))));

        int[] wallStates = states(flat);
        wallStates[index(2, 2, 2)] = VoxelWorldCache.SOLID;
        VoxelWorldCache wall = VoxelWorldCache.fromStates(new BlockPos(0, 0, 0),
                5, 5, 5, wallStates);
        assertFalse(graph.neighbours(wall, new BlockPos(1, 2, 2)).stream()
                .anyMatch(move -> move.to().equals(new BlockPos(3, 2, 2))));
    }

    private static int[] states(VoxelWorldCache source) {
        int[] result = new int[source.volume()];
        BlockPos origin = source.origin();
        for (int z = 0; z < 5; z++) {
            for (int y = 0; y < 5; y++) {
                for (int x = 0; x < 5; x++) {
                    result[index(x, y, z)] = source.state(origin.offset(x, y, z));
                }
            }
        }
        return result;
    }

    private static int index(int x, int y, int z) {
        return x + 5 * (y + 5 * z);
    }

    private static VoxelWorldCache flatCache() {
        int[] states = new int[125];
        for (int z = 0; z < 5; z++) {
            for (int y = 0; y < 5; y++) {
                for (int x = 0; x < 5; x++) {
                    boolean floor = y == 1;
                    boolean body = y == 2 || y == 3;
                    states[index(x, y, z)] = floor ? VoxelWorldCache.SOLID
                            : body ? VoxelWorldCache.OPEN : VoxelWorldCache.UNKNOWN;
                }
            }
        }
        return VoxelWorldCache.fromStates(new BlockPos(0, 0, 0), 5, 5, 5, states);
    }
}
