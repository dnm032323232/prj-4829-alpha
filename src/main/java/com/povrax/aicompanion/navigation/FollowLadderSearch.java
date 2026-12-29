package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Finds ladder bases and platforms, and owns the failed-ladder cooldown. */
final class FollowLadderSearch {
    static final long COOLDOWN_TICKS = 60;
    private final Map<BlockPos, Long> ignoredLadders = new HashMap<>();

    void ignore(BlockPos pos, long tick) {
        ignoredLadders.put(pos.immutable(), tick);
    }

    boolean isIgnored(BlockPos pos, long tick) {
        Long ignoredAt = ignoredLadders.get(pos);
        if (ignoredAt == null) return false;
        long elapsed = tick - ignoredAt;
        if (elapsed >= COOLDOWN_TICKS) {
            ignoredLadders.remove(pos);
            return false;
        }
        return true;
    }

    BlockPos findNextBase(ServerLevel level, BlockPos current, Vec3 originPos, long tick) {
        return findNearestBase(level, current.above(), originPos, 2.0, current, tick);
    }

    BlockPos findNearestBase(ServerLevel level, BlockPos origin, Vec3 originPos, double followRange,
                             BlockPos excluded, long tick) {
        int radius = (int) Math.ceil(Math.max(0.0, followRange));
        BlockPos nearest = null;
        double best = Double.MAX_VALUE;
        double rangeSqr = followRange * followRange;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-radius, -radius, -radius),
                origin.offset(radius, radius, radius))) {
            if (!isClimbable(level, pos) || isClimbable(level, pos.below()) || pos.equals(excluded)
                    || isIgnored(pos, tick) || isSameLadder(level, pos, excluded)) continue;
            double distance = originPos.distanceToSqr(pos.getCenter());
            if (distance <= rangeSqr && (nearest == null || distance < best)) {
                nearest = pos.immutable();
                best = distance;
            }
        }
        return nearest;
    }

    boolean canAttach(CompanionPlayer self, BlockPos attached, BlockPos previous) {
        long tick = self.serverLevel().getServer().getTickCount();
        return !isIgnored(attached, tick)
                && (previous == null || !isSameLadder(self.serverLevel(), attached, previous));
    }

    static BlockPos attachedLadder(CompanionPlayer self) {
        if (!self.onClimbable()) return null;
        return self.getLastClimbablePos().orElse(self.blockPosition()).immutable();
    }

    /** True only for two positions in one uninterrupted climbable column. */
    static boolean isSameLadder(ServerLevel level, BlockPos first, BlockPos second) {
        if (first == null || second == null || first.getX() != second.getX() || first.getZ() != second.getZ()) {
            return false;
        }
        int minY = Math.min(first.getY(), second.getY());
        int maxY = Math.max(first.getY(), second.getY());
        for (int y = minY; y <= maxY; y++) {
            if (!isClimbable(level, new BlockPos(first.getX(), y, first.getZ()))) return false;
        }
        return true;
    }

    static boolean isClimbable(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).is(BlockTags.CLIMBABLE);
    }

    static List<BlockPos> trapdoorPositions(BlockPos ladderPos) {
        return List.of(ladderPos.above(), ladderPos.above(2), ladderPos.above(3));
    }

    BlockPos findPlatform(CompanionPlayer self, ServerPlayer target, BlockPos ladderPos) {
        BlockPos top = ladderPos.above();
        Direction preferred = preferredDirection(self, target, ladderPos);
        BlockPos candidate = top.relative(preferred);
        if (isPlatform(self, candidate)) return candidate;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            candidate = top.relative(direction);
            if (direction != preferred && isPlatform(self, candidate)) return candidate;
        }
        return isPlatform(self, top) ? top : null;
    }

    private static Direction preferredDirection(CompanionPlayer self, ServerPlayer target, BlockPos ladderPos) {
        BlockState state = self.serverLevel().getBlockState(ladderPos);
        if (state.getBlock() instanceof LadderBlock) return state.getValue(LadderBlock.FACING);
        Vec3 delta = target.position().subtract(self.position());
        if (Math.abs(delta.x) >= Math.abs(delta.z)) return delta.x >= 0.0 ? Direction.EAST : Direction.WEST;
        return delta.z >= 0.0 ? Direction.SOUTH : Direction.NORTH;
    }

    private static boolean isPlatform(CompanionPlayer self, BlockPos pos) {
        ServerLevel level = self.serverLevel();
        BlockPos below = pos.below();
        if (!level.isLoaded(pos) || !level.isLoaded(below)) return false;
        BlockState support = level.getBlockState(below);
        if (support.is(BlockTags.CLIMBABLE) || support.getCollisionShape(level, below).isEmpty()) return false;
        BlockState state = level.getBlockState(pos);
        Vec3 center = pos.getBottomCenter();
        AABB box = self.getBoundingBox().move(center.x - self.getX(), center.y - self.getY(), center.z - self.getZ());
        boolean openableTrapdoor = isOpenableTrapdoor(state) || isOpenableTrapdoor(support);
        return openableTrapdoor || level.noCollision(self, box);
    }

    private static boolean isOpenableTrapdoor(BlockState state) {
        return state.getBlock() instanceof TrapDoorBlock && !state.getValue(TrapDoorBlock.OPEN)
                && !state.is(Blocks.IRON_TRAPDOOR);
    }
}
