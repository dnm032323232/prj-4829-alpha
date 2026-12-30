package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathType;

/** Stateless cardinal edge-jump graph policy; no route or movement state is retained. */
final class FollowParkour {
    interface Access {
        BlockState stateAt(BlockPos pos);
        boolean clearAt(BlockPos pos);
        boolean solidAt(BlockPos pos);
        Node nodeAt(BlockPos pos);
        PathType pathTypeAt(BlockPos pos);
        float pathMalus(PathType type);
    }

    private FollowParkour() {
    }

    static int addNeighbors(Access access, Node[] neighbors, int count, Node current,
                            boolean grounded, boolean floating) {
        if (!grounded || floating) return count;
        BlockPos from = current.asBlockPos();
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos adjacent = from.relative(direction);
            BlockPos adjacentFloor = adjacent.below();
            if (!air(access, adjacent) || access.solidAt(adjacentFloor) || hazard(access, adjacentFloor)
                    || !access.clearAt(from.above(2)) || !access.clearAt(adjacent.above())
                    || !access.clearAt(adjacent.above(2))) continue;
            for (int dist = 2; dist <= 4; dist++) {
                BlockPos dest = from.relative(direction, dist);
                if (!air(access, dest.above()) || !air(access, dest.above(2))) break;
                if (dist <= 3 && access.solidAt(dest) && !hazard(access, dest)) {
                    count = add(access, neighbors, count, current, dest.above(), 4.5F);
                    break;
                }
                BlockPos floor = dest.below();
                if (air(access, dest) && access.solidAt(floor) && !hazard(access, floor)) {
                    count = add(access, neighbors, count, current, dest, dist == 4 ? 4.5F : 3.5F);
                    break;
                }
                if (!air(access, dest.above(3))) break;
            }
        }
        return count;
    }

    private static boolean air(Access access, BlockPos pos) {
        return access.stateAt(pos).isAir() && access.clearAt(pos);
    }

    private static boolean hazard(Access access, BlockPos pos) {
        BlockState state = access.stateAt(pos);
        return state.is(Blocks.LAVA) || state.is(Blocks.FIRE)
                || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CACTUS);
    }

    private static int add(Access access, Node[] neighbors, int count, Node current,
                           BlockPos target, float malus) {
        Node candidate = access.nodeAt(target);
        if (candidate == null || candidate.closed || candidate.equals(current)) return count;
        for (int index = 0; index < count; index++) {
            if (neighbors[index] != null && neighbors[index].equals(candidate)) return count;
        }
        PathType type = access.pathTypeAt(target);
        if (access.pathMalus(type) < 0.0F || count >= neighbors.length) return count;
        candidate.type = type;
        candidate.costMalus = malus;
        neighbors[count++] = candidate;
        return count;
    }
}
