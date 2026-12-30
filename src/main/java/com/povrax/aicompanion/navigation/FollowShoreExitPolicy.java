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
                isTargetInWater(level, target), target == null, inShoreWater);
        if (clear) self.getBlackboard().aiShoreExitActive = false;
        return clear;
    }

    static boolean hasShoreWater(BlockPos feet, Predicate<BlockPos> water) {
        return water.test(feet) || water.test(feet.below());
    }

    static boolean isTargetOnDryLand(boolean inWater, boolean underWater, boolean shoreWater) {
        return !inWater && !underWater && !shoreWater;
    }

    static boolean isTargetOnDryLand(ServerLevel level, ServerPlayer target) {
        return target != null && isTargetOnDryLand(target.isInWater(), target.isUnderWater(),
                hasShoreWater(target.blockPosition(), pos -> level.getFluidState(pos).is(FluidTags.WATER)));
    }

    static boolean isTargetInWater(boolean inWater, boolean underWater, boolean shoreWater) {
        return !isTargetOnDryLand(inWater, underWater, shoreWater);
    }

    static boolean isTargetInWater(ServerLevel level, ServerPlayer target) {
        return target != null && isTargetInWater(target.isInWater(), target.isUnderWater(),
                hasShoreWater(target.blockPosition(), pos -> level.getFluidState(pos).is(FluidTags.WATER)));
    }

    static boolean isTargetUnderwater(boolean inWater, boolean underWater, boolean shoreWater) {
        return underWater || !inWater && shoreWater;
    }

    static boolean isTargetUnderwater(ServerLevel level, ServerPlayer target) {
        return target != null && isTargetUnderwater(target.isInWater(), target.isUnderWater(),
                hasShoreWater(target.blockPosition(), pos -> level.getFluidState(pos).is(FluidTags.WATER)));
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
        boolean dryTarget = isTargetOnDryLand(self.serverLevel(), target);
        boolean shallow = shouldArmShallowShore(self.isInWater(), dryTarget,
                isShallowShoreWater(self.serverLevel(), self.blockPosition()));
        board.aiShoreExitActive = nextActive(board.aiShoreExitActive, clear, shallow);
    }
}
