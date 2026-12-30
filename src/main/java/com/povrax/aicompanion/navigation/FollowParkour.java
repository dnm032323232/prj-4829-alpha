package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

/** Stateless cardinal and diagonal edge-jump graph policy; no route state is retained. */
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
        for (int ax = 1; ax <= 2; ax++) for (int az = 1; az <= 2; az++)
            for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2)
                for (int dy = 0; dy <= 1; dy++)
                    count = addDiagonal(access, neighbors, count, current, from, ax * sx, az * sz, dy);
        return count;
    }

    private static int addDiagonal(Access access, Node[] neighbors, int count, Node current,
                                   BlockPos from, int dx, int dz, int dy) {
        if (!shouldersClear(access, from, dx, dz, dy)) return count;
        BlockPos support = from.offset(dx, 0, dz);
        BlockPos target = dy == 0 ? support : support.above();
        BlockPos floor = dy == 0 ? support.below() : support;
        if (!access.solidAt(floor) || !destinationClear(access, target)) return count;
        BlockPos xShoulder = from.offset(Integer.signum(dx), 0, 0);
        BlockPos zShoulder = from.offset(0, 0, Integer.signum(dz));
        if (hazardNear(access, from) || hazardNear(access, support) || hazardNear(access, target)
                || hazardNear(access, xShoulder) || hazardNear(access, zShoulder)) return count;
        return add(access, neighbors, count, current, target, dy == 0 ? 4.5F : 5.5F);
    }

    private static boolean shouldersClear(Access access, BlockPos from, int dx, int dz, int dy) {
        BlockPos xShoulder = from.offset(Integer.signum(dx), 0, 0);
        BlockPos zShoulder = from.offset(0, 0, Integer.signum(dz));
        int top = dy == 1 ? 3 : 2;
        for (int y = 0; y <= top; y++) {
            if (!access.clearAt(xShoulder.above(y)) || !access.clearAt(zShoulder.above(y))
                    || hazard(access, xShoulder.above(y)) || hazard(access, zShoulder.above(y))
                    || hazard(access, from.above(y))) return false;
        }
        return access.clearAt(from.above(2)) && (dy == 0 || access.clearAt(from.above(3)));
    }

    private static boolean destinationClear(Access access, BlockPos target) {
        return air(access, target) && air(access, target.above()) && air(access, target.above(2));
    }

    private static boolean hazardNear(Access access, BlockPos pos) {
        if (hazard(access, pos) || hazard(access, pos.below())) return true;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (hazard(access, pos.relative(direction)) || hazard(access, pos.below().relative(direction))) return true;
        }
        return false;
    }

    static boolean isDiagonalStep(int dx, int dz) {
        return Math.abs(dx) >= 1 && Math.abs(dz) >= 1 && Math.hypot(dx, dz) >= 1.4;
    }

    static boolean diagonalSprint(int dx, int dz, int dy) {
        return Math.hypot(dx, dz) >= 2.2 || dy > 0;
    }

    static boolean diagonalLip(Vec3 position, BlockPos prev, int dx, int dz) {
        double length = Math.hypot(dx, dz);
        if (length <= 1.0E-6) return false;
        Vec3 offset = position.subtract(prev.getBottomCenter());
        return (offset.x * dx + offset.z * dz) / length >= 0.35 - 1.0E-9;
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
