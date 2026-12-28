package com.povrax.aicompanion.navigation;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class FollowPathEvaluatorTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void closedTrapdoorsRequireFallbackAndExcludeIron() {
        BlockState wooden = Blocks.OAK_TRAPDOOR.defaultBlockState();
        BlockState iron = Blocks.IRON_TRAPDOOR.defaultBlockState();
        assertEquals(PathType.BLOCKED, FollowPathEvaluator.closedBlockType(wooden, false));
        assertEquals(PathType.BLOCKED, FollowPathEvaluator.closedBlockType(iron, false));
        assertEquals(PathType.BLOCKED, FollowPathEvaluator.closedBlockType(iron, true));
        assertEquals(PathType.WALKABLE_DOOR, FollowPathEvaluator.closedBlockType(wooden, true));
    }

    @Test
    public void closedFenceGatesUseTheSameHandOpenableFallback() {
        BlockState gate = Blocks.OAK_FENCE_GATE.defaultBlockState();
        assertEquals(PathType.BLOCKED, FollowPathEvaluator.closedBlockType(gate, false));
        assertEquals(PathType.WALKABLE_DOOR, FollowPathEvaluator.closedBlockType(gate, true));
        assertNull(FollowPathEvaluator.closedBlockType(gate.setValue(FenceGateBlock.OPEN, true), true));
    }
}
