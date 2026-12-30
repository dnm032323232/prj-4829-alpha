package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;

public class FollowLadderSearchTest {
    @Test
    public void ascentTrapdoorsCoverThreeBlocksAboveTheLadder() {
        BlockPos ladder = new BlockPos(1, 64, 1);
        assertEquals(List.of(ladder.above(), ladder.above(2), ladder.above(3)),
                FollowLadderSearch.trapdoorPositions(ladder));
    }
}
