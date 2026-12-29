package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Keeps Shift held while leaving magma or a downward bubble column through safe water. */
final class FollowMagmaEscape {
    private boolean active;
    private BlockPos magmaPos;

    void start(BlockPos magmaPos, CompanionPlayer self) {
        active = true;
        this.magmaPos = magmaPos;
        self.setShiftKeyDown(true);
    }

    boolean isActive() {
        return active;
    }

    boolean tick(CompanionPlayer self, ServerLevel level) {
        if (!active) return false;
        BlockPos current = self.blockPosition();
        boolean onMagma = onMagma(level, current);
        boolean hazard = onMagma || isDownwardBubble(level, current) || isDownwardBubble(level, current.below());
        if (!self.isInWater() && !hazard) {
            reset(self);
            return false;
        }
        boolean safe = self.isInWater() && safeWater(level, current);
        if (!shouldHoldShift(hazard, safe)) {
            reset(self);
            return false;
        }
        self.setShiftKeyDown(true);
        BlockPos origin = magmaPos == null ? current.below() : magmaPos;
        BlockPos destination = escapeDestination(self.position(), origin, pos -> safeWater(level, pos));
        if (destination == null) {
            FollowModule.clearInputs(self);
            self.setShiftKeyDown(true);
            self.setDeltaMovement(Vec3.ZERO);
            applyEscapePose(self, onMagma);
            return true;
        }
        Vec3 delta = destination.getBottomCenter().subtract(self.position());
        Vec3 horizontal = new Vec3(delta.x, 0.0, delta.z);
        FollowModule.clearInputs(self);
        FollowModule.face(self, horizontal);
        FollowModule.walk(self, false, false);
        applyEscapePose(self, onMagma);
        if (onMagma) {
            Vec3 velocity = self.getDeltaMovement();
            self.setDeltaMovement(new Vec3(velocity.x, 0.0, velocity.z));
        }
        self.setShiftKeyDown(true);
        return true;
    }

    void reset(CompanionPlayer self) {
        active = false;
        magmaPos = null;
        self.setShiftKeyDown(false);
    }

    static boolean shouldHoldShift(boolean onMagmaOrDownwardBubble, boolean safeWater) {
        return onMagmaOrDownwardBubble || !safeWater;
    }

    static BlockPos escapeDestination(Vec3 origin, BlockPos magmaPos, Predicate<BlockPos> safe) {
        List<BlockPos> candidates = new ArrayList<>();
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            candidates.add(magmaPos.above().relative(direction));
        }
        BlockPos nearest = null;
        double best = Double.MAX_VALUE;
        for (BlockPos candidate : candidates) {
            if (!safe.test(candidate)) continue;
            double distance = origin.distanceToSqr(candidate.getCenter());
            if (distance < best) {
                best = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    private static boolean onMagma(ServerLevel level, BlockPos pos) {
        return isMagma(level, pos) || isMagma(level, pos.below());
    }

    private static void applyEscapePose(CompanionPlayer self, boolean onMagma) {
        if (!onMagma) {
            FollowWaterController.setSwimmingState(self, true);
            return;
        }
        self.getBlackboard().aiSwimming = false;
        self.getBlackboard().aiStandingUnderwater = true;
        self.getBlackboard().aiTunnelSwimming = false;
        self.setSwimming(false);
        self.setPose(Pose.STANDING);
    }

    private static boolean safeWater(ServerLevel level, BlockPos pos) {
        return isSafeEscapeWater(level.isLoaded(pos) && level.getFluidState(pos).is(FluidTags.WATER),
                clear(level, pos) && clear(level, pos.above()),
                isDownwardBubble(level, pos) || isDownwardBubble(level, pos.below()),
                isMagma(level, pos) || isMagma(level, pos.below()));
    }

    static boolean isSafeEscapeWater(boolean water, boolean clear, boolean downwardBubble, boolean magma) {
        return water && clear && !downwardBubble && !magma;
    }

    private static boolean clear(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static boolean isMagma(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).is(Blocks.MAGMA_BLOCK);
    }

    private static boolean isDownwardBubble(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return false;
        return level.getBlockState(pos).is(Blocks.BUBBLE_COLUMN)
                && level.getBlockState(pos).getValue(BubbleColumnBlock.DRAG_DOWN);
    }
}
