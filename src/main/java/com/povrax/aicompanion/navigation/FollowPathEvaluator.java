package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/** Vanilla walk evaluation with explicit hand-openable closed-block handling. */
final class FollowPathEvaluator extends WalkNodeEvaluator {
    @Override
    public PathType getPathType(PathfindingContext context, int x, int y, int z) {
        PathType type = super.getPathType(context, x, y, z);
        BlockPos pos = new BlockPos(x, y, z);
        BlockState state = context.getBlockState(pos);
        boolean clearAbove = !(state.getBlock() instanceof TrapDoorBlock) || hasClearAbove(context, pos);
        PathType closedType = closedBlockType(state, canOpenDoors, clearAbove);
        return closedType == null ? type : closedType;
    }

    static PathType closedBlockType(BlockState state, boolean canOpen) {
        return closedBlockType(state, canOpen, true);
    }

    /** Null leaves vanilla evaluation unchanged; iron and obstructed trapdoors stay blocked in both passes. */
    static PathType closedBlockType(BlockState state, boolean canOpen, boolean clearAbove) {
        boolean trapdoor = state.getBlock() instanceof TrapDoorBlock;
        if (state.is(Blocks.IRON_DOOR) || state.is(Blocks.IRON_TRAPDOOR) || trapdoor && !clearAbove) {
            return PathType.BLOCKED;
        }
        boolean closedDoor = state.getBlock() instanceof DoorBlock && !state.getValue(DoorBlock.OPEN);
        boolean closedTrapdoor = trapdoor && !state.getValue(TrapDoorBlock.OPEN);
        boolean closedGate = state.getBlock() instanceof FenceGateBlock
                && !state.getValue(FenceGateBlock.OPEN);
        if (!closedDoor && !closedTrapdoor && !closedGate) {
            return null;
        }
        if (!FollowDoorController.isClosedOpenable(state)) {
            return PathType.BLOCKED;
        }
        return canOpen ? PathType.WALKABLE_DOOR : PathType.BLOCKED;
    }

    private static boolean hasClearAbove(PathfindingContext context, BlockPos pos) {
        BlockPos above = pos.above();
        return context.level().getBlockState(above).getCollisionShape(context.level(), above).isEmpty();
    }
}
