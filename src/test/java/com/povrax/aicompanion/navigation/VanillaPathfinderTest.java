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
        assertTrue(VanillaPathfinder.shouldRefresh(ORIGIN, ORIGIN, 100, 101, false, route, lastNode.add(3.5, 0, 0)));
        assertFalse(VanillaPathfinder.shouldRefresh(ORIGIN, ORIGIN, 100, 101, false, route, lastNode.add(3.51, 0, 0)));
        assertFalse(VanillaPathfinder.shouldRefresh(ORIGIN, ORIGIN, 100, 101, true, route, lastNode));
        assertFalse(VanillaPathfinder.shouldRefresh(ORIGIN, ORIGIN, 100, 101, false, List.of(), lastNode));
    }

    @Test
    public void horizonCapsRegionDistanceAndNodeBudgetIndependentOfFollowRange() {
        assertEquals(16, VanillaPathfinder.HORIZON_RADIUS);
        assertEquals(1500, VanillaPathfinder.MAX_VISITED_NODES);
        assertEquals(16, VanillaPathfinder.regionRadius(32.0F));
        assertEquals(16, VanillaPathfinder.regionRadius(32.1F));
        assertEquals(16.0F, VanillaPathfinder.pathDistance(32.0F), 0.0F);
        assertEquals(16, VanillaPathfinder.regionRadius(40.0F));
        assertEquals(16, VanillaPathfinder.regionRadius(64.0F));
        assertEquals(16, VanillaPathfinder.regionRadius(40000.0F));
        assertEquals(16.0F, VanillaPathfinder.pathDistance(40000.0F), 0.0F);
        assertEquals(8, VanillaPathfinder.regionRadius(8.0F));
        assertEquals(8.0F, VanillaPathfinder.pathDistance(8.0F), 0.0F);
        assertEquals(3.5, VanillaPathfinder.PARTIAL_ROUTE_REFRESH_DISTANCE, 0.0);
    }

    @Test
    public void distantGoalsProjectToFifteenBlockInterimSegments() {
        BlockPos start = new BlockPos(0, 64, 0);
        assertEquals(start.offset(16, 0, 0), VanillaPathfinder.interimGoal(start, start.offset(16, 0, 0)));
        assertEquals(start.offset(15, 0, 0), VanillaPathfinder.interimGoal(start, start.offset(64, 0, 0)));
        assertEquals(start.offset(-15, 0, 0), VanillaPathfinder.interimGoal(start, start.offset(-64, 0, 0)));
        assertEquals(start.offset(8, 0, 0), VanillaPathfinder.interimGoal(start, start.offset(8, 0, 0)));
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
