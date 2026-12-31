package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

/** Stateless cardinal and gap-only diagonal edge-jump graph policy. */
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
        if (count >= neighbors.length) return count;
        int sx = Integer.signum(dx), sz = Integer.signum(dz);
        BlockPos landing = from.offset(dx, 0, dz);
        BlockPos target = dy == 0 ? landing : landing.above();
        BlockPos floor = dy == 0 ? target.below() : landing;
        if (!access.solidAt(floor) || hazard(access, floor)) return count;
        if (!hasRequiredGap(access, from, dx, dz, dy) || !clearColumn(access, target, dy)) return count;
        BlockPos xShoulder = from.offset(sx, 0, 0);
        BlockPos zShoulder = from.offset(0, 0, sz);
        if (!clearColumn(access, from, dy) || !clearColumn(access, xShoulder, dy)
                || !clearColumn(access, zShoulder, dy)) return count;
        if (hazardNear(access, from) || hazardNear(access, target)
                || hazardNear(access, xShoulder) || hazardNear(access, zShoulder)) return count;
        return add(access, neighbors, count, current, target, dy == 0 ? 4.5F : 5.5F);
    }

    /** Unit diagonals need a real corner gap; multi-block offsets are explicit leaps. */
    static boolean hasRequiredGap(Access access, BlockPos from, int dx, int dz, int dy) {
        if (Math.abs(dx) != 1 || Math.abs(dz) != 1) return true;
        int sx = Integer.signum(dx), sz = Integer.signum(dz);
        int cornerY = dy == 0 ? -1 : 0;
        return !standable(access, from.offset(sx, cornerY, 0))
                && !standable(access, from.offset(0, cornerY, sz));
    }

    static boolean standable(Access access, BlockPos pos) {
        return access.solidAt(pos) && access.clearAt(pos.above())
                && !hazard(access, pos) && !hazard(access, pos.above());
    }

    private static boolean clearColumn(Access access, BlockPos base, int dy) {
        int top = dy == 1 ? 3 : 2;
        for (int height = 0; height <= top; height++) {
            BlockPos pos = base.above(height);
            if (!access.clearAt(pos) || hazard(access, pos)) return false;
        }
        return true;
    }

    private static boolean hazardNear(Access access, BlockPos pos) {
        if (hazard(access, pos) || hazard(access, pos.below())) return true;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (hazard(access, pos.relative(direction))
                    || hazard(access, pos.below().relative(direction))) return true;
        }
        return false;
    }

    static boolean isDiagonalStep(int dx, int dz) {
        int x = Math.abs(dx), z = Math.abs(dz);
        return x == 1 && z == 1 || x == 2 && z == 1 || x == 1 && z == 2 || x == 2 && z == 2;
    }

    /** Horizontal distance travelled along the signed diagonal, in blocks. */
    static double diagonalForwardProgress(Vec3 position, BlockPos previous, int dx, int dz) {
        double length = Math.hypot(dx, dz);
        if (length <= 1.0E-6) return 0.0;
        Vec3 offset = position.subtract(previous.getBottomCenter());
        return (offset.x * dx + offset.z * dz) / length;
    }

    static boolean diagonalJumpReady(Vec3 position, BlockPos previous, int dx, int dz, boolean grounded) {
        return grounded && diagonalForwardProgress(position, previous, dx, dz) >= 0.28 - 1.0E-9;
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
