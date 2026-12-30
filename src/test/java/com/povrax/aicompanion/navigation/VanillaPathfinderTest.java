package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class VanillaPathfinderTest {
    private static final Vec3 ORIGIN = new Vec3(0, 64, 0);

    @Test
    public void refreshesForNewTargetMovedTargetOrFifteenTicks() {
        assertTrue(VanillaPathfinder.shouldRefresh(null, ORIGIN, 0, 0));
        assertFalse(VanillaPathfinder.shouldRefresh(ORIGIN, ORIGIN, 100, 114));
        assertTrue(VanillaPathfinder.shouldRefresh(ORIGIN, ORIGIN, 100, 115));
        assertTrue(VanillaPathfinder.shouldRefresh(ORIGIN, ORIGIN.add(3, 0, 0), 100, 101));
    }

    @Test
    public void targetMovementMustExceedTwoPointFiveBlocks() {
        assertFalse(VanillaPathfinder.shouldRefresh(ORIGIN, ORIGIN.add(2.5, 0, 0), 100, 101));
        assertTrue(VanillaPathfinder.shouldRefresh(ORIGIN, ORIGIN.add(2.5001, 0, 0), 100, 101));
        assertFalse(VanillaPathfinder.shouldRefresh(ORIGIN, ORIGIN.add(2, 1, 1), 100, 101));
        assertTrue(VanillaPathfinder.shouldRefresh(ORIGIN, ORIGIN.add(2, 1, 2), 100, 101));
    }

    @Test
    public void partialRouteNearLastNodeRefreshesBeforeTheInterval() {
        List<BlockPos> route = List.of(new BlockPos(0, 64, 0), new BlockPos(2, 64, 0));
        Vec3 lastNode = route.get(1).getBottomCenter();

        assertTrue(VanillaPathfinder.shouldRefresh(ORIGIN, ORIGIN, 100, 101, false, route, lastNode));
        assertTrue(VanillaPathfinder.shouldRefresh(ORIGIN, ORIGIN, 100, 101, false, route, lastNode.add(2.0, 0, 0)));
        assertFalse(VanillaPathfinder.shouldRefresh(ORIGIN, ORIGIN, 100, 101, false, route, lastNode.add(2.01, 0, 0)));
        assertFalse(VanillaPathfinder.shouldRefresh(ORIGIN, ORIGIN, 100, 101, true, route, lastNode));
        assertFalse(VanillaPathfinder.shouldRefresh(ORIGIN, ORIGIN, 100, 101, false, List.of(), lastNode));
    }

    @Test
    public void followRangeControlsSearchRegionDistanceAndNodeBudget() {
        assertEquals(4000, VanillaPathfinder.MAX_VISITED_NODES);
        assertEquals(40, VanillaPathfinder.regionRadius(32.0F));
        assertEquals(41, VanillaPathfinder.regionRadius(32.1F));
        assertEquals(48.0F, VanillaPathfinder.pathDistance(32.0F), 0.0F);
        assertEquals(48, VanillaPathfinder.regionRadius(40.0F));
        assertEquals(48, VanillaPathfinder.regionRadius(64.0F));
        assertEquals(60.0F, VanillaPathfinder.pathDistance(40.0F), 0.0F);
        assertEquals(60.0F, VanillaPathfinder.pathDistance(64.0F), 0.0F);
        assertEquals(2.0, VanillaPathfinder.PARTIAL_ROUTE_REFRESH_DISTANCE, 0.0);
    }

    @Test
    public void doorFallbackRunsOnlyWhenDoorAwareRouteIsEmpty() {
        assertTrue(VanillaPathfinder.shouldUseDoorFallback(List.of()));
        assertFalse(VanillaPathfinder.shouldUseDoorFallback(List.of(BlockPos.ZERO)));
    }

    @Test
    public void airborneGoalResolvesToFirstSolidGroundAbove() {
        BlockPos target = new BlockPos(4, 80, -2);
        BlockPos goal = VanillaPathfinder.resolveGroundGoal(target, true, pos -> pos.getY() == 72);
        assertEquals(new BlockPos(4, 73, -2), goal);
    }

    @Test
    public void airborneGoalUsesImmediateSupportThenHeightWeightedNearbyPlatform() {
        BlockPos target = new BlockPos(0, 80, 0);
        BlockPos lower = new BlockPos(0, 77, 0), elevated = new BlockPos(2, 79, 0);
        BlockPos goal = VanillaPathfinder.resolveGroundGoal(target, true,
                pos -> pos.equals(lower) || pos.equals(elevated));
        assertEquals(elevated.above(), goal);

        BlockPos immediate = new BlockPos(0, 79, 0);
        goal = VanillaPathfinder.resolveGroundGoal(target, true,
                pos -> pos.equals(immediate) || pos.equals(lower));
        assertEquals(immediate.above(), goal);

        BlockPos elevatedTarget = new BlockPos(0, 69, 0), platform = new BlockPos(2, 68, 0);
        BlockPos ground = new BlockPos(0, 63, 0);
        goal = VanillaPathfinder.resolveGroundGoal(elevatedTarget, true,
                pos -> pos.equals(platform) || pos.equals(ground));
        assertEquals(platform.above(), goal);
    }

    @Test
    public void nearbyGoalUsesSupportTopAndRejectsObstructedBody() {
        BlockPos target = new BlockPos(0, 69, 0);
        BlockPos slab = new BlockPos(1, 67, 0), full = new BlockPos(3, 68, 0);
        List<BlockPos> supports = List.of(slab, full);
        BlockPos goal = VanillaPathfinder.resolveGroundGoal(target, List.of(target), true,
                supports::contains, pos -> pos.equals(slab) ? 68.5 : 69.0, pos -> true);
        assertEquals(slab.above(), goal);

        BlockPos blocked = new BlockPos(2, 68, 0), ground = new BlockPos(0, 63, 0);
        List<BlockPos> solid = List.of(blocked, ground);
        BlockPos fallback = VanillaPathfinder.resolveGroundGoal(target, List.of(target), true,
                solid::contains, pos -> pos.getY() + 1.0, pos -> !pos.equals(blocked.above(2)));
        assertEquals(ground.above(), fallback);
    }

    @Test
    public void groundedElevatedGoalSelectsPlatformAndDoesNotFallBackToFloor() {
        BlockPos target = new BlockPos(0, 66, 0), floor = new BlockPos(0, 63, 0);
        BlockPos platform = new BlockPos(2, 65, 0);
        BlockPos goal = VanillaPathfinder.resolveGroundGoal(target, List.of(target), false,
                pos -> pos.equals(floor) || pos.equals(platform), pos -> pos.getY() + 1.0, pos -> true);
        assertEquals(platform.above(), goal);
        goal = VanillaPathfinder.resolveGroundGoal(target, List.of(target), false,
                pos -> pos.equals(floor), pos -> pos.getY() + 1.0, pos -> true);
        assertEquals(target, goal);
    }

    @Test
    public void groundedElevationChecksTheCenterColumnBeforeBoundingBoxCorners() {
        BlockPos target = new BlockPos(0, 66, 0), corner = new BlockPos(1, 66, 0);
        BlockPos floor = new BlockPos(0, 63, 0), cornerSupport = new BlockPos(1, 64, 0);
        BlockPos goal = VanillaPathfinder.resolveGroundGoal(target, List.of(target, corner), false,
                pos -> pos.equals(floor) || pos.equals(cornerSupport), pos -> pos.getY() + 1.0, pos -> true);
        assertEquals(cornerSupport.above(), goal);
    }

    @Test
    public void elevatedSearchHonorsHorizontalAndVerticalBounds() {
        BlockPos target = new BlockPos(0, 69, 0);
        BlockPos near = new BlockPos(8, 68, 0), far = new BlockPos(9, 68, 0);
        assertEquals(near.above(), VanillaPathfinder.resolveGroundGoal(target, true, pos -> pos.equals(near)));
        assertEquals(target, VanillaPathfinder.resolveGroundGoal(target, true, pos -> pos.equals(far)));
        BlockPos high = new BlockPos(2, 75, 0), tooHigh = new BlockPos(2, 76, 0);
        assertEquals(high.above(), VanillaPathfinder.resolveGroundGoal(target, true, pos -> pos.equals(high)));
        assertEquals(target, VanillaPathfinder.resolveGroundGoal(target, true, pos -> pos.equals(tooHigh)));
    }

    @Test
    public void groundGoalHonorsDepthAndLeavesGroundedOrMissingGoalsUnchanged() {
        BlockPos target = new BlockPos(0, 40, 0);
        assertEquals(target, VanillaPathfinder.resolveGroundGoal(target, false, pos -> true));
        assertEquals(target, VanillaPathfinder.resolveGroundGoal(target, true, pos -> false));
        BlockPos deepest = VanillaPathfinder.resolveGroundGoal(target, true, pos -> pos.getY() == 8);
        assertEquals(new BlockPos(0, 9, 0), deepest);
        assertEquals(target, VanillaPathfinder.resolveGroundGoal(target, true, pos -> pos.getY() == 7));
    }

    @Test
    public void airborneGoalChecksBoundingBoxCornerSupportBeforeLowerCenter() {
        BlockPos target = new BlockPos(4, 80, -2);
        AABB box = new AABB(3.8, 79.0, -2.2, 4.2, 81.0, -1.8);
        List<BlockPos> columns = VanillaPathfinder.groundColumns(target, box);
        BlockPos corner = new BlockPos(3, 80, -3);
        assertTrue(columns.contains(target));
        assertTrue(columns.contains(corner));
        BlockPos cornerSupport = corner.below(5);
        BlockPos goal = VanillaPathfinder.resolveGroundGoal(target, columns, true,
                pos -> pos.equals(cornerSupport) || pos.equals(target.below(20)));
        assertEquals(cornerSupport.above(), goal);
        assertEquals(target, VanillaPathfinder.resolveGroundGoal(target, columns, false, pos -> true));
    }

    @Test
    public void routeSnapshotCopiesMutablePositionsAndCannotBeChanged() {
        BlockPos.MutableBlockPos mutable = new BlockPos(1, 2, 3).mutable();
        List<BlockPos> source = new ArrayList<>();
        source.add(mutable);

        List<BlockPos> route = VanillaPathfinder.immutableRoute(source);
        mutable.set(9, 9, 9);
        source.clear();

        assertEquals(new BlockPos(1, 2, 3), route.get(0));
        assertNotSame(mutable, route.get(0));
        try {
            route.add(BlockPos.ZERO);
            fail("route snapshot must be immutable");
        } catch (UnsupportedOperationException expected) {
            // Expected.
        }
    }

    @Test
    public void emptyRouteIsSharedImmutableEmptyList() {
        assertTrue(VanillaPathfinder.immutableRoute(null).isEmpty());
        assertTrue(VanillaPathfinder.immutableRoute(List.of()).isEmpty());
    }

    @Test
    public void swimModeZeroesWaterMalusAndLandKeepsItsFallback() {
        assertEquals(0.0F, VanillaPathfinder.waterMalus(true, 8.0F), 0.0F);
        assertEquals(0.0F, VanillaPathfinder.waterMalus(true, 3.0F), 0.0F);
        assertEquals(8.0F, VanillaPathfinder.waterMalus(false, 8.0F), 0.0F);
    }
}
