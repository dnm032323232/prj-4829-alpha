package com.povrax.aicompanion.navigation;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowLadderTrapdoorTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void openWoodenTrapdoorContinuesLadderOnlyWithClimbableBelow() {
        BlockState open = Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true);
        BlockState iron = Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true);
        assertTrue(FollowLadderGraph.isOpenLadderTrapdoor(open, Blocks.LADDER.defaultBlockState()));
        assertFalse(FollowLadderGraph.isOpenLadderTrapdoor(open.setValue(TrapDoorBlock.OPEN, false),
                Blocks.LADDER.defaultBlockState()));
        assertFalse(FollowLadderGraph.isOpenLadderTrapdoor(iron, Blocks.LADDER.defaultBlockState()));
        assertFalse(FollowLadderGraph.isOpenLadderTrapdoor(open, Blocks.STONE.defaultBlockState()));
    }
}
