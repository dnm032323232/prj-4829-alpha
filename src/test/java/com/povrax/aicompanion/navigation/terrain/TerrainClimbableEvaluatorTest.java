package com.povrax.aicompanion.navigation.terrain;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TerrainClimbableEvaluatorTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void climbablePolicyRecognizesVinesAndLaddersButNotStone() {
        assertTrue(ClimbableBlockPolicy.isClimbable(Blocks.VINE.defaultBlockState()));
        assertTrue(ClimbableBlockPolicy.isClimbable(Blocks.CAVE_VINES.defaultBlockState()));
        assertTrue(ClimbableBlockPolicy.isClimbable(Blocks.LADDER.defaultBlockState()));
        assertTrue(ClimbableBlockPolicy.isClimbable(Blocks.SCAFFOLDING.defaultBlockState()));
        assertFalse(ClimbableBlockPolicy.isClimbable(Blocks.STONE.defaultBlockState()));
    }

    @Test
    public void vineColumnConnectsGroundVerticalClimbAndPlatform() {
        BlockPos start = new BlockPos(0, 64, 0), vine = start.east(), top = vine.above(), goal = top.east();
        TerrainContextTest.FakeAccess access = new TerrainContextTest.FakeAccess()
                .solid(start.below(), goal.below())
                .state(vine, Blocks.VINE.defaultBlockState())
                .state(top, Blocks.VINE.defaultBlockState());
        assertTrue(TerrainContext.canStand(access, vine));
        assertTrue(TerrainContext.canStand(access, top));
        assertTrue(TerrainClimbableEvaluator.isClimbableEdge(access, start, vine));
        assertTrue(TerrainClimbableEvaluator.isClimbableEdge(access, vine, top));
        assertTrue(TerrainClimbableEvaluator.isClimbableEdge(access, top, goal));
        List<BlockPos> route = TerrainAStarPathfinder.findPath(access, start, goal);
        if (!route.equals(List.of(start, vine, top, goal))) throw new RuntimeException("expected: vine route; actual=" + route);
    }

    @Test
    public void ordinaryAdjacentBlocksDoNotCreateClimbableEdges() {
        BlockPos start = new BlockPos(0, 64, 0), next = start.east();
        TerrainContextTest.FakeAccess access = new TerrainContextTest.FakeAccess().solid(start.below(), next.below());
        assertFalse(TerrainClimbableEvaluator.isClimbableEdge(access, start, next));
        assertTrue(TerrainClimbableEvaluator.neighbors(access, start).isEmpty());
    }
}
