package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/** Vanilla walk evaluation with an explicit two-pass policy for closed trapdoors and fence gates. */
final class FollowPathEvaluator extends WalkNodeEvaluator {
    @Override
    public PathType getPathType(PathfindingContext context, int x, int y, int z) {
        PathType type = super.getPathType(context, x, y, z);
        PathType closedType = closedBlockType(context.getBlockState(new BlockPos(x, y, z)), canOpenDoors);
        return closedType == null ? type : closedType;
    }

    /** Null leaves vanilla evaluation unchanged; iron trapdoors stay blocked in both passes. */
    static PathType closedBlockType(BlockState state, boolean canOpen) {
        boolean closedTrapdoor = state.getBlock() instanceof TrapDoorBlock
                && !state.getValue(TrapDoorBlock.OPEN);
        boolean closedGate = state.getBlock() instanceof FenceGateBlock
                && !state.getValue(FenceGateBlock.OPEN);
        if (!closedTrapdoor && !closedGate) {
            return null;
        }
        if (state.is(Blocks.IRON_TRAPDOOR)) {
            return PathType.BLOCKED;
        }
        return canOpen && FollowDoorController.isClosedOpenable(state)
                ? PathType.WALKABLE_DOOR : PathType.BLOCKED;
    }
}
