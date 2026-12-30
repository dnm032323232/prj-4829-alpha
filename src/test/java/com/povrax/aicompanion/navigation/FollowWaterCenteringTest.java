package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowWaterCenteringTest {
    @Test
    public void narrowPassageDetectsCeilingAndHorizontalSidesOnly() {
        BlockPos pos = new BlockPos(0, 64, 0);
        assertTrue(FollowWaterCentering.isNarrowPassage(pos, Set.of(pos.above())::contains));
        assertTrue(FollowWaterCentering.isNarrowPassage(pos, Set.of(pos.east())::contains));
        assertFalse(FollowWaterCentering.isNarrowPassage(pos, Set.of(pos.below())::contains));
        assertFalse(FollowWaterCentering.isNarrowPassage(pos, candidate -> false));
    }

    @Test
    public void solidCeilingLowersOnlyTheSwimmerTarget() {
        BlockPos pos = new BlockPos(1, 64, 2);
        assertVector(new Vec3(1.5, 64.20, 2.5), FollowWaterCentering.swimmerCenter(pos, true));
        assertVector(pos.getCenter(), FollowWaterCentering.swimmerCenter(pos, false));

        Vec3 selfPos = new Vec3(0.2, 64.2, 0.4);
        Vec3 actual = FollowWaterCentering.narrowCenterVelocity(Vec3.ZERO, selfPos,
                new BlockPos(0, 64, 0), pos, false, true);
        assertVector(FollowWaterCentering.centeredVelocity(Vec3.ZERO,
                FollowWaterCentering.swimmerCenter(pos, true).subtract(selfPos)), actual);
    }

    @Test
    public void centerDecisionRequiresNarrowWaterAndSkipsOpenWaterPull() {
        BlockPos next = new BlockPos(1, 64, 0);
        Vec3 center = next.getCenter();
        assertFalse(FollowWaterCentering.shouldCenter(center.add(0.3, 0.0, 0.0), next, true, false));
        assertFalse(FollowWaterCentering.shouldCenter(center, next, true, false));
        assertTrue(FollowWaterCentering.shouldCenter(center, next, true, true));
        assertFalse(FollowWaterCentering.shouldCenter(center.add(0.3, 0.0, 0.0), next, false, true));
    }

    @Test
    public void tunnelFlagOrEitherNarrowNodeDisablesLookAhead() {
        assertTrue(FollowWaterCentering.shouldCenterNext(true, false, false));
        assertTrue(FollowWaterCentering.shouldCenterNext(false, true, false));
        assertTrue(FollowWaterCentering.shouldCenterNext(false, false, true));
        assertFalse(FollowWaterCentering.shouldCenterNext(false, false, false));
    }

    @Test
    public void swimmingNarrowCenterAlignsCurrentAxisAndNextFullCenter() {
        BlockPos current = new BlockPos(0, 64, 0);
        BlockPos next = new BlockPos(1, 64, 0);
        Vec3 selfPos = new Vec3(0.2, 64.2, 0.4);

        Vec3 actual = FollowWaterCentering.narrowCenterVelocity(Vec3.ZERO, selfPos, current, next, true);
        assertVector(new Vec3(0.38125, 0.075, 0.04375), actual);
        Vec3 nextOnly = FollowWaterCentering.narrowCenterVelocity(Vec3.ZERO, selfPos, current, next, false);
        assertVector(new Vec3(0.325, 0.075, 0.025), nextOnly);
    }

    @Test
    public void centerPullUsesFullThreeDimensionalDeltaAtQuarterStrength() {
        Vec3 velocity = new Vec3(0.2, -0.1, 0.4);
        Vec3 delta = new Vec3(0.6, 0.5, -0.2);
        Vec3 expected = new Vec3(0.3, 0.05, 0.25);
        assertVector(expected, FollowWaterCentering.centeredVelocity(velocity, delta));
        assertEquals(0.25, FollowWaterCentering.CENTER_PULL, 0.0);
    }

    @Test
    public void ascentPullsHorizontalVelocityToCurrentVoxelAxisAt035() {
        BlockPos current = new BlockPos(2, 64, -3);
        Vec3 selfPos = new Vec3(2.2, 64.4, -2.8);
        Vec3 velocity = new Vec3(0.4, -0.2, -0.1);
        Vec3 actual = FollowWaterCentering.ascentCenterVelocity(velocity, selfPos, current,
                new Vec3(0.3, 0.2, 0.1));
        assertVector(new Vec3(0.365, -0.2, 0.04), actual);
        assertEquals(0.35, FollowWaterCentering.ASCENT_CENTER_PULL, 0.0);
    }

    @Test
    public void ascentCenteringRequiresDirectionAbovePointOne() {
        BlockPos current = new BlockPos(0, 64, 0);
        Vec3 selfPos = new Vec3(0.2, 64.2, 0.4);
        Vec3 velocity = new Vec3(0.2, 0.16, 0.4);
        assertVector(velocity, FollowWaterCentering.ascentCenterVelocity(velocity, selfPos, current,
                new Vec3(0.2, 0.1, 0.4)));
        assertVector(velocity, FollowWaterCentering.ascentCenterVelocity(velocity, selfPos, current,
                new Vec3(0.2, -0.2, 0.4)));
        assertVector(velocity, FollowWaterCentering.ascentCenterVelocity(velocity, selfPos, current, null));
        Vec3 ascending = FollowWaterCentering.ascentCenterVelocity(velocity, selfPos, current,
                new Vec3(0.2, 0.1001, 0.4));
        assertVector(new Vec3(0.235, 0.16, 0.295), ascending);
    }

    @Test
    public void ceilingSlideRequiresUpwardIntentAndContinuesAtZero() {
        BlockPos above = new BlockPos(0, 65, 0);
        assertTrue(FollowWaterCentering.shouldAscentSlide(new Vec3(0.0, 0.16, 0.0), 64.0, above));
        assertFalse(FollowWaterCentering.shouldAscentSlide(new Vec3(0.0, 0.0, 0.0), 64.0, above));
        assertFalse(FollowWaterCentering.shouldAscentSlide(new Vec3(0.0, -0.02, 0.0), 64.0, above));
        assertTrue(FollowWaterCentering.shouldContinueCeilingSlide(new Vec3(0.0, 0.0, 0.0), 64.0, above, true));
        assertFalse(FollowWaterCentering.shouldContinueCeilingSlide(new Vec3(0.0, 0.0, 0.0), 64.0, above, false));
        assertFalse(FollowWaterCentering.shouldContinueCeilingSlide(new Vec3(0.0, 0.16, 0.0), 65.0, above, true));
        assertFalse(FollowWaterCentering.shouldContinueCeilingSlide(new Vec3(0.0, 0.16, 0.0), 64.0, null, true));
    }

    @Test
    public void ceilingSlideUsesPointTwoEightAndClampsOnlyWhenBlocked() {
        Vec3 velocity = new Vec3(0.1, 0.16, -0.1);
        Vec3 direction = new Vec3(3.0, 0.0, 4.0);
        assertVector(new Vec3(0.268, 0.16, 0.124),
                FollowWaterCentering.ascentCeilingVelocity(velocity, direction, true));
        assertVector(new Vec3(0.268, 0.0, 0.124),
                FollowWaterCentering.ascentCeilingVelocity(velocity, direction, false));
        assertVector(new Vec3(0.1, 0.0, -0.1), FollowWaterCentering.ascentCeilingVelocity(
                velocity, Vec3.ZERO, false));
        assertVector(new Vec3(0.168, 0.16, 0.224), FollowWaterCentering.ascentCeilingVelocity(
                new Vec3(0.0, 0.0, 0.0), direction, true, true));
        assertEquals(0.2, FollowWaterCentering.ASCENT_CEILING_LIFT, 0.0);
        assertEquals(0.28, FollowWaterCentering.ASCENT_SLIDE_SPEED, 0.0);
        assertEquals(0.0, FollowWaterCentering.ASCENT_CEILING_Y_SPEED, 0.0);
        assertVector(new Vec3(0.1, 0.16, -0.1), FollowWaterCentering.resumeRisingVelocity(
                new Vec3(0.1, 0.0, -0.1), true));
        assertVector(velocity, FollowWaterCentering.resumeRisingVelocity(velocity, false));
    }

    private static void assertVector(Vec3 expected, Vec3 actual) {
        assertEquals(expected.x, actual.x, 0.000001);
        assertEquals(expected.y, actual.y, 0.000001);
        assertEquals(expected.z, actual.z, 0.000001);
    }
}
