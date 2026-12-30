package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/** Owns the persistent shore-exit latch and its dry-ground arming rules. */
final class FollowShoreExitPolicy {
    private FollowShoreExitPolicy() {
    }

    static boolean shouldClear(boolean inWater, boolean grounded, boolean targetInWater,
                               boolean targetNull, boolean inShoreWater) {
        return targetNull || targetInWater || (!inWater && grounded && !inShoreWater);
    }

    static boolean nextActive(boolean active, boolean clear, boolean arm) {
        return !clear && (active || arm);
    }

    static boolean clearIfNeeded(CompanionPlayer self, ServerPlayer target) {
        ServerLevel level = self.serverLevel();
        boolean inShoreWater = hasShoreWater(self.blockPosition(),
                pos -> level.getFluidState(pos).is(FluidTags.WATER));
        boolean clear = shouldClear(self.isInWater(), self.onGround(),
                target != null && target.isInWater(), target == null, inShoreWater);
        if (clear) self.getBlackboard().aiShoreExitActive = false;
        return clear;
    }

    static boolean hasShoreWater(BlockPos feet, Predicate<BlockPos> water) {
        return water.test(feet) || water.test(feet.below());
    }

    static boolean isShallowShoreWater(ServerLevel level, BlockPos feet) {
        BlockPos below = feet.below();
        return isShallowShore(
                hasShoreWater(feet, pos -> level.getFluidState(pos).is(FluidTags.WATER)),
                level.getFluidState(feet.above()).is(FluidTags.WATER),
                !level.getBlockState(below).getCollisionShape(level, below).isEmpty());
    }

    static boolean isShallowShore(boolean waterAtFeetOrBelow, boolean waterAbove, boolean solidBelow) {
        return waterAtFeetOrBelow && !waterAbove && solidBelow;
    }

    static boolean shouldArmShallowShore(boolean inWater, boolean targetDry, boolean shallow) {
        return inWater && targetDry && shallow;
    }

    /** Update before proximity, route refresh, or A* so an active exit cannot be bypassed. */
    static void prepare(CompanionPlayer self, ServerPlayer target, Vec3 targetPos) {
        CompanionBlackboard board = self.getBlackboard();
        boolean clear = clearIfNeeded(self, target);
        boolean shallow = shouldArmShallowShore(self.isInWater(), target != null && !target.isInWater(),
                isShallowShoreWater(self.serverLevel(), self.blockPosition()));
        board.aiShoreExitActive = nextActive(board.aiShoreExitActive, clear, shallow);
    }
}
