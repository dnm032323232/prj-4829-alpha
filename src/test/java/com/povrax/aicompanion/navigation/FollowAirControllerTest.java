package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Pose;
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
        assertTrue(FollowAirController.shouldWaterBreathingSurface(140, 10.0));
        assertFalse(FollowAirController.shouldWaterBreathingSurface(141, 10.0));
        assertTrue(FollowAirController.shouldWaterBreathingSurface(76, 1.01));
        assertFalse(FollowAirController.shouldWaterBreathingSurface(77, 1.01));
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
