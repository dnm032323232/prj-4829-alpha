package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/** Vanilla walk evaluation with an explicit two-pass policy for closed wooden trapdoors. */
final class FollowPathEvaluator extends WalkNodeEvaluator {
    @Override
    public PathType getPathType(PathfindingContext context, int x, int y, int z) {
        PathType type = super.getPathType(context, x, y, z);
        BlockPos pos = new BlockPos(x, y, z);
        BlockState state = context.getBlockState(pos);
        if (!(state.getBlock() instanceof TrapDoorBlock) || state.getValue(TrapDoorBlock.OPEN)) {
            return type;
        }
        // The controller opens this block before the companion crosses its route node.
        return closedTrapdoorType(canOpenDoors, state.is(Blocks.IRON_TRAPDOOR));
    }

    static PathType closedTrapdoorType(boolean canOpen, boolean iron) {
        return !canOpen || iron ? PathType.BLOCKED : PathType.WALKABLE_DOOR;
    }
}
