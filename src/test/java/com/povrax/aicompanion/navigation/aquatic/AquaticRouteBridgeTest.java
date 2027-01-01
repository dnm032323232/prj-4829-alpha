package com.povrax.aicompanion.navigation.aquatic;

import com.povrax.aicompanion.navigation.aquatic.AquaticHazardAndAir.EmergencyIntent;
import com.povrax.aicompanion.navigation.aquatic.AquaticHazardAndAir.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.Test;

import java.util.List; import java.util.UUID;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AquaticRouteBridgeTest {
    @Test public void resolvesGroundedAirborneUnderwaterAndSurfaceGoals() {
        BlockPos target = new BlockPos(4, 80, -2);
        BlockPos support = target.below(8);
        assertEquals(target, AquaticRouteBridge.resolveGoal(target, false, false, true, null,
                pos -> pos.equals(support)));
        assertEquals(support.above(), AquaticRouteBridge.resolveGoal(target, false, false, false, null,
                pos -> pos.equals(support)));
        assertEquals(target, AquaticRouteBridge.resolveGoal(target, true, true, false, null,
                pos -> false));
        BlockPos surface = target.above();
        assertEquals(surface, AquaticRouteBridge.resolveGoal(target, false, true, false, surface,
                pos -> false));
        assertNull(AquaticRouteBridge.selectGoal(false, false, target, surface));
    }

    @Test public void surfaceGoalRequiresSurfaceTargetOpenSurfaceAndClearAir() {
        BlockPos surface = new BlockPos(0, 64, 0);
        assertEquals(surface.above(), AquaticRouteBridge.surfaceGoal(surface, true, true, true));
        assertEquals(surface, AquaticRouteBridge.surfaceGoal(surface, false, true, true));
        assertEquals(surface, AquaticRouteBridge.surfaceGoal(surface, true, false, true));
        assertEquals(surface, AquaticRouteBridge.surfaceGoal(surface, true, true, false));
        assertNull(AquaticRouteBridge.surfaceGoal(null, true, true, true));
    }

    @Test public void depthClassificationSelectsSurfaceOrUnderwaterNodes() {
        assertFalse(AquaticRouteBridge.isUnderwaterTarget(true, true, false));
        assertTrue(AquaticRouteBridge.isUnderwaterTarget(true, false, false));
        assertTrue(AquaticRouteBridge.isUnderwaterTarget(true, false, true));
        assertTrue(AquaticRouteBridge.isUnderwaterTarget(false, false, true));
        assertFalse(AquaticRouteBridge.isUnderwaterTarget(false, true, false));
    }

    @Test public void emergencyPrecedesShoreLatchAndNormalMotion() {
        EmergencyIntent air = new EmergencyIntent(Kind.AIR, BlockPos.ZERO, false, false);
        assertEquals(AquaticRouteBridge.Mode.EMERGENCY,
                AquaticRouteBridge.mode(air, true, true, true));
        assertEquals(AquaticRouteBridge.Mode.SHORE,
                AquaticRouteBridge.mode(null, true, true, true));
        assertEquals(AquaticRouteBridge.Mode.NORMAL,
                AquaticRouteBridge.mode(null, false, true, true));
        assertEquals(AquaticRouteBridge.Mode.NONE,
                AquaticRouteBridge.mode(null, false, false, true));
        assertFalse(AquaticRouteBridge.shoreLatchForBoard(true, true));
        assertTrue(AquaticRouteBridge.shoreLatchForBoard(false, true));
        assertFalse(AquaticRouteBridge.shoreLatchForBoard(false, false));
    }

    @Test public void magmaOxygenIntentKeepsEmergencyPriority() {
        EmergencyIntent magma = AquaticHazardAndAir.magmaIntent(BlockPos.ZERO);
        assertEquals(AquaticRouteBridge.Mode.EMERGENCY, AquaticRouteBridge.mode(magma, true, true, true));
        assertFalse(magma.shift());
        assertFalse(magma.swimming());
    }

    @Test public void refreshUsesFifteenTicksTwoPointFiveMovementAndStalledProgress() {
        Vec3 origin = new Vec3(0.0, 64.0, 0.0);
        assertTrue(AquaticRouteBridge.shouldRefresh(null, origin, 0, 0));
        assertFalse(AquaticRouteBridge.shouldRefresh(origin, origin, 100, 114));
        assertTrue(AquaticRouteBridge.shouldRefresh(origin, origin, 100, 115));
        assertFalse(AquaticRouteBridge.shouldRefresh(origin, origin.add(2.5, 0.0, 0.0), 100, 101));
        assertTrue(AquaticRouteBridge.shouldRefresh(origin, origin.add(2.5001, 0.0, 0.0), 100, 101));
        assertFalse(AquaticRouteBridge.shouldRefreshStalled(origin, origin, 100, 114));
        assertTrue(AquaticRouteBridge.shouldRefreshStalled(origin, origin, 100, 115));
        assertFalse(AquaticRouteBridge.shouldRefreshStalled(origin, origin.add(0.2, 0.0, 0.0), 100, 115));
    }

    @Test public void failedRouteRefreshWaitsTenTicksUnlessTargetMoves() {
        Vec3 origin = new Vec3(0.0, 64.0, 0.0);
        assertEquals(10, AquaticRouteBridge.FAILED_ROUTE_REFRESH_TICKS);
        assertTrue(AquaticRouteBridge.shouldRefreshFailedRoute(null, origin, 0, 0));
        assertFalse(AquaticRouteBridge.shouldRefreshFailedRoute(origin, origin, 100, 109));
        assertTrue(AquaticRouteBridge.shouldRefreshFailedRoute(origin, origin, 100, 110));
        assertFalse(AquaticRouteBridge.shouldRefreshFailedRoute(origin, origin.add(2.5, 0.0, 0.0), 100, 101));
        assertTrue(AquaticRouteBridge.shouldRefreshFailedRoute(origin, origin.add(2.5001, 0.0, 0.0), 100, 101));
        BlockPos start = new BlockPos(0, 64, 0), goal = start.offset(4, 0, 0);
        assertTrue(AquaticRouteBridge.isFailedRoute(List.of(), goal));
        assertTrue(AquaticRouteBridge.isFailedRoute(List.of(start), goal));
        assertTrue(AquaticRouteBridge.isFailedRoute(List.of(start, start.east()), goal));
        assertFalse(AquaticRouteBridge.isFailedRoute(List.of(start, goal), goal));
    }

    @Test public void routeProgressionAndRemainingSnapshotsStayBounded() {
        List<BlockPos> route = List.of(new BlockPos(0, 64, 0), new BlockPos(1, 64, 0),
                new BlockPos(2, 64, 0));
        assertEquals(route.subList(1, 3), AquaticRouteBridge.remainingRoute(route, 1));
        assertEquals(route, AquaticRouteBridge.remainingRoute(route, -1));
        assertEquals(List.of(), AquaticRouteBridge.remainingRoute(route, 9));
        assertTrue(AquaticRouteBridge.shouldAdvance(new Vec3(0.2, 0.0, 0.0), Vec3.ZERO, true, 0.35));
        assertFalse(AquaticRouteBridge.shouldAdvance(new Vec3(0.8, 0.0, 0.0),
                new Vec3(0.8, 0.0, 0.0), true, 0.35));
    }

    @Test public void routeSnapshotDoesNotShortenForLookahead() {
        List<BlockPos> route = List.of(new BlockPos(0, 64, 0), new BlockPos(1, 64, 0),
                new BlockPos(2, 64, 0), new BlockPos(3, 64, 0));
        assertEquals(route.subList(1, 4), AquaticRouteBridge.remainingRoute(route, 1));
        assertEquals(route, AquaticRouteBridge.remainingRoute(route, 0));
    }

    @Test public void exhaustedRouteContinuesOnlyTowardDifferentGoal() {
        BlockPos start = new BlockPos(0, 64, 0), goal = start.offset(40, 0, 0);
        List<BlockPos> route = List.of(start, start.east());
        assertTrue(AquaticRouteBridge.shouldRecalculateExhaustedRoute(route, 2, start, goal));
        assertTrue(AquaticRouteBridge.shouldRecalculateExhaustedRoute(List.of(start), 0, start, goal));
        assertFalse(AquaticRouteBridge.shouldRecalculateExhaustedRoute(route, 2, goal, goal));
        assertFalse(AquaticRouteBridge.shouldRecalculateExhaustedRoute(List.of(), 0, start, goal));
    }

    @Test public void emptyRouteDoesNotBecomeADirectGoalShortcut() {
        assertEquals(Vec3.ZERO, AquaticRouteBridge.selectSteeringTarget(new FakeAccess(), List.of(), 0,
                Vec3.ZERO, Vec3.ZERO));
        assertEquals(List.of(), AquaticRouteBridge.remainingRoute(List.of(), 0));
    }

    @Test public void underwaterSteeringUsesImmediateNodeCenterAndShoreBottomCenter() {
        BlockPos water = new BlockPos(0, 64, 0), shore = water.east();
        FakeAccess access = new FakeAccess(water);
        assertEquals(water.getCenter(), AquaticRouteBridge.underwaterNodeCenter(access, water));
        assertEquals(shore.getBottomCenter(), AquaticRouteBridge.underwaterNodeCenter(access, shore));
    }

    @Test public void magmaStandsUseBottomCenterForRouting() {
        BlockPos magma = new BlockPos(0, 64, 0), stand = magma.above();
        FakeAccess access = new FakeAccess(stand, stand.above());
        access.magma.add(magma);
        assertEquals(stand.getBottomCenter(), AquaticRouteBridge.underwaterNodeCenter(access, stand));
        access.bubbles.add(stand);
        assertEquals(stand.getBottomCenter(), AquaticRouteBridge.underwaterNodeCenter(access, stand));
        assertEquals(stand.getBottomCenter(), AquaticRouteBridge.selectSteeringTarget(access, List.of(stand), 0,
                Vec3.ZERO, Vec3.ZERO));
    }

    @Test public void lookAheadSelectsFarthestClearWaterCenterWithinTwoNodes() {
        BlockPos start = new BlockPos(0, 64, 0), next = start.east();
        BlockPos farther = next.east(), last = farther.east();
        FakeAccess access = new FakeAccess(start, next, farther, last);
        Vec3 target = AquaticRouteBridge.selectSteeringTarget(access, List.of(start, next, farther, last), 1,
                start.getCenter(), Vec3.ZERO);
        assertEquals(last.getCenter(), target);
        assertEquals(Vec3.ZERO, AquaticRouteBridge.selectSteeringTarget(access, List.of(), 0,
                start.getCenter(), Vec3.ZERO));
    }

    @Test public void lookAheadStopsAtBlockedShoreAndTightTurnNodes() {
        BlockPos start = new BlockPos(0, 64, 0), next = start.east(), blocked = next.east();
        FakeAccess access = new FakeAccess(start, next, blocked);
        access.blocked.add(blocked);
        assertEquals(next.getCenter(), AquaticRouteBridge.selectSteeringTarget(access,
                List.of(start, next, blocked), 1, start.getCenter(), Vec3.ZERO));
        BlockPos turn = next.south();
        FakeAccess turning = new FakeAccess(start, next, turn);
        assertEquals(next.getCenter(), AquaticRouteBridge.selectSteeringTarget(turning,
                List.of(start, next, turn), 1, start.getCenter(), Vec3.ZERO));
        BlockPos shore = next.east();
        FakeAccess shoreAccess = new FakeAccess(start, next);
        assertEquals(next.getCenter(), AquaticRouteBridge.selectSteeringTarget(shoreAccess,
                List.of(start, next, shore), 1, start.getCenter(), Vec3.ZERO));
    }

    @Test public void lowOpeningAndFinalWaterNodeUseSafeTargets() {
        BlockPos water = new BlockPos(0, 64, 0);
        FakeAccess access = new FakeAccess(water);
        access.blocked.add(water.above());
        Vec3 low = AquaticRouteBridge.underwaterNodeCenter(access, water);
        assertTrue(AquaticRouteBridge.isLowOpening(access, water));
        assertEquals(water.getY() + 0.06, low.y, 0.0);
        Vec3 from = new Vec3(water.getX() + 0.94, low.y, water.getZ() + 0.5);
        Vec3 held = AquaticRouteBridge.finalWaterNodeTarget(access, water, from, true);
        assertEquals(from.x, held.x, 0.0); assertEquals(from.z, held.z, 0.0); assertEquals(low.y, held.y, 0.0);
        Vec3 outside = new Vec3(water.getX() + 0.96, low.y, water.getZ() + 0.5);
        assertEquals(low, AquaticRouteBridge.finalWaterNodeTarget(access, water, outside, true));
        assertEquals(low, AquaticRouteBridge.finalWaterNodeTarget(access, water, from, false));
    }

    @Test public void proximityHoldIsNotQueriedDuringSurfaceBob() {
        boolean[] queried = {false};
        assertFalse(AquaticRouteBridge.shouldUseProximityHold(true, true, true, () -> {
            queried[0] = true;
            return true;
        }));
        assertFalse(queried[0]);
        assertTrue(AquaticRouteBridge.shouldUseProximityHold(true, false, true, () -> true));
        assertFalse(AquaticRouteBridge.shouldUseProximityHold(false, false, true, () -> true));
        assertFalse(AquaticRouteBridge.shouldUseProximityHold(true, false, false, () -> true));
    }

    @Test public void aquaticDryTargetBypassesProximityHoldWithoutQuery() {
        boolean[] queried = {false};
        assertFalse(AquaticRouteBridge.shouldUseProximityHold(true, false, true, true, true, () -> {
            queried[0] = true;
            return true;
        }));
        assertFalse(queried[0]);
        assertTrue(AquaticRouteBridge.shouldUseProximityHold(true, false, true, true, false, () -> true));
        assertTrue(AquaticRouteBridge.shouldUseProximityHold(true, false, true, false, true, () -> true));
    }

    @Test public void shorelineHandoffReleasesOnlyOnDryGroundOrWaterTarget() {
        assertTrue(AquaticMotionController.shouldClearShore(false, true, false, false, false));
        assertFalse(AquaticMotionController.shouldClearShore(true, true, false, false, false));
        assertTrue(AquaticMotionController.shouldClearShore(true, false, true, false, true));
        assertTrue(AquaticMotionController.shouldClearShore(true, false, false, true, true));
    }

    @Test public void globalSearchBudgetRotatesFourOwnersAndQueuedStepIsSafe() {
        AquaticRouteBridge.resetSearchScheduler(); UUID[] ids = new UUID[8]; int[] first = new int[4]; for (int i = 0; i < ids.length; i++) { ids[i] = UUID.randomUUID(); AquaticRouteBridge.registerSearchOwner(ids[i]); }
        for (int tick = 0; tick < 4; tick++) { int grants = 0; for (int i = 0; i < ids.length; i++) if (AquaticRouteBridge.claimSearch(ids[i], tick)) { grants++; if (grants == 1) first[tick] = i; }
            assertEquals(4, grants); }
        assertEquals(0, first[0]); assertEquals(4, first[1]); assertEquals(0, first[2]); assertEquals(4, first[3]);
        AquaticRouteBridge.resetSearchScheduler(); for (int i = 0; i < 4; i++) assertTrue(AquaticRouteBridge.claimSearch(ids[i], 10));
        assertFalse(AquaticRouteBridge.claimSearch(ids[0], 10)); assertFalse(AquaticRouteBridge.claimSearch(ids[4], 10));
        BlockPos start = BlockPos.ZERO, next = start.east(), goal = start.offset(4, 0, 0); FakeAccess access = new FakeAccess(start, next);
        assertTrue(AquaticRouteBridge.shouldUseQueuedStep(List.of(), 0, true)); assertTrue(AquaticRouteBridge.shouldUseQueuedStep(List.of(start, next), 2, true)); assertFalse(AquaticRouteBridge.shouldUseQueuedStep(List.of(start, next), 0, true)); assertFalse(AquaticRouteBridge.shouldUseQueuedStep(List.of(), 0, false));
        assertTrue(AquaticRouteBridge.shouldDeferActiveRouteRefresh(List.of(start, next), 0, false, 10, 21)); assertFalse(AquaticRouteBridge.shouldDeferActiveRouteRefresh(List.of(start, next), 0, false, 10, 22)); assertFalse(AquaticRouteBridge.shouldDeferActiveRouteRefresh(List.of(start, next), 2, false, 10, 11)); assertFalse(AquaticRouteBridge.shouldDeferActiveRouteRefresh(List.of(start, next), 0, true, 10, 11)); assertFalse(AquaticRouteBridge.shouldDeferActiveRouteRefresh(List.of(start), 0, false, 10, 11));
        assertEquals(next.getCenter(), AquaticRouteBridge.queuedStepTarget(start.getCenter(), goal.getCenter(), access)); access.blocked.add(next); assertEquals(start.getCenter(), AquaticRouteBridge.queuedStepTarget(start.getCenter(), goal.getCenter(), access)); access.blocked.remove(next); access.unloaded.add(goal);
        assertEquals(start.getCenter(), AquaticRouteBridge.queuedStepTarget(start.getCenter(), goal.getCenter(), access)); access.unloaded.remove(goal);
        FakeAccess diving = new FakeAccess(start, start.below()); assertEquals(start.below().getCenter(), AquaticRouteBridge.queuedStepTarget(start.getCenter(), start.below().getCenter(), diving));
        AquaticRouteBridge.resetSearchScheduler(); }
    private static final class FakeAccess implements AquaticContext.Access {
        private final Set<BlockPos> water = new HashSet<>(), blocked = new HashSet<>(), bubbles = new HashSet<>(), magma = new HashSet<>(), unloaded = new HashSet<>();
        private FakeAccess(BlockPos... nodes) {
            for (BlockPos pos : nodes) water.add(pos);
        }
        @Override public boolean isLoaded(BlockPos pos) { return !unloaded.contains(pos); }
        @Override public boolean waterAt(BlockPos pos) { return water.contains(pos); }
        @Override public boolean clearAt(BlockPos pos) { return !blocked.contains(pos); }
        @Override public boolean downwardBubbleAt(BlockPos pos) { return bubbles.contains(pos); }
        @Override public BlockState stateAt(BlockPos pos) { return magma.contains(pos) ? Blocks.MAGMA_BLOCK.defaultBlockState() : null; }
    }
}
