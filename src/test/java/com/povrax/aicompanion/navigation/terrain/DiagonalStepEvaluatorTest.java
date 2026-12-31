package com.povrax.aicompanion.navigation.terrain;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class DiagonalStepEvaluatorTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void flatAndSprintCostsUseDiagonalDistance() {
        BlockPos from = new BlockPos(0, 64, 0);
        BlockPos to = from.offset(1, 0, 1);
        TerrainContextTest.FakeAccess access = openWorld(from, to);
        DiagonalStepEvaluator.Edge walking = DiagonalStepEvaluator.evaluate(access, from, 1, 1, 0);
        DiagonalStepEvaluator.Edge sprinting = DiagonalStepEvaluator.evaluate(access, from, 1, 1, 0, true);
        assertNotNull(walking);
        assertNotNull(sprinting);
        assertEquals(TerrainContext.WALK_ONE_BLOCK_COST * Math.sqrt(2.0), walking.cost(), 0.000001);
        assertEquals(TerrainContext.SPRINT_ONE_BLOCK_COST * Math.sqrt(2.0), sprinting.cost(), 0.000001);
        assertEquals(TerrainContext.COST_INF,
                DiagonalStepEvaluator.cost(access, from, from.offset(2, 0, 1)), 0.0);
    }

    @Test
    public void heightChangesUseJumpAndFallCosts() {
        BlockPos from = new BlockPos(0, 64, 0);
        for (int dy = -1; dy <= 1; dy++) {
            BlockPos to = from.offset(1, dy, 1);
            DiagonalStepEvaluator.Edge edge = DiagonalStepEvaluator.evaluate(
                    openWorld(from, to), from, 1, 1, dy);
            assertNotNull(edge);
            double expected = TerrainContext.WALK_ONE_BLOCK_COST * Math.sqrt(2.0);
            if (dy > 0) expected += TerrainContext.JUMP_ONE_BLOCK_COST;
            if (dy < 0) {
                expected += Math.max(TerrainContext.FALL_N_BLOCKS_COST[1],
                        TerrainContext.CENTER_AFTER_FALL_COST);
            }
            assertEquals(expected, edge.cost(), 0.000001);
        }
    }

    @Test
    public void everyShoulderFailureRejectsAtBothHeights() {
        BlockPos from = new BlockPos(0, 64, 0);
        for (int dx : new int[]{-1, 1}) for (int dz : new int[]{-1, 1}) for (int dy : new int[]{-1, 0, 1}) {
            BlockPos to = from.offset(dx, dy, dz);
            BlockPos[] shoulders = {from.offset(dx, 0, 0), from.offset(0, 0, dz)};
            for (BlockPos shoulder : shoulders) for (int y : new int[]{from.getY(), to.getY()}) {
                BlockPos feet = new BlockPos(shoulder.getX(), y, shoulder.getZ());
                for (int head = 0; head <= 1; head++) {
                    TerrainContextTest.FakeAccess access = openWorld(from, to);
                    access.blocked(head == 0 ? feet : feet.above());
                    assertNull(DiagonalStepEvaluator.evaluate(access, from, dx, dz, dy));
                }
            }
        }
    }

    @Test
    public void generatorOmitsBlockedAndUnsupportedEdges() {
        BlockPos from = new BlockPos(0, 64, 0);
        BlockPos to = from.offset(1, 0, 1);
        TerrainContextTest.FakeAccess access = openWorld(from, to);
        assertTrue(DiagonalStepEvaluator.neighbors(access, from).stream()
                .anyMatch(edge -> edge.to().equals(to)));
        access.blocked(from.east());
        assertFalse(DiagonalStepEvaluator.neighbors(access, from).stream()
                .anyMatch(edge -> edge.to().equals(to)));
        TerrainContextTest.FakeAccess unsupported = new TerrainContextTest.FakeAccess().solid(from.below());
        assertNull(DiagonalStepEvaluator.evaluate(unsupported, from, 1, 1, 0));
        assertNull(DiagonalStepEvaluator.evaluate(openWorld(from, to), from, 2, 1, 0));
    }

    private static TerrainContextTest.FakeAccess openWorld(BlockPos from, BlockPos to) {
        return new TerrainContextTest.FakeAccess().solid(from.below(), to.below());
    }
}
