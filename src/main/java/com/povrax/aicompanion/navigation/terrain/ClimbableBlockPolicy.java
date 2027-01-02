package com.povrax.aicompanion.navigation.terrain;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Shared climbable-block recognition for direct movement and terrain route search. */
public final class ClimbableBlockPolicy {
    private ClimbableBlockPolicy() {
    }

    /** Vanilla's climbable tag includes ladders, scaffolding and all vine variants; vine is explicit too. */
    public static boolean isClimbable(BlockState state) {
        return state != null && (state.is(BlockTags.CLIMBABLE) || state.is(Blocks.VINE));
    }
}
