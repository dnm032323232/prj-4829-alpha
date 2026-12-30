package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Shared range, hitbox and hand-openability policy for wooden trapdoors. */
final class FollowTrapdoorPolicy {
    static final double RANGE = 2.5;
    static final double MIN_RANGE = 1.0;

    private FollowTrapdoorPolicy() {
    }

    static boolean isClosedWooden(BlockState state) {
        return state.getBlock() instanceof TrapDoorBlock && !state.is(Blocks.IRON_TRAPDOOR)
                && !state.getValue(TrapDoorBlock.OPEN);
    }

    static boolean canPass(BlockState state, boolean canOpen, boolean aboveClear) {
        return canOpen && aboveClear && isClosedWooden(state);
    }

    static boolean inRange(Vec3 playerPos, BlockPos pos) {
        return playerPos.distanceToSqr(pos.getCenter()) <= RANGE * RANGE;
    }

    static boolean canInteract(Vec3 playerPos, AABB playerBox, BlockPos pos, BlockState state) {
        if (!isClosedWooden(state) || !inRange(playerPos, pos)) return false;
        // Keep the established close bottom-trapdoor exception, including standing on it.
        if (state.getValue(TrapDoorBlock.HALF) == Half.BOTTOM) return true;
        double distance = playerPos.distanceToSqr(pos.getCenter());
        return distance >= MIN_RANGE * MIN_RANGE
                && !playerBox.intersects(FollowBarrierClearance.blockBox(pos, false));
    }
}
