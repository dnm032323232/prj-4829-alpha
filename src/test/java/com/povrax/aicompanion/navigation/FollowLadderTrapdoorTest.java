package com.povrax.aicompanion.navigation;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowLadderTrapdoorTest {
    @Test
    public void openWoodenTrapdoorContinuesLadderOnlyWithClimbableBelow() {
        BlockState open = Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true);
        BlockState iron = Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true);
        assertTrue(FollowLadderGraph.isOpenLadderTrapdoor(open, true));
        assertFalse(FollowLadderGraph.isOpenLadderTrapdoor(open.setValue(TrapDoorBlock.OPEN, false), true));
        assertFalse(FollowLadderGraph.isOpenLadderTrapdoor(iron, true));
        assertFalse(FollowLadderGraph.isOpenLadderTrapdoor(open, false));
        assertFalse(FollowLadderGraph.isOpenLadderTrapdoor(Blocks.OAK_BUTTON.defaultBlockState(), true));
    }
}
