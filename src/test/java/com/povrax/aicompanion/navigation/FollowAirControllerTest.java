package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowAirControllerTest {
    @Test
    public void airThresholdsAreInclusiveAndUseRecoveryHysteresis() {
        assertTrue(FollowAirController.shouldStartAirSurface(90));
        assertTrue(FollowAirController.shouldStartAirSurface(0));
        assertFalse(FollowAirController.shouldStartAirSurface(91));
        assertFalse(FollowAirController.shouldResumeAfterAirSurface(239));
        assertTrue(FollowAirController.shouldResumeAfterAirSurface(240));
        assertTrue(FollowAirController.shouldResumeAfterAirSurface(300));
        assertFalse(FollowAirController.shouldResumeAfterAirSurface(300, true));
        assertTrue(FollowAirController.shouldResumeAfterAirSurface(300, false));
        assertFalse(FollowAirController.shouldResumeAfterAirSurface(90, false));
    }

    @Test
    public void waterBreathingUsesDepthDurationThresholdWithIntegerCast() {
        assertEquals(140, FollowAirController.requiredTicks(10.0));
        assertTrue(FollowAirController.shouldSurfaceForWaterBreathing(140, 10.0));
        assertFalse(FollowAirController.shouldSurfaceForWaterBreathing(141, 10.0));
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
    public void surfaceBreathingUsesLevelPitchJumpAndStandingPose() {
        FollowAirController.SurfaceBreathingInput input = FollowAirController.surfaceBreathingInput();
        assertEquals(0.0F, input.pitch(), 0.0F);
        assertFalse(input.swimming());
        assertTrue(input.jumping());
        assertEquals(Pose.STANDING, input.pose());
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
        Set<BlockPos> waterPositions = Set.of(water);
        Set<BlockPos> clear = Set.of(water.above(), water.above(2));
        assertTrue(FollowAirController.isOpenSurface(water, waterPositions::contains, clear::contains));
        assertFalse(FollowAirController.isOpenSurface(water, pos -> true, clear::contains));
        assertFalse(FollowAirController.isOpenSurface(water, waterPositions::contains,
                pos -> !pos.equals(water.above(2))));
    }
}
