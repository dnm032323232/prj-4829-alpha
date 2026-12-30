package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Seeks a clear magma-top position while following an underwater magma target or recovering air. */
final class FollowMagmaController {
    static final int SEARCH_RADIUS = 12;
    static final int LOW_AIR_TRIGGER = FollowAirController.AIR_SURFACE_TRIGGER;
    static final int AIR_RESUME = 240; // Magma recovery keeps its established threshold.
    private static final double ARRIVAL_DISTANCE_SQR = 0.25;
    private boolean active;
    private BlockPos magmaPos;
    private boolean targetWasOnMagma;
    private final FollowMagmaEscape escape = new FollowMagmaEscape();

    boolean tick(CompanionPlayer self, ServerPlayer target, ServerLevel level, CompanionBlackboard board) {
        if (board.aiShoreExitActive) return false;
        if (escape.isActive()) return tickEscape(self, level);
        if (!board.isFollowing() || !self.isInWater()) {
            reset(self);
            return false;
        }
        boolean targetOnMagma = isTargetOnMagma(level, target);
        int air = self.getAirSupply();
        boolean waterBreathing = self.hasEffect(MobEffects.WATER_BREATHING);
        if (!active) {
            boolean reachableOpenSurface = !targetOnMagma && air <= LOW_AIR_TRIGGER && !waterBreathing
                    && hasReachableOpenSurface(self);
            if (!shouldTrigger(true, targetOnMagma, air, waterBreathing, reachableOpenSurface)) {
                reset(self);
                return false;
            }
            active = true;
            targetWasOnMagma = targetOnMagma;
        } else if (shouldEscape(targetWasOnMagma, targetOnMagma, air)) {
            return beginEscape(self);
        }
        targetWasOnMagma = targetOnMagma;
        BlockPos targetMagma = targetOnMagma ? target.blockPosition().below() : null;
        BlockPos selected = findMagma(level, self.blockPosition(), targetMagma);
        if (selected == null) {
            reset(self);
            return false;
        }
        magmaPos = selected;
        move(self, selected.above(), board);
        FollowRotation.faceTargetSoft(self, target);
        return true;
    }

    static boolean shouldTrigger(boolean inWater, boolean targetOnMagma, int air, boolean waterBreathing) {
        return shouldTrigger(inWater, targetOnMagma, air, waterBreathing, false);
    }

    static boolean shouldTrigger(boolean inWater, boolean targetOnMagma, int air, boolean waterBreathing,
                                 boolean reachableOpenSurface) {
        return inWater && (targetOnMagma || air <= LOW_AIR_TRIGGER && !waterBreathing
                && !reachableOpenSurface);
    }

    static boolean shouldRelease(boolean targetOnMagma, int air) {
        return !targetOnMagma && air >= AIR_RESUME;
    }

    static boolean shouldEscape(boolean targetWasOnMagma, boolean targetOnMagma, int air) {
        return targetWasOnMagma && !targetOnMagma || shouldRelease(targetOnMagma, air);
    }

    private boolean hasReachableOpenSurface(CompanionPlayer self) {
        BlockPos eye = BlockPos.containing(self.getX(), self.getEyeY(), self.getZ());
        return FollowAirEscape.find(self, eye) != null;
    }

    static boolean isTargetOnMagma(ServerLevel level, ServerPlayer target) {
        if (target == null) return false;
        BlockPos below = target.blockPosition().below();
        return isTargetOnMagma(target.isUnderWater(),
                level.isLoaded(below) && level.getBlockState(below).is(Blocks.MAGMA_BLOCK));
    }

    static boolean isTargetOnMagma(boolean underwater, boolean magmaBelow) {
        return underwater && magmaBelow;
    }

    static boolean withinSearchRadius(double distanceSqr) {
        return distanceSqr <= SEARCH_RADIUS * SEARCH_RADIUS;
    }

    private boolean beginEscape(CompanionPlayer self) {
        active = false;
        targetWasOnMagma = false;
        escape.start(magmaPos, self);
        return tickEscape(self, self.serverLevel());
    }

    private boolean tickEscape(CompanionPlayer self, ServerLevel level) {
        boolean escaping = escape.tick(self, level);
        if (!escaping) magmaPos = null;
        return escaping;
    }

    private BlockPos findMagma(ServerLevel level, BlockPos origin, BlockPos targetMagma) {
        List<BlockPos> candidates = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(
                origin.offset(-SEARCH_RADIUS, -SEARCH_RADIUS, -SEARCH_RADIUS),
                origin.offset(SEARCH_RADIUS, SEARCH_RADIUS, SEARCH_RADIUS))) {
            if (!level.isLoaded(pos) || !level.getBlockState(pos).is(Blocks.MAGMA_BLOCK)) continue;
            if (!withinSearchRadius(origin.getCenter().distanceToSqr(pos.getCenter()))) continue;
            candidates.add(pos.immutable());
        }
        return selectMagma(origin.getCenter(), targetMagma, origin, candidates, pos -> isEmptyMagma(level, pos));
    }

    static BlockPos selectMagma(Vec3 origin, BlockPos targetMagma, List<BlockPos> candidates,
                                Predicate<BlockPos> empty) {
        return selectMagma(origin, targetMagma, null, candidates, empty);
    }

    static BlockPos selectMagma(Vec3 origin, BlockPos targetMagma, BlockPos playerPos,
                                List<BlockPos> candidates, Predicate<BlockPos> empty) {
        if (targetMagma != null && candidates.contains(targetMagma) && !targetMagma.equals(playerPos)) {
            BlockPos adjacent = nearest(origin, candidates,
                    pos -> !pos.equals(targetMagma) && isAdjacent(targetMagma, pos) && empty.test(pos), playerPos);
            return adjacent != null ? adjacent : targetMagma;
        }
        BlockPos nearestEmpty = nearest(origin, candidates, empty, playerPos);
        return nearestEmpty != null ? nearestEmpty : nearest(origin, candidates, pos -> true, playerPos);
    }

    private static BlockPos nearest(Vec3 origin, List<BlockPos> candidates, Predicate<BlockPos> filter,
                                    BlockPos playerPos) {
        BlockPos nearest = null;
        double best = Double.MAX_VALUE;
        for (BlockPos candidate : candidates) {
            if (candidate.equals(playerPos) || !filter.test(candidate)) continue;
            double distance = origin.distanceToSqr(candidate.getCenter());
            if (distance < best) {
                best = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    static boolean isAdjacent(BlockPos first, BlockPos second) {
        int distance = Math.abs(first.getX() - second.getX()) + Math.abs(first.getY() - second.getY())
                + Math.abs(first.getZ() - second.getZ());
        return distance == 1;
    }

    private static boolean isEmptyMagma(ServerLevel level, BlockPos pos) {
        return clear(level, pos.above()) && clear(level, pos.above(2));
    }

    private static boolean clear(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private void move(CompanionPlayer self, BlockPos destination, CompanionBlackboard board) {
        Vec3 delta = destination.getBottomCenter().subtract(self.position());
        if (self.blockPosition().equals(destination) || delta.lengthSqr() <= ARRIVAL_DISTANCE_SQR) {
            stand(self, board);
            return;
        }
        FollowWaterInput.waterInput(self, delta, false, false, true);
        self.setShiftKeyDown(true);
        FollowMagmaProtection.protectController(self, destination);
        Vec3 velocity = self.getDeltaMovement();
        self.setDeltaMovement(new Vec3(velocity.x, FollowWaterController.divingVerticalSpeed(delta.y), velocity.z));
    }

    private void stand(CompanionPlayer self, CompanionBlackboard board) {
        board.aiSwimming = false;
        board.aiStandingUnderwater = true;
        board.aiTunnelSwimming = false;
        FollowModule.clearInputs(self);
        self.setDeltaMovement(seatingVelocity(self.getDeltaMovement()));
        self.setSwimming(false);
        MagmaInput input = inputAtDestination();
        self.setPose(input.pose());
        self.setShiftKeyDown(input.shift());
    }

    static Vec3 seatingVelocity(Vec3 velocity) {
        return new Vec3(velocity.x * 0.2, Math.min(velocity.y, -0.08), velocity.z * 0.2);
    }

    void reset(CompanionPlayer self) {
        boolean wasActive = active || magmaPos != null || escape.isActive();
        active = false;
        magmaPos = null;
        targetWasOnMagma = false;
        escape.reset(self);
        if (wasActive) FollowWaterController.resetSwimming(self);
    }

    record MagmaInput(Pose pose, boolean shift) {
    }

    static MagmaInput inputAtDestination() {
        FollowMagmaProtection.ProtectionInput input = FollowMagmaProtection.crouchInput();
        return new MagmaInput(input.pose(), input.shift());
    }
}
