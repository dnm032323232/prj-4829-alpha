package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WaterAStarPathfinderTest {
    @Test
    public void aStarUsesVerticalWaterRouteWithoutGroundSupport() {
        BlockPos start = new BlockPos(0, 64, 0);
        BlockPos middle = start.above();
        BlockPos goal = middle.east();
        FakeAccess access = new FakeAccess(Set.of(start, middle, goal));
        access.solid.add(start.below());
        access.solid.add(goal.below());

        List<BlockPos> route = WaterAStarPathfinder.findPath(access, start, goal);

        assertEquals(List.of(start, middle, goal), route);
    }

    @Test
    public void unreachableOrNonWaterGoalReturnsEmptyRoute() {
        BlockPos start = new BlockPos(0, 64, 0);
        BlockPos goal = start.east();
        FakeAccess access = new FakeAccess(Set.of(start));
        assertTrue(WaterAStarPathfinder.findPath(access, start, goal).isEmpty());
        assertTrue(WaterAStarPathfinder.findPath(access, goal, start).isEmpty());
    }

    @Test
    public void directLineRequiresWaterAtEverySample() {
        BlockPos start = new BlockPos(0, 64, 0);
        BlockPos middle = start.above();
        BlockPos goal = middle.above();
        FakeAccess access = new FakeAccess(Set.of(start, middle, goal));
        Vec3 from = start.getCenter();
        Vec3 to = goal.getCenter();
        assertTrue(WaterAStarPathfinder.clearLine(access, from, to));
        access.clear.remove(middle);
        assertFalse(WaterAStarPathfinder.clearLine(access, from, to));
    }

    @Test
    public void nearestNodeSnapsAirGoalToNearbyWater() {
        BlockPos water = new BlockPos(0, 64, 0);
        BlockPos air = water.above();
        FakeAccess access = new FakeAccess(Set.of(water));
        assertEquals(water, WaterAStarPathfinder.nearestNode(access, air,
                new Vec3(0.5, 65.5, 0.5), 1));
    }

    @Test
    public void wallCostMakesAStarChooseTheClearDetour() {
        BlockPos start = new BlockPos(0, 64, 0);
        BlockPos first = start.east();
        BlockPos second = first.east();
        BlockPos goal = second.east();
        BlockPos upperStart = start.above();
        BlockPos upperFirst = first.above();
        BlockPos upperSecond = second.above();
        BlockPos upperGoal = goal.above();
        FakeAccess access = new FakeAccess(Set.of(start, first, second, goal,
                upperStart, upperFirst, upperSecond, upperGoal));
        access.solid.add(first.south());
        access.solid.add(second.south());

        List<BlockPos> route = WaterAStarPathfinder.findPath(access, start, goal);

        assertEquals(List.of(start, upperStart, upperFirst, upperSecond, upperGoal, goal), route);
    }

    @Test
    public void flyingTargetDoesNotRecalculateDirectLineEveryTick() {
        assertTrue(WaterAStarPathfinder.shouldRecalculate(true, false, false, false));
        assertFalse(WaterAStarPathfinder.shouldRecalculate(true, true, false, false));
        assertTrue(WaterAStarPathfinder.shouldRecalculate(false, true, true, false));
        assertTrue(WaterAStarPathfinder.shouldRecalculate(false, true, false, true));
    }

    @Test
    public void shoreExitLatchSuppressesPeriodicAndDirectLineRefresh() {
        assertFalse(WaterAStarPathfinder.shouldRefresh(true, true));
        assertFalse(WaterAStarPathfinder.shouldRefresh(true, false));
        assertTrue(WaterAStarPathfinder.shouldRefresh(false, true));
        assertFalse(WaterAStarPathfinder.shouldRefresh(false, false));
    }

    @Test
    public void groundGoalSnappingMayCrossAirButWaterGoalKeepsWaterLine() {
        assertTrue(WaterAStarPathfinder.shouldSnapAirLine(false, false));
        assertFalse(WaterAStarPathfinder.shouldSnapAirLine(false, true));
        assertTrue(WaterAStarPathfinder.shouldSnapAirLine(true, true));
    }

    @Test
    public void visitedNodeBudgetIsBoundedForServerTick() {
        assertEquals(1200, WaterAStarPathfinder.MAX_VISITED_NODES);
    }

    private static final class FakeAccess implements WaterVoxelGraph.Access {
        private final Set<BlockPos> water = new HashSet<>();
        private final Set<BlockPos> clear = new HashSet<>();
        private final Set<BlockPos> fitted = new HashSet<>();
        private final Set<BlockPos> solid = new HashSet<>();

        private FakeAccess(Set<BlockPos> nodes) {
            water.addAll(nodes);
            clear.addAll(nodes);
            fitted.addAll(nodes);
        }

        public boolean isLoaded(BlockPos pos) {
            return true;
        }

        public boolean waterAt(BlockPos pos) {
            return water.contains(pos);
        }

        public boolean clearAt(BlockPos pos) {
            return clear.contains(pos);
        }

        public boolean fitsSwimBox(BlockPos pos) {
            return fitted.contains(pos);
        }

        public boolean downwardBubbleAt(BlockPos pos) {
            return false;
        }

        public boolean solidAt(BlockPos pos) {
            return solid.contains(pos);
        }
    }
}
