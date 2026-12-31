package com.povrax.aicompanion.navigation.terrain;

import com.povrax.aicompanion.navigation.terrain.DiagonalStepEvaluator.Edge;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public class StepAndParkourEvaluatorTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void cardinalTraverseHandlesHeightChangesAndCosts() {
        BlockPos from = new BlockPos(0, 64, 0);
        for (int dy = -1; dy <= 1; dy++) {
            BlockPos to = from.offset(1, dy, 0);
            TerrainContextTest.FakeAccess access = new TerrainContextTest.FakeAccess()
                    .solid(from.below(), to.below());
            Edge edge = StepAndParkourEvaluator.traverse(access, from, 1, 0, dy);
            assertNotNull(edge);
            double expected = TerrainContext.WALK_ONE_BLOCK_COST;
            if (dy > 0) expected += TerrainContext.JUMP_ONE_BLOCK_COST;
            if (dy < 0) {
                expected += Math.max(TerrainContext.FALL_N_BLOCKS_COST[1],
                        TerrainContext.CENTER_AFTER_FALL_COST);
            }
            expected += TerrainContext.avoidanceCost(access, to);
            assertEquals(expected, edge.cost(), 0.000001);
        }
    }

    @Test
    public void parkourValidatesGapHeadroomAndLanding() {
        BlockPos from = new BlockPos(0, 64, 0);
        BlockPos to = from.offset(2, 0, 0);
        TerrainContextTest.FakeAccess open = new TerrainContextTest.FakeAccess()
                .solid(from.below(), to.below());
        Edge edge = StepAndParkourEvaluator.parkour(open, from, 1, 0, 2, 0);
        assertNotNull(edge);
        assertEquals(TerrainContext.WALK_ONE_BLOCK_COST * 2.0, edge.cost(), 0.000001);
        assertNull(StepAndParkourEvaluator.parkour(new TerrainContextTest.FakeAccess()
                .solid(from.below(), to.below()).blocked(from.east()), from, 1, 0, 2, 0));
        assertNull(StepAndParkourEvaluator.parkour(new TerrainContextTest.FakeAccess()
                .solid(from.below()), from, 1, 0, 2, 0));
        assertNull(StepAndParkourEvaluator.parkour(new TerrainContextTest.FakeAccess()
                .solid(from.below(), to.below()).solid(from.above(2)), from, 1, 0, 2, 0));
        assertNull(StepAndParkourEvaluator.parkour(new TerrainContextTest.FakeAccess()
                .solid(from.below(), to.below(), from.east().below()), from, 1, 0, 2, 0));
    }

    @Test
    public void parkourCostsAndDiagonalShouldersAreEnforced() {
        BlockPos from = new BlockPos(0, 64, 0);
        BlockPos four = from.offset(4, 0, 0);
        TerrainContextTest.FakeAccess flat = new TerrainContextTest.FakeAccess()
                .solid(from.below(), four.below());
        Edge flatEdge = StepAndParkourEvaluator.parkour(flat, from, 1, 0, 4, 0);
        assertNotNull(flatEdge);
        assertEquals(TerrainContext.SPRINT_ONE_BLOCK_COST * 4.0, flatEdge.cost(), 0.000001);

        BlockPos rising = from.offset(2, 1, 0);
        TerrainContextTest.FakeAccess ascend = new TerrainContextTest.FakeAccess()
                .solid(from.below(), rising.below());
        Edge risingEdge = StepAndParkourEvaluator.parkour(ascend, from, 1, 0, 2, 1);
        assertNotNull(risingEdge);
        assertEquals(TerrainContext.WALK_ONE_BLOCK_COST * 2.0 + TerrainContext.JUMP_ONE_BLOCK_COST,
                risingEdge.cost(), 0.000001);

        BlockPos diagonalTo = from.offset(2, 0, 1);
        TerrainContextTest.FakeAccess diagonal = new TerrainContextTest.FakeAccess()
                .solid(from.below(), diagonalTo.below());
        assertNotNull(StepAndParkourEvaluator.diagonalLeap(diagonal, from, 2, 1, 0));
        assertNull(StepAndParkourEvaluator.diagonalLeap(new TerrainContextTest.FakeAccess()
                .solid(from.below(), diagonalTo.below()).blocked(from.east()), from, 2, 1, 0));

        BlockPos risingDiagonal = from.offset(2, 1, 1);
        TerrainContextTest.FakeAccess risingAccess = new TerrainContextTest.FakeAccess()
                .solid(from.below(), risingDiagonal.below());
        assertNotNull(StepAndParkourEvaluator.diagonalLeap(risingAccess, from, 2, 1, 1));
    }

    @Test
    public void sprintCostsAndHazardousLandingSupportAreValidated() {
        BlockPos from = new BlockPos(0, 64, 0), to = from.offset(2, 0, 0);
        TerrainContextTest.FakeAccess access = new TerrainContextTest.FakeAccess()
                .solid(from.below(), to.below());
        Edge walking = StepAndParkourEvaluator.parkour(access, from, 1, 0, 2, 0, false);
        Edge sprinting = StepAndParkourEvaluator.parkour(access, from, 1, 0, 2, 0, true);
        assertNotNull(walking);
        assertNotNull(sprinting);
        assertEquals(TerrainContext.WALK_ONE_BLOCK_COST * 2.0, walking.cost(), 0.000001);
        assertEquals(TerrainContext.SPRINT_ONE_BLOCK_COST * 2.0, sprinting.cost(), 0.000001);
        TerrainContextTest.FakeAccess hazard = new TerrainContextTest.FakeAccess()
                .solid(from.below()).state(to.below(), Blocks.LAVA.defaultBlockState());
        assertNull(StepAndParkourEvaluator.parkour(hazard, from, 1, 0, 2, 0));
    }

    @Test
    public void signedDiagonalLeapsCheckLandingShoulders() {
        BlockPos from = new BlockPos(0, 64, 0);
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) {
            BlockPos to = from.offset(2 * sx, 0, sz);
            TerrainContextTest.FakeAccess access = new TerrainContextTest.FakeAccess()
                    .solid(from.below(), to.below());
            assertNotNull(StepAndParkourEvaluator.diagonalLeap(access, from, 2 * sx, sz, 0));
            BlockPos landingShoulder = to.offset(0, 0, -sz);
            assertNull(StepAndParkourEvaluator.diagonalLeap(new TerrainContextTest.FakeAccess()
                    .solid(from.below(), to.below()).blocked(landingShoulder), from, 2 * sx, sz, 0));
        }
    }

    @Test
    public void unsupportedOffsetsAreRejected() {
        BlockPos from = new BlockPos(0, 64, 0);
        TerrainContextTest.FakeAccess access = new TerrainContextTest.FakeAccess();
        assertNull(StepAndParkourEvaluator.parkour(access, from, 1, 0, 1, 0));
        assertNull(StepAndParkourEvaluator.parkour(access, from, 1, 0, 5, 0));
        assertNull(StepAndParkourEvaluator.diagonalLeap(access, from, 1, 1, 0));
        assertNull(StepAndParkourEvaluator.diagonalLeap(access, from, 3, 1, 0));
    }
}
