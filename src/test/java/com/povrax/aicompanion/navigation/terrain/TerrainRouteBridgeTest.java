package com.povrax.aicompanion.navigation.terrain;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TerrainRouteBridgeTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void goalResolverChecksCornerSupportAtDepthOne() {
        BlockPos target = new BlockPos(4, 66, 4); AABB box = new AABB(3.9, 66.0, 3.9, 5.1, 67.8, 5.1);
        List<BlockPos> columns = TerrainRouteBridge.groundColumns(target, box); assertEquals(5, columns.size()); BlockPos corner = columns.get(1);
        TerrainContextTest.FakeAccess access = new TerrainContextTest.FakeAccess().solid(corner.below());
        assertEquals(corner, TerrainRouteBridge.resolveGoal(access, target, columns)); assertEquals(target, TerrainRouteBridge.resolveGoal(new TerrainContextTest.FakeAccess().solid(corner.below(2)), target, columns));
    }

    @Test
    public void goalResolverRejectsHazardAndPreservesMissingGoal() {
        BlockPos target = new BlockPos(4, 66, 4);
        List<BlockPos> columns = TerrainRouteBridge.groundColumns(target, new AABB(3.9, 66.0, 3.9, 5.1, 67.8, 5.1)); BlockPos support = columns.get(1).below();
        TerrainContextTest.FakeAccess hazard = new TerrainContextTest.FakeAccess().solid(support).state(support, Blocks.LAVA.defaultBlockState());
        assertEquals(target, TerrainRouteBridge.resolveGoal(hazard, target, columns));
        assertEquals(target, TerrainRouteBridge.resolveGoal(new TerrainContextTest.FakeAccess(), target, columns));
        BlockPos lower = new BlockPos(4, 62, 4), upper = lower.above();
        assertEquals(lower, TerrainRouteBridge.stabilizeWaterGoal(upper, 62.6, true));
        assertEquals(lower, TerrainRouteBridge.stabilizeWaterGoal(upper, 63.1, true));
        assertEquals(upper, TerrainRouteBridge.stabilizeWaterGoal(upper, 63.1, false));
        TerrainContextTest.FakeAccess water = new TerrainContextTest.FakeAccess().state(lower, Blocks.WATER.defaultBlockState());
        assertTrue(TerrainRouteBridge.waterAt(water, lower));
        assertFalse(TerrainRouteBridge.waterAt(water, upper));
    }

    @Test
    public void gapPolicyMapsDistanceToLipAndSprint() {
        assertFalse(TerrainRouteBridge.isGapEdge(1, 0));
        assertFalse(TerrainRouteBridge.isGapEdge(1, 1));
        assertTrue(TerrainRouteBridge.isGapEdge(2, 0));
        assertTrue(TerrainRouteBridge.isGapEdge(2, 1));
        assertFalse(TerrainRouteBridge.isGapEdge(2, 2));
        assertFalse(TerrainRouteBridge.isGapEdge(3, 1));
        assertTrue(TerrainRouteBridge.isGapEdge(4, 0));
        assertEquals(1, TerrainRouteBridge.gapSize(2, 0));
        assertEquals(2, TerrainRouteBridge.gapSize(3, 0));
        assertEquals(3, TerrainRouteBridge.gapSize(4, 0));
        assertEquals(0.32, TerrainRouteBridge.takeOffLip(2, 0), 0.0);
        assertEquals(0.35, TerrainRouteBridge.takeOffLip(3, 0), 0.0);
        assertEquals(0.42, TerrainRouteBridge.takeOffLip(4, 0), 0.0);
        assertFalse(TerrainRouteBridge.edgeSprint(2, 0));
        assertTrue(TerrainRouteBridge.edgeSprint(3, 0));
        assertTrue(TerrainRouteBridge.edgeSprint(4, 0));
        assertTrue(TerrainRouteBridge.edgeSprint(2, 1));
        assertTrue(TerrainRouteBridge.edgeSprint(1, 2));
        assertFalse(TerrainRouteBridge.edgeSprint(2, 2));
        assertEquals(0.35, TerrainRouteBridge.takeOffLip(2, 1), 0.0);
        assertEquals(0.35, TerrainRouteBridge.takeOffLip(1, 2), 0.0);
        assertEquals(0.35, TerrainRouteBridge.takeOffLip(2, 2), 0.0);
    }

    @Test
    public void ledgeTakeOffUsesInclusiveLeadingEdgeWindow() {
        BlockPos previous = new BlockPos(0, 64, 0);
        Vec3 center = previous.getBottomCenter(), leadingEdge = center.add(0.5, 0.0, 0.0);
        assertFalse(TerrainRouteBridge.shouldTakeOff(center, previous, 2, 0));
        assertFalse(TerrainRouteBridge.shouldTakeOff(leadingEdge.add(-0.3001, 0.0, 0.0), previous, 2, 0));
        assertTrue(TerrainRouteBridge.shouldTakeOff(leadingEdge.add(-0.30, 0.0, 0.0), previous, 2, 0));
        assertTrue(TerrainRouteBridge.shouldTakeOff(leadingEdge, previous, 2, 0));
        assertFalse(TerrainRouteBridge.shouldTakeOff(leadingEdge.add(0.3001, 0.0, 0.0), previous, 2, 0));
        Vec3 diagonalEdge = center.add(0.5, 0.0, 0.25);
        assertTrue(TerrainRouteBridge.shouldTakeOff(diagonalEdge.add(-0.2, 0.0, -0.1), previous, 2, 1));
        assertFalse(TerrainRouteBridge.shouldTakeOff(center, previous, 0, 0));
    }

    @Test
    public void approachSuppressionDoesNotSuppressRisingSteps() {
        BlockPos prev = new BlockPos(0, 64, 0), nextBlock = prev.east();
        assertTrue(TerrainRouteBridge.isStepUp(1, 1, 0));
        assertTrue(TerrainRouteBridge.isStepUp(1, 1, 1));
        assertFalse(TerrainRouteBridge.isStepUp(2, 1, 0));
        assertFalse(TerrainRouteBridge.shouldSuppressGapInput(prev, prev, 2, 0, 0));
        assertTrue(TerrainRouteBridge.shouldSuppressGapInput(nextBlock, prev, 2, 0, 0));
        assertFalse(TerrainRouteBridge.shouldSuppressGapInput(nextBlock, prev, 1, 1, 0));
        assertFalse(TerrainRouteBridge.shouldSuppressGapInput(nextBlock, prev, 2, -1, 0));
    }

    @Test
    public void activeGapAndThrottlePoliciesAreExplicit() {
        TerrainRouteBridge bridge = new TerrainRouteBridge();
        BlockPos prev = new BlockPos(0, 64, 0);
        List<BlockPos> oneGap = List.of(prev, prev.east().east());
        List<BlockPos> twoGap = List.of(prev, prev.east().east().east());
        assertTrue(bridge.isActiveGapEdge(oneGap, 1));
        assertTrue(bridge.isActiveGapEdge(twoGap, 1));
        assertTrue(bridge.isActiveGapEdge(List.of(prev, prev.east().east().above()), 1));
        assertFalse(bridge.isActiveGapEdge(List.of(prev, prev.east()), 1));
        assertFalse(bridge.isActiveGapEdge(List.of(prev, prev.offset(1, 0, 1)), 1));
        assertFalse(bridge.isActiveGapEdge(List.of(prev, prev.east().east().below()), 1));
        assertFalse(bridge.isActiveGapEdge(oneGap, 0));
        assertFalse(bridge.isActiveGapEdge(oneGap, 2));
        assertEquals(0.75F, TerrainRouteBridge.gapThrottle(2, 0, false), 0.0F);
        assertEquals(0.85F, TerrainRouteBridge.gapThrottle(2, 0, true), 0.0F);
        assertEquals(1.0F, TerrainRouteBridge.gapThrottle(3, 0, false), 0.0F);
        assertEquals(1.0F, TerrainRouteBridge.gapThrottle(3, 0, true), 0.0F);
        assertEquals(1.0F, TerrainRouteBridge.gapThrottle(4, 0, false), 0.0F);
        assertEquals(1.0F, TerrainRouteBridge.gapThrottle(4, 0, true), 0.0F);
        assertEquals(1.0F, TerrainRouteBridge.gapThrottle(2, 1, false), 0.0F);
        assertEquals(1.0F, TerrainRouteBridge.gapThrottle(2, 2, true), 0.0F);
        assertEquals(0.65, TerrainRouteBridge.landingDistance(2, 0), 0.0);
        assertEquals(0.65, TerrainRouteBridge.landingDistance(3, 0), 0.0);
        assertEquals(0.65, TerrainRouteBridge.landingDistance(4, 0), 0.0);
        assertEquals(0.65, TerrainRouteBridge.landingDistance(2, 2), 0.0);
    }

    @Test
    public void landingDampingScalesHorizontalSpeedOnly() {
        Vec3 damped = TerrainRouteBridge.dampedLandingVelocity(new Vec3(2.0, -0.4, 0.0));
        assertEquals(1.1, damped.x, 0.000001);
        assertEquals(-0.4, damped.y, 0.000001);
        assertEquals(0.0, damped.z, 0.000001);
        assertEquals(Vec3.ZERO, TerrainRouteBridge.dampedLandingVelocity(Vec3.ZERO));
    }

    @Test
    public void farProgressingRoutesUseLongerCooldown() {
        assertEquals(12, TerrainRouteBridge.replanCooldown(20.0));
        assertEquals(16, TerrainRouteBridge.replanCooldown(20.001));
        assertEquals(16, TerrainRouteBridge.replanCooldown(Double.POSITIVE_INFINITY));
        assertFalse(TerrainRouteBridge.shouldRefreshRoute(false, false, true, true, 30.0, 100, 115));
        assertTrue(TerrainRouteBridge.shouldRefreshRoute(false, false, true, true, 30.0, 100, 116));
        assertFalse(TerrainRouteBridge.shouldRefreshRoute(false, true, true, true, 30.0, 100, 101));
        assertFalse(TerrainRouteBridge.shouldRefreshRoute(false, true, false, false, 30.0, 100, 111));
        assertTrue(TerrainRouteBridge.shouldRefreshRoute(false, true, true, false, 30.0, 100, 112));
        assertTrue(TerrainRouteBridge.shouldRefreshRoute(false, true, false, false, 30.0, 100, 112));
        assertTrue(TerrainRouteBridge.shouldRefreshRoute(false, true, true, true, 20.0, 100, 112));
        assertTrue(TerrainRouteBridge.shouldRefreshRoute(true, false, true, true, 30.0, 100, 101));
        assertTrue(TerrainRouteBridge.shouldRefreshRoute(false, false, true, true, 30.0, Long.MIN_VALUE, 101));
    }

    @Test
    public void routeActivityAndFallbackGuardsAreExplicit() {
        BlockPos node = new BlockPos(0, 64, 0);
        assertTrue(TerrainRouteBridge.isRouteActive(List.of(node, node.east()), 7));
        assertFalse(TerrainRouteBridge.isRouteActive(List.of(node, node.east()), 8));
        assertFalse(TerrainRouteBridge.isRouteActive(List.of(node), 0));
        assertTrue(TerrainRouteBridge.canUseFallback(true, false, false, false));
        assertFalse(TerrainRouteBridge.canUseFallback(false, false, false, false));
        assertFalse(TerrainRouteBridge.canUseFallback(true, true, false, false));
        assertFalse(TerrainRouteBridge.canUseFallback(true, false, true, false));
        assertFalse(TerrainRouteBridge.canUseFallback(true, false, false, true));
    }

    @Test
    public void fallbackWaitsForATickWithoutSearch() {
        assertTrue(TerrainRouteBridge.shouldDeferFallback(true, true));
        assertFalse(TerrainRouteBridge.shouldDeferFallback(false, true));
        assertFalse(TerrainRouteBridge.shouldDeferFallback(true, false));
    }

    @Test
    public void parkourRoutesAndDeepDropsSuppressFallback() {
        BlockPos prev = new BlockPos(0, 64, 0);
        assertTrue(TerrainRouteBridge.isParkourRoute(List.of(prev, prev.east().east())));
        assertFalse(TerrainRouteBridge.isParkourRoute(List.of(prev, prev.east())));
        assertFalse(TerrainRouteBridge.isParkourRoute(List.of()));
        assertTrue(TerrainRouteBridge.shouldSuppressFallback(false, true));
        assertFalse(TerrainRouteBridge.shouldSuppressFallback(true, true));
        assertFalse(TerrainRouteBridge.shouldSuppressFallback(false, false));
        BlockPos feet = new BlockPos(0, 64, 0);
        TerrainContextTest.FakeAccess access = new TerrainContextTest.FakeAccess().solid(feet.below());
        assertTrue(TerrainRouteBridge.isElevatedParkour(feet, access));
        access.solid(feet.east().below(), feet.west().below());
        assertTrue(TerrainRouteBridge.isElevatedParkour(feet, access));
        access.solid(feet.north().below());
        assertFalse(TerrainRouteBridge.isElevatedParkour(feet, access));
        TerrainContextTest.FakeAccess shallow = new TerrainContextTest.FakeAccess().solid(feet.below(),
                feet.north().below(2), feet.south().below(2), feet.east().below(2), feet.west().below(2));
        assertFalse(TerrainRouteBridge.isElevatedParkour(feet, shallow));
    }

    @Test
    public void minorGoalMovementPreservesTheFullFailedGoalBackoff() {
        BlockPos failed = new BlockPos(-178, 58, 16);
        assertTrue(TerrainRouteBridge.shouldPreserveBackoff(failed.offset(1, 0, 0), failed));
        assertTrue(TerrainRouteBridge.shouldPreserveBackoff(failed.offset(3, 0, 0), failed));
        assertFalse(TerrainRouteBridge.shouldPreserveBackoff(failed.offset(4, 0, 0), failed));
        assertFalse(TerrainRouteBridge.shouldPreserveBackoff(null, failed));
        assertFalse(TerrainRouteBridge.shouldPreserveBackoff(failed, null));
    }

    @Test
    public void brokenBridgeSupportInvalidatesOnlyTheNextTwoNodes() {
        BlockPos current = new BlockPos(0, 64, 0), first = current.east();
        BlockPos second = first.east(), third = second.east();
        List<BlockPos> route = List.of(current, first, second, third);
        TerrainContextTest.FakeAccess valid = new TerrainContextTest.FakeAccess()
                .solid(first.below(), second.below());
        assertFalse(TerrainRouteBridge.brokenRouteSupport(valid, route, 0));
        TerrainContextTest.FakeAccess brokenSecond = new TerrainContextTest.FakeAccess().solid(first.below());
        assertTrue(TerrainRouteBridge.brokenRouteSupport(brokenSecond, route, 0));
        assertTrue(TerrainRouteBridge.brokenRouteSupport(new TerrainContextTest.FakeAccess()
                .solid(second.below()), route, 1));
        assertFalse(TerrainRouteBridge.brokenRouteSupport(new TerrainContextTest.FakeAccess()
                .solid(second.below(), third.below()), route, 1));
        assertFalse(TerrainRouteBridge.brokenRouteSupport(valid, List.of(), 0));
    }

    @Test
    public void specialBlocksAndVerticalRouteScanSelectFallback() {
        assertTrue(TerrainRouteBridge.isSpecialBlock(Blocks.OAK_DOOR.defaultBlockState()));
        assertTrue(TerrainRouteBridge.isSpecialBlock(Blocks.OAK_TRAPDOOR.defaultBlockState()));
        assertTrue(TerrainRouteBridge.isSpecialBlock(Blocks.OAK_FENCE_GATE.defaultBlockState()));
        assertTrue(TerrainRouteBridge.isSpecialBlock(Blocks.LADDER.defaultBlockState()));
        assertFalse(TerrainRouteBridge.isSpecialBlock(Blocks.STONE.defaultBlockState()));
        BlockPos node = new BlockPos(2, 64, 2);
        assertTrue(TerrainRouteBridge.requiresFallback(List.of(node), pos -> pos.equals(node.above())));
        assertFalse(TerrainRouteBridge.requiresFallback(List.of(node), pos -> false));
    }
    @Test public void queuedStepsRequireSafeImmediateDestinations() {
        BlockPos start = new BlockPos(0, 64, 0), next = start.east(), goal = start.offset(4, 0, 0); TerrainContextTest.FakeAccess valid = new TerrainContextTest.FakeAccess().solid(start.below()).state(next.below(), Blocks.OAK_STAIRS.defaultBlockState());
        assertEquals(next.getCenter(), TerrainRouteBridge.queuedStepTarget(start.getCenter(), goal.getCenter(), valid)); assertEquals(start.getCenter(), TerrainRouteBridge.queuedStepTarget(start.getCenter(), goal.getCenter(), new TerrainContextTest.FakeAccess().solid(start.below())));
        TerrainContextTest.FakeAccess glass = new TerrainContextTest.FakeAccess().solid(start.below(), next.below()).state(next, Blocks.GLASS.defaultBlockState());
        assertEquals(start.getCenter(), TerrainRouteBridge.queuedStepTarget(start.getCenter(), goal.getCenter(), glass)); assertEquals(start.getCenter(), TerrainRouteBridge.queuedStepTarget(start.getCenter(), goal.getCenter(), new TerrainContextTest.FakeAccess().solid(start.below(), next.below()).notLoaded(goal)));
        assertEquals(start.getCenter(), TerrainRouteBridge.queuedStepTarget(start.getCenter(), start.getCenter(), valid)); assertEquals(start.getCenter(), TerrainRouteBridge.queuedStepTarget(start.getCenter(), start.offset(1, 0, 1).getCenter(), valid));
        assertTrue(TerrainRouteBridge.routeLoaded(valid, start, goal)); assertFalse(TerrainRouteBridge.routeLoaded(new TerrainContextTest.FakeAccess().notLoaded(start), start, goal)); assertTrue(TerrainRouteBridge.shouldUseQueuedStep(List.of(), true)); assertFalse(TerrainRouteBridge.shouldUseQueuedStep(List.of(start), true)); assertFalse(TerrainRouteBridge.shouldUseQueuedStep(List.of(start, next), true)); assertFalse(TerrainRouteBridge.shouldUseQueuedStep(List.of(), false));
    }

    @Test public void initialSurfaceUsesNearestWalkableAndRejectsLargeStep() {
        BlockPos start = new BlockPos(0, 64, 0);
        TerrainContextTest.FakeAccess near = new TerrainContextTest.FakeAccess().solid(start);
        assertEquals(start.above(), TerrainRouteBridge.surfaceStart(near, start));
        TerrainContextTest.FakeAccess far = new TerrainContextTest.FakeAccess().solid(start.offset(0, 3, 0));
        assertEquals(start, TerrainRouteBridge.surfaceStart(far, start));
    }
}
