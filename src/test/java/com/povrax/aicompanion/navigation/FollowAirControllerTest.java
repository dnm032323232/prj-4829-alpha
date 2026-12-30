package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowAirControllerTest {
    @Test
    public void airThresholdsAreInclusiveAndUseRecoveryHysteresis() {
        assertEquals(45, FollowAirController.AIR_SURFACE_TRIGGER);
        assertTrue(FollowAirController.shouldStartAirSurface(45));
        assertTrue(FollowAirController.shouldStartAirSurface(0));
        assertFalse(FollowAirController.shouldStartAirSurface(46));
        assertFalse(FollowAirController.shouldStartAirSurface(90));
        assertEquals(300, FollowAirController.AIR_RESUME);
        assertFalse(FollowAirController.shouldResumeAfterAirSurface(299, 300));
        assertTrue(FollowAirController.shouldResumeAfterAirSurface(300, 300));
        assertFalse(FollowAirController.shouldResumeAfterAirSurface(300, 400));
        assertFalse(FollowAirController.shouldResumeAfterAirSurface(300, 300, true));
        assertTrue(FollowAirController.shouldResumeAfterAirSurface(300, 300, false));
        assertFalse(FollowAirController.shouldResumeAfterAirSurface(90, 300, false));
    }

    @Test
    public void activeAirSurfaceLockHoldsUntilFullSupply() {
        assertTrue(FollowAirController.shouldHoldAirSurfacing(true, 45, 300));
        assertTrue(FollowAirController.shouldHoldAirSurfacing(true, 299, 300));
        assertFalse(FollowAirController.shouldHoldAirSurfacing(true, 300, 300));
        assertFalse(FollowAirController.shouldHoldAirSurfacing(true, 301, 300));
        assertFalse(FollowAirController.shouldHoldAirSurfacing(false, 299, 300));
    }

    @Test
    public void waterBreathingUsesDepthDurationThresholdWithIntegerCast() {
        assertEquals(140, FollowAirController.requiredTicks(10.0));
        assertTrue(FollowAirController.shouldSurfaceForWaterBreathing(140, 10.0));
        assertTrue(FollowAirController.shouldWaterBreathingSurface(140, 10.0));
        assertFalse(FollowAirController.shouldSurfaceForWaterBreathing(141, 10.0));
        assertFalse(FollowAirController.shouldWaterBreathingSurface(141, 10.0));
        assertTrue(FollowAirController.shouldSurfaceForWaterBreathing(76, 1.01));
        assertFalse(FollowAirController.shouldSurfaceForWaterBreathing(77, 1.01));
        assertTrue(FollowAirController.shouldResumeWaterBreathing(true, 141, 10.0));
        assertFalse(FollowAirController.shouldResumeWaterBreathing(true, 140, 10.0));
        assertFalse(FollowAirController.shouldResumeWaterBreathing(false, 141, 10.0));
        assertTrue(FollowAirController.shouldReleaseSurfacingLock(true, true, false));
        assertTrue(FollowAirController.shouldReleaseSurfacingLock(true, false, true));
        assertFalse(FollowAirController.shouldReleaseSurfacingLock(true, false, false));
        assertFalse(FollowAirController.shouldReleaseSurfacingLock(false, true, false));
    }

    @Test
    public void blockedTunnelEscapeRequiresWaterAndClearHeadAndUsesHorizontalDirection() {
        assertTrue(FollowAirController.isEscapeCandidate(true, true, true));
        assertFalse(FollowAirController.isEscapeCandidate(false, true, true));
        assertFalse(FollowAirController.isEscapeCandidate(true, false, true));
        assertFalse(FollowAirController.isEscapeCandidate(true, true, false));
        Vec3 direction = FollowAirController.horizontalDirection(new Vec3(0.5, 64.0, 0.5),
                new BlockPos(2, 65, 0));
        assertEquals(2.0, direction.x, 0.0);
        assertEquals(0.0, direction.y, 0.0);
        assertEquals(0.0, direction.z, 0.0);
    }

    @Test
    public void sufficientWaterBreathingClearsBothSurfacingLocks() {
        CompanionBlackboard board = new CompanionBlackboard();
        board.airSurfacing = true;
        board.waterBreathingSurfacing = true;
        assertTrue(FollowAirController.releaseSurfacingLocks(board, true));
        assertFalse(board.airSurfacing);
        assertFalse(board.waterBreathingSurfacing);
        board.airSurfacing = true;
        board.waterBreathingSurfacing = true;
        assertFalse(FollowAirController.releaseSurfacingLocks(board, false));
        assertTrue(board.airSurfacing);
        assertTrue(board.waterBreathingSurfacing);
    }

    @Test
    public void noReachableExitReleasesLocksForPlayerFollow() {
        CompanionBlackboard board = new CompanionBlackboard();
        board.airSurfacing = true;
        board.waterBreathingSurfacing = true;
        assertFalse(FollowAirController.followPlayerInstead(board));
        assertFalse(board.airSurfacing);
        assertFalse(board.waterBreathingSurfacing);
    }

    @Test
    public void blockedTunnelEscapeSelectsNearestCandidateWithClearAbove() {
        BlockPos blocked = new BlockPos(1, 64, 0);
        BlockPos near = new BlockPos(2, 64, 0);
        BlockPos far = new BlockPos(4, 64, 0);
        Set<BlockPos> clearAbove = Set.of(near.above(), far.above());
        BlockPos selected = FollowAirController.nearestEscape(new Vec3(0.5, 64.0, 0.5),
                List.of(far, blocked, near),
                pos -> FollowAirController.isEscapeCandidate(true, true, clearAbove.contains(pos.above())));
        assertEquals(near, selected);
    }

    @Test
    public void surfaceBreathingUsesLevelPitchJumpAndStandingPose() {
        FollowAirController.SurfaceBreathingInput input = FollowAirController.surfaceBreathingInput();
        assertEquals(0.0F, input.pitch(), 0.0F);
        assertFalse(input.swimming());
        assertTrue(input.jumping());
        assertEquals(Pose.STANDING, input.pose());
    }

    @Test
    public void surfaceTargetFollowUsesHorizontalDistanceRegardlessOfTargetHeight() {
        Vec3 self = new Vec3(0.0, 64.0, 0.0);
        assertTrue(FollowAirController.shouldFollowSurfaceTarget(self, new Vec3(3.01, 60.0, 0.0), 3.0));
        assertTrue(FollowAirController.shouldFollowSurfaceTarget(self, new Vec3(4.0, 66.0, 0.0), 3.0));
        assertFalse(FollowAirController.shouldFollowSurfaceTarget(self, new Vec3(3.0, 60.0, 0.0), 3.0));
        assertFalse(FollowAirController.shouldFollowSurfaceTarget(self, new Vec3(2.0, 64.0, 0.0), 3.0));
        assertEquals(1.0F, FollowAirController.surfaceAirForward(self, new Vec3(4.0, 60.0, 0.0), 3.0), 0.0F);
        assertEquals(0.0F, FollowAirController.surfaceAirForward(self, new Vec3(2.0, 60.0, 0.0), 3.0), 0.0F);
    }

    @Test
    public void lowCeilingAirPocketIsNotASurfaceForStanding() {
        assertFalse(FollowAirController.isAtSurface(true, false, false));
        assertFalse(FollowAirController.isAtSurface(false, true, true));
        assertTrue(FollowAirController.isAtSurface(true, true, false));
        assertTrue(FollowAirController.isAtSurface(true, false, true));
    }

    @Test
    public void ascentRequiresWaterAndTwoClearBlocksAbove() {
        assertTrue(FollowAirController.canAscend(true, true, true));
        assertFalse(FollowAirController.canAscend(false, true, true));
        assertFalse(FollowAirController.canAscend(true, false, true));
        assertFalse(FollowAirController.canAscend(true, true, false));
    }

    @Test
    public void openSurfaceRequiresWaterBelowAndClearAirAbove() {
        BlockPos water = new BlockPos(0, 64, 0);
        Set<BlockPos> waterPositions = Set.of(water, water.below());
        Set<BlockPos> clear = Set.of(water.above(), water.above(2));
        assertTrue(FollowAirController.isOpenSurface(water, waterPositions::contains, clear::contains));
        assertFalse(FollowAirController.isOpenSurface(water, Set.of(water)::contains, clear::contains));
        assertFalse(FollowAirController.isOpenSurface(water, pos -> true, clear::contains));
        assertFalse(FollowAirController.isOpenSurface(water, waterPositions::contains,
                pos -> !pos.equals(water.above(2))));
    }
}
