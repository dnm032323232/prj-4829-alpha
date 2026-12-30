package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;

import java.util.List;

/** Provides the trapdoor positions checked by direct route-owned ladder movement. */
final class FollowLadderSearch {
    private FollowLadderSearch() {
    }

    static List<BlockPos> trapdoorPositions(BlockPos ladderPos) {
        return List.of(ladderPos.above(), ladderPos.above(2), ladderPos.above(3));
    }
}
