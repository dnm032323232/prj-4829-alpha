package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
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

    @Test
    public void threeBlockFlatJumpAndLandingSafetyAreEnforced() {
        VoxelWorldCache flat = flatCache();
        BlockPos from = new BlockPos(0, 2, 2);
        assertTrue(graph.neighbours(flat, from).stream().anyMatch(move -> move.parkour()
                && move.to().equals(new BlockPos(3, 2, 2))));

        int[] blockedStates = states(flat);
        blockedStates[index(4, 2, 2)] = VoxelWorldCache.SOLID;
        VoxelWorldCache blocked = VoxelWorldCache.fromStates(new BlockPos(0, 0, 0),
                5, 5, 5, blockedStates);
        assertFalse(KinodynamicMovementGraph.landingClear(blocked, new BlockPos(3, 2, 2),
                new int[]{1, 0}));
    }

    @Test
    public void wallPenaltyIsAddedWithoutChangingBaseCost() {
        VoxelWorldCache flat = flatCache();
        int[] wallStates = states(flat);
        wallStates[index(3, 2, 2)] = VoxelWorldCache.SOLID;
        VoxelWorldCache wall = VoxelWorldCache.fromStates(new BlockPos(0, 0, 0),
                5, 5, 5, wallStates);
        BlockPos from = new BlockPos(1, 2, 2);
        BlockPos to = new BlockPos(2, 2, 2);
        KinodynamicMovementGraph.Move move = graph.neighbours(wall, from).stream()
                .filter(candidate -> !candidate.parkour() && candidate.to().equals(to))
                .findFirst().orElseThrow();
        assertEquals(graph.cost(from, to, false) + KinodynamicMovementGraph.WALL_PENALTY,
                move.cost(), 0.000001);
    }

    @Test
    public void ascentAndFlatJumpPredicatesUseBlockDistance() {
        BlockPos from = new BlockPos(1, 2, 2);
        assertTrue(KinodynamicMovementGraph.isParkourAscent(from, new BlockPos(3, 3, 2)));
        assertFalse(KinodynamicMovementGraph.isParkourAscent(from, new BlockPos(5, 3, 2)));
        assertTrue(KinodynamicMovementGraph.isFlatThreeBlockJump(from, new BlockPos(4, 2, 2)));
        assertFalse(KinodynamicMovementGraph.isFlatThreeBlockJump(from, new BlockPos(4, 3, 2)));
    }

    @Test
    public void highCollisionWallCannotBeUsedAsAJumpLanding() {
        VoxelWorldCache flat = flatCache();
        int[] states = states(flat);
        double[] min = new double[states.length];
        double[] max = new double[states.length];
        Arrays.fill(min, Double.NaN);
        Arrays.fill(max, Double.NaN);
        for (int i = 0; i < states.length; i++) {
            if (states[i] == VoxelWorldCache.SOLID || states[i] == VoxelWorldCache.HAZARD) {
                min[i] = 0.0;
                max[i] = 1.0;
            }
        }
        int wall = index(2, 1, 2);
        max[wall] = 1.5;
        VoxelWorldCache highWall = VoxelWorldCache.fromGeometry(new BlockPos(0, 0, 0),
                5, 5, 5, states, min, max);
        assertFalse(graph.isStandable(highWall, new BlockPos(2, 2, 2)));
        assertTrue(graph.isStandable(flat, new BlockPos(2, 2, 2)));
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
