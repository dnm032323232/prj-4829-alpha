package com.povrax.aicompanion.navigation.parkour;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Terrain, collision-height, headroom and landing-hazard rules shared by graph and execution. */
public final class ParkourSafetyCheck {
    private ParkourSafetyCheck() {
    }

    /** A node is a feet position; its support is the first collision below that node. */
    public static BlockPos supportPos(CollisionGetter level, BlockPos node) {
        for (int distance = 1; distance <= 5; distance++) {
            BlockPos candidate = node.below(distance);
            if (!clearAt(level, candidate)) return candidate;
        }
        return null;
    }

    public static double supportTopY(CollisionGetter level, BlockPos node) {
        BlockPos support = supportPos(level, node);
        return support == null ? Double.NaN : topY(level, support);
    }

    public static double topY(CollisionGetter level, BlockPos pos) {
        VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
        return shape.isEmpty() ? Double.NaN : pos.getY() + shape.max(Direction.Axis.Y);
    }

    public static double waterTopY(CollisionGetter level, BlockPos landing) {
        for (int distance = 0; distance <= 2; distance++) {
            BlockPos pos = landing.below(distance);
            if (isWater(level, pos)) {
                float height = level.getFluidState(pos).getHeight(level, pos);
                return pos.getY() + (height > 0.0F ? height : 1.0F);
            }
        }
        return Double.NaN;
    }

    public static boolean effectiveRiseAllowed(double takeOffTopY, double landingTopY) {
        return Double.isFinite(takeOffTopY) && Double.isFinite(landingTopY)
                && landingTopY - takeOffTopY <= ParkourJumpPolicy.MAX_RISE;
    }

    public static boolean clearAt(CollisionGetter level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    public static boolean isTakeOffRestricted(BlockState state) {
        return state.is(Blocks.HONEY_BLOCK) || state.is(Blocks.COBWEB)
                || state.is(Blocks.SOUL_SAND) || state.is(Blocks.POWDER_SNOW);
    }

    public static boolean isSlippery(BlockState state) {
        return state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE);
    }

    public static boolean isHazard(BlockState state) {
        return state.is(Blocks.LAVA) || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE)
                || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CACTUS)
                || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.CAMPFIRE)
                || state.is(Blocks.SOUL_CAMPFIRE) || state.is(Blocks.POWDER_SNOW)
                || state.is(Blocks.WITHER_ROSE);
    }

    public static boolean isMidAirObstacle(BlockState state) {
        return state.getBlock() instanceof FenceBlock || state.getBlock() instanceof WallBlock
                || state.getBlock() instanceof FenceGateBlock || state.is(Blocks.IRON_BARS)
                || state.is(Blocks.CHAIN) || state.is(Blocks.END_ROD)
                || state.getBlock() instanceof TrapDoorBlock && !state.getValue(TrapDoorBlock.OPEN);
    }

    /** Checks the landing column and all directly adjacent body/support columns. */
    public static boolean hazardNear(CollisionGetter level, BlockPos landing) {
        if (hazardAtOrBeside(level, landing) || hazardAtOrBeside(level, landing.above())
                || hazardAtOrBeside(level, landing.below())) return true;
        BlockPos support = supportPos(level, landing);
        return support != null && (hazardAtOrBeside(level, support)
                || hazardAtOrBeside(level, support.below()));
    }

    private static boolean hazardAtOrBeside(CollisionGetter level, BlockPos pos) {
        if (isHazard(level.getBlockState(pos))) return true;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (isHazard(level.getBlockState(pos.relative(direction)))) return true;
        }
        return false;
    }

    public static boolean isSafeWater(CollisionGetter level, BlockPos landing) {
        int start = 0;
        while (start <= 2 && !isWater(level, landing.below(start))) start++;
        if (start > 2) return false;
        int depth = 0;
        for (int distance = start; distance < start + 6; distance++) {
            if (!isWater(level, landing.below(distance))) break;
            depth++;
        }
        for (int distance = 0; distance < 6; distance++) {
            if (level.getBlockState(landing.below(distance)).is(Blocks.MAGMA_BLOCK)) return false;
        }
        return depth >= 2;
    }

    private static boolean isWater(CollisionGetter level, BlockPos pos) {
        return level.getBlockState(pos).is(Blocks.WATER) || level.getFluidState(pos).is(FluidTags.WATER);
    }

    public static boolean isDropAllowed(double takeOffTopY, double landingTopY, boolean safeWater) {
        if (!Double.isFinite(takeOffTopY) || !Double.isFinite(landingTopY)) return false;
        return landingTopY >= takeOffTopY - ParkourJumpPolicy.MAX_DROP || safeWater;
    }

    /** For non-descending jumps, three clear blocks are required on take-off and gap columns. */
    public static boolean hasHeadroom(CollisionGetter level, BlockPos from, BlockPos to, double dy) {
        if (dy < 0.0) return true;
        if (!clearColumn(level, from, 3)) return false;
        for (BlockPos pos : intermediateColumns(from, to)) if (!clearColumn(level, pos, 3)) return false;
        return clearAt(level, to) && clearAt(level, to.above());
    }

    public static boolean clearColumn(CollisionGetter level, BlockPos pos, int height) {
        for (int y = 0; y < height; y++) if (!clearAt(level, pos.above(y))) return false;
        return true;
    }

    public static List<BlockPos> intermediateColumns(BlockPos from, BlockPos to) {
        int dx = to.getX() - from.getX(), dz = to.getZ() - from.getZ();
        int steps = Math.max(Math.abs(dx), Math.abs(dz));
        List<BlockPos> result = new java.util.ArrayList<>();
        for (int i = 1; i < steps; i++) {
            int x = from.getX() + (int) Math.round(dx * (double) i / steps);
            int z = from.getZ() + (int) Math.round(dz * (double) i / steps);
            BlockPos pos = new BlockPos(x, from.getY(), z);
            if (!pos.equals(from) && !pos.equals(to) && !result.contains(pos)) result.add(pos);
        }
        return result;
    }

    public static boolean hasShoulderClearance(CollisionGetter level, BlockPos from, int dx, int dz) {
        if (!ParkourJumpPolicy.isDiagonal(dx, dz)) return true;
        BlockPos xShoulder = from.offset(dx, 0, 0), zShoulder = from.offset(0, 0, dz);
        return clearAt(level, xShoulder) && clearAt(level, xShoulder.above())
                && clearAt(level, zShoulder) && clearAt(level, zShoulder.above());
    }

    /** Ice take-off needs two supported, body-clear landing columns along the jump vector. */
    public static boolean hasLandingDepth(CollisionGetter level, BlockPos to, int dx, int dz,
                                          double landingTopY) {
        if (dx == 0 && dz == 0) return false;
        BlockPos beyond = to.offset(Integer.signum(dx), 0, Integer.signum(dz));
        return platformColumn(level, to, landingTopY) && platformColumn(level, beyond, landingTopY)
                && clearAt(level, to) && clearAt(level, to.above())
                && clearAt(level, beyond) && clearAt(level, beyond.above());
    }

    /** A bounded local BFS prefers any safe supported walk/stair route over a jump. */
    public static boolean hasWalkPath(CollisionGetter level, BlockPos from, BlockPos to) {
        BlockPos start = supportPos(level, from), target = supportPos(level, to);
        if (start == null || target == null) return false;
        int minX = Math.min(from.getX(), to.getX()) - 2, maxX = Math.max(from.getX(), to.getX()) + 2;
        int minZ = Math.min(from.getZ(), to.getZ()) - 2, maxZ = Math.max(from.getZ(), to.getZ()) + 2;
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        queue.add(start);
        visited.add(start);
        while (!queue.isEmpty() && visited.size() <= 128) {
            BlockPos support = queue.remove();
            if (support.equals(target) && walkable(level, support)) return true;
            double currentTop = topY(level, support);
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos node = support.above().relative(direction);
                BlockPos next = supportPos(level, node);
                if (next == null || visited.contains(next) || next.getX() < minX || next.getX() > maxX
                        || next.getZ() < minZ || next.getZ() > maxZ || !walkable(level, next)) continue;
                double nextTop = topY(level, next);
                if (nextTop - currentTop > ParkourJumpPolicy.MAX_RISE
                        || currentTop - nextTop > ParkourJumpPolicy.MAX_DROP) continue;
                visited.add(next);
                queue.add(next);
            }
        }
        return false;
    }

    private static boolean walkable(CollisionGetter level, BlockPos support) {
        BlockPos node = support.above();
        return clearAt(level, node) && clearAt(level, node.above())
                && !isHazard(level.getBlockState(support)) && !isHazard(level.getBlockState(node));
    }

    private static boolean platformColumn(CollisionGetter level, BlockPos pos, double expectedTop) {
        double top = supportTopY(level, pos);
        return Double.isFinite(top) && Math.abs(top - expectedTop) <= 0.25;
    }

    public static boolean isWideLanding(CollisionGetter level, BlockPos to) {
        double top = supportTopY(level, to);
        if (!Double.isFinite(top)) return false;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            double neighbor = supportTopY(level, to.relative(direction));
            if (Double.isFinite(neighbor) && Math.abs(neighbor - top) <= 0.25) return true;
        }
        return false;
    }

    public static boolean isNarrowLanding(CollisionGetter level, BlockPos to, int dx, int dz) {
        double landing = supportTopY(level, to);
        BlockPos beyond = to.offset(Integer.signum(dx), 0, Integer.signum(dz));
        double behind = supportTopY(level, beyond);
        return !Double.isFinite(landing) || !Double.isFinite(behind) || landing - behind > 1.5;
    }

    /** Swept entity-box collision, including thin obstacles with partial voxel shapes. */
    public static boolean collides(CollisionGetter level, AABB box) {
        if (!level.noCollision(box)) return true;
        double epsilon = 1.0E-4;
        BlockPos min = BlockPos.containing(box.minX + epsilon, box.minY + epsilon, box.minZ + epsilon);
        BlockPos max = BlockPos.containing(box.maxX - epsilon, box.maxY - epsilon, box.maxZ - epsilon);
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            BlockState state = level.getBlockState(pos);
            if (isMidAirObstacle(state) && box.intersects(new AABB(pos))) return true;
        }
        return false;
    }
}
