package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

/** Resolves airborne follow goals without overlooking a nearby elevated platform. */
final class FollowGroundGoal {
    private static final int IMMEDIATE_SEARCH_DEPTH = 3;
    private static final int LOCAL_HORIZONTAL_RADIUS = 6;
    private static final int LOCAL_VERTICAL_RADIUS = 4;
    private static final int DEEP_SEARCH_DEPTH = 32;

    private FollowGroundGoal() {
    }

    static BlockPos resolve(ServerLevel level, ServerPlayer target) {
        BlockPos targetPos = target.blockPosition();
        boolean airborne = !target.onGround() && !FollowShoreExitPolicy.isTargetInWater(level, target);
        Function<BlockPos, Boolean> solid = pos -> level.isLoaded(pos) && hasCollision(level, pos);
        ToDoubleFunction<BlockPos> supportTop = pos -> supportTop(level, pos);
        Function<BlockPos, Boolean> clear = pos -> level.isLoaded(pos) && !hasCollision(level, pos);
        return resolveGroundGoal(targetPos, groundColumns(targetPos, target.getBoundingBox()), airborne,
                solid, supportTop, clear);
    }

    static List<BlockPos> groundColumns(BlockPos target, AABB box) {
        List<BlockPos> columns = new ArrayList<>();
        columns.add(target);
        addGroundColumn(columns, target.getY(), box.minX, box.minZ);
        addGroundColumn(columns, target.getY(), box.minX, box.maxZ);
        addGroundColumn(columns, target.getY(), box.maxX, box.minZ);
        addGroundColumn(columns, target.getY(), box.maxX, box.maxZ);
        return columns;
    }

    private static void addGroundColumn(List<BlockPos> columns, int y, double x, double z) {
        BlockPos pos = BlockPos.containing(x, y, z);
        if (!columns.contains(pos)) columns.add(pos);
    }

    static BlockPos resolveGroundGoal(BlockPos target, boolean airborne, Function<BlockPos, Boolean> solidGround) {
        return resolveGroundGoal(target, List.of(target), airborne, solidGround);
    }

    static BlockPos resolveGroundGoal(BlockPos target, List<BlockPos> columns, boolean airborne,
                                      Function<BlockPos, Boolean> solidGround) {
        return resolveGroundGoal(target, columns, airborne, solidGround,
                pos -> pos.getY() + 1.0, pos -> !solidGround.apply(pos));
    }

    static BlockPos resolveGroundGoal(BlockPos target, List<BlockPos> columns, boolean airborne,
                                      Function<BlockPos, Boolean> solidGround,
                                      ToDoubleFunction<BlockPos> supportTop,
                                      Function<BlockPos, Boolean> clearBody) {
        if (!airborne) return target;
        BlockPos immediate = immediateGoal(target, columns, solidGround, clearBody);
        if (immediate != null) return immediate;
        BlockPos nearby = nearbyGoal(target, solidGround, supportTop, clearBody);
        if (nearby != null) return nearby;
        return deepGoal(target, columns, solidGround, clearBody);
    }

    private static BlockPos immediateGoal(BlockPos target, List<BlockPos> columns,
                                          Function<BlockPos, Boolean> solidGround,
                                          Function<BlockPos, Boolean> clearBody) {
        for (int distance = 0; distance <= IMMEDIATE_SEARCH_DEPTH; distance++) {
            for (BlockPos column : columns) {
                BlockPos support = column.below(distance);
                if (solidGround.apply(support) && hasClearBody(support, clearBody)) return support.above();
            }
        }
        return null;
    }

    private static BlockPos nearbyGoal(BlockPos target, Function<BlockPos, Boolean> solidGround,
                                       ToDoubleFunction<BlockPos> supportTop,
                                       Function<BlockPos, Boolean> clearBody) {
        BlockPos best = null;
        double bestVertical = Double.POSITIVE_INFINITY, bestHorizontal = Double.POSITIVE_INFINITY;
        for (int dy = -LOCAL_VERTICAL_RADIUS; dy <= LOCAL_VERTICAL_RADIUS; dy++) {
            for (int dx = -LOCAL_HORIZONTAL_RADIUS; dx <= LOCAL_HORIZONTAL_RADIUS; dx++) {
                for (int dz = -LOCAL_HORIZONTAL_RADIUS; dz <= LOCAL_HORIZONTAL_RADIUS; dz++) {
                    BlockPos support = target.offset(dx, dy, dz);
                    if (!solidGround.apply(support) || !hasClearBody(support, clearBody)) continue;
                    double top = supportTop.applyAsDouble(support);
                    if (!Double.isFinite(top)) continue;
                    double vertical = Math.abs(top - target.getY()), horizontal = dx * dx + dz * dz;
                    if (vertical < bestVertical - 1.0E-9
                            || Math.abs(vertical - bestVertical) <= 1.0E-9 && horizontal < bestHorizontal) {
                        best = support;
                        bestVertical = vertical;
                        bestHorizontal = horizontal;
                    }
                }
            }
        }
        return best == null ? null : best.above();
    }

    private static BlockPos deepGoal(BlockPos target, List<BlockPos> columns,
                                     Function<BlockPos, Boolean> solidGround,
                                     Function<BlockPos, Boolean> clearBody) {
        for (int distance = 0; distance <= DEEP_SEARCH_DEPTH; distance++) {
            for (BlockPos column : columns) {
                BlockPos support = column.below(distance);
                if (solidGround.apply(support) && hasClearBody(support, clearBody)) return support.above();
            }
        }
        return target;
    }

    private static boolean hasClearBody(BlockPos support, Function<BlockPos, Boolean> clearBody) {
        return clearBody.apply(support.above()) && clearBody.apply(support.above(2));
    }

    private static boolean hasCollision(ServerLevel level, BlockPos pos) {
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static double supportTop(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return Double.NaN;
        return pos.getY() + level.getBlockState(pos).getCollisionShape(level, pos).max(Direction.Axis.Y);
    }
}
