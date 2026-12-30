package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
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
    public void upwardIntentAcceptsVelocityControlledAscentAndAirSurfacing() {
        assertTrue(FollowWaterCentering.hasUpwardIntent(new Vec3(0.0, 0.02, 0.0),
                Vec3.ZERO, false, false));
        assertTrue(FollowWaterCentering.hasUpwardIntent(Vec3.ZERO, Vec3.ZERO, true, false));
        assertTrue(FollowWaterCentering.hasUpwardIntent(Vec3.ZERO, Vec3.ZERO, false, true));
        assertFalse(FollowWaterCentering.hasUpwardIntent(new Vec3(0.0, 0.01, 0.0),
                new Vec3(0.0, 0.01, 0.0), false, false));
        assertFalse(FollowWaterCentering.hasUpwardIntent(new Vec3(0.0, -0.1, 0.0),
                null, false, false));
    }

    @Test
    public void rootAndCorridorIntentUseDistinctRisingRules() {
        BlockPos current = new BlockPos(0, 64, 0);
        BlockPos above = current.above();
        assertTrue(FollowWaterCentering.hasRootAscentIntent(Vec3.ZERO, Vec3.ZERO,
                current, above, false, false));
        assertTrue(FollowWaterCentering.hasRootAscentIntent(Vec3.ZERO, new Vec3(0.0, 0.06, 0.0),
                current, null, false, false));
        assertFalse(FollowWaterCentering.hasRootAscentIntent(Vec3.ZERO, new Vec3(0.0, 0.05, 0.0),
                current, null, false, false));
        assertTrue(FollowWaterCentering.isAscendingCorridor(current, above, Vec3.ZERO, false));
        assertTrue(FollowWaterCentering.isAscendingCorridor(current, null, new Vec3(0.0, 0.06, 0.0), true));
        assertFalse(FollowWaterCentering.isAscendingCorridor(current, null, new Vec3(0.0, 0.05, 0.0), true));
        assertFalse(FollowWaterCentering.isAscendingCorridor(current, null, Vec3.ZERO, true));
        assertFalse(FollowWaterCentering.isAscendingCorridor(current, null, new Vec3(0.0, 0.06, 0.0), false));
    }

    @Test
    public void nullTargetFallbackUsesDirectionThenVelocityAndReleasesDownward() {
        Vec3 velocity = new Vec3(0.0, 0.16, -1.0);
        assertVector(Vec3.ZERO, FollowWaterCentering.horizontal(null, Vec3.ZERO, Vec3.ZERO));
        assertVector(new Vec3(2.0, 0.0, 0.0), FollowWaterCentering.horizontal(null,
                new Vec3(2.0, 1.0, 0.0), velocity));
        Vec3 horizontal = FollowWaterCentering.horizontal(null, Vec3.ZERO, velocity);
        assertVector(new Vec3(0.0, 0.0, -1.0), horizontal);
        assertVector(new Vec3(0.0, -0.03, -1.28), FollowWaterCentering.ascentCeilingVelocity(
                velocity, horizontal, false, true));
    }

    @Test
    public void ceilingFallbackFindsNearestClearWaterNeighbor() {
        BlockPos current = new BlockPos(0, 64, 0);
        BlockPos east = current.east(), diagonal = current.north().east();
        assertEquals(8, FollowWaterCentering.horizontalNeighbors(current).size());
        assertEquals(east, FollowWaterCentering.nearestWaterNeighbor(current.getCenter(), current,
                Set.of(east, diagonal)::contains, pos -> true));
        assertEquals(diagonal, FollowWaterCentering.nearestWaterNeighbor(current.getCenter(), current,
                Set.of(east, diagonal)::contains, pos -> !pos.equals(east)));
        assertNull(FollowWaterCentering.nearestWaterNeighbor(current.getCenter(), current,
                Set.of(east)::contains, pos -> false));
    }

    @Test
    public void ascentCorridorHoldsOffCenterOnlyWhenBlockedOrTight() {
        BlockPos current = new BlockPos(0, 64, 0);
        Vec3 columnCenter = new Vec3(0.5, 64.0, 0.5);
        assertEquals(0.15, FollowWaterCentering.ASCENT_CORRIDOR_TOLERANCE, 0.0);
        assertEquals(0.24, FollowWaterCentering.ASCENT_CORRIDOR_SPEED, 0.0);
        assertFalse(FollowWaterCentering.shouldHoldAscentCorridor(0.15, true));
        assertTrue(FollowWaterCentering.shouldHoldAscentCorridor(0.1501, true));
        assertFalse(FollowWaterCentering.shouldHoldAscentCorridor(0.5, false));

        Vec3 velocity = new Vec3(0.1, 0.16, -0.1);
        Vec3 offCenter = columnCenter.add(0.5, 0.0, 0.0);
        assertVector(velocity, FollowWaterCentering.ascentCorridorVelocity(velocity, offCenter,
                current, null, true, false, true));
        assertVector(new Vec3(-0.24, 0.0, 0.0), FollowWaterCentering.ascentCorridorVelocity(
                velocity, offCenter, current, null, true, true, false));
    }

    @Test
    public void centeredAscentLocksToColumnAndDirectlyAboveUsesClimbColumn() {
        BlockPos current = new BlockPos(0, 64, 0);
        BlockPos above = current.above();
        BlockPos diagonal = current.east().above();
        assertEquals(above, FollowWaterCentering.ascentColumn(current, above));
        assertEquals(current, FollowWaterCentering.ascentColumn(current, diagonal));

        Vec3 velocity = new Vec3(0.4, -0.2, 0.3);
        Vec3 nearCenter = new Vec3(0.6, 64.0, 0.5);
        assertVector(new Vec3(-0.1, 0.16, 0.0), FollowWaterCentering.ascentCorridorVelocity(
                velocity, nearCenter, current, null, true, false, true));
        assertVector(new Vec3(0.0, 0.16, 0.0), FollowWaterCentering.ascentCorridorVelocity(
                velocity, new Vec3(0.5, 64.0, 0.5), current, null, true, false, true));
        assertVector(new Vec3(-0.24, 0.0, 0.0), FollowWaterCentering.ascentCorridorVelocity(
                velocity, new Vec3(0.8, 65.0, 0.5), current, above, true, true, false));
        assertVector(velocity, FollowWaterCentering.ascentCorridorVelocity(velocity, nearCenter,
                current, null, true, true, false));
        assertVector(new Vec3(0.1, -0.03, -0.1), FollowWaterCentering.ascentCorridorVelocity(
                new Vec3(0.1, 0.16, -0.1), nearCenter, current, null, true, true, false));
        assertVector(velocity, FollowWaterCentering.ascentCorridorVelocity(velocity, nearCenter,
                current, null, false, true, true));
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
        assertVector(new Vec3(0.268, -0.03, 0.124),
                FollowWaterCentering.ascentCeilingVelocity(velocity, direction, false));
        assertVector(new Vec3(0.1, -0.03, -0.1), FollowWaterCentering.ascentCeilingVelocity(
                velocity, Vec3.ZERO, false));
        assertVector(new Vec3(0.0, -0.03, 0.0), FollowWaterCentering.ascentCeilingVelocity(
                new Vec3(0.0, 0.16, 0.0), Vec3.ZERO, false, true));
        assertVector(new Vec3(0.168, 0.16, 0.224), FollowWaterCentering.ascentCeilingVelocity(
                new Vec3(0.0, 0.0, 0.0), direction, true, true));
        assertEquals(0.2, FollowWaterCentering.ASCENT_CEILING_LIFT, 0.0);
        assertEquals(0.28, FollowWaterCentering.ASCENT_SLIDE_SPEED, 0.0);
        assertEquals(-0.03, FollowWaterCentering.ASCENT_CEILING_Y_SPEED, 0.0);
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
