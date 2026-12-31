package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import org.junit.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MacroHorizonPlannerTest {
    @Test
    public void nearModeBypassesScoutAndReturnsResolvedTarget() {
        FakeAccess access = new FakeAccess();
        MacroHorizonPlanner planner = new MacroHorizonPlanner();
        BlockPos start = new BlockPos(0, 64, 0), target = start.offset(18, 0, 0);
        assertEquals(target, planner.update(start, target, 0, access));
        assertTrue(planner.macroLine().isEmpty());
        assertEquals(0, access.queries);
    }

    @Test
    public void farScoutChoosesSixteenBlockWaypointAndLocksIt() {
        FakeAccess access = flatLine(64);
        MacroHorizonPlanner planner = new MacroHorizonPlanner();
        BlockPos start = new BlockPos(0, 64, 0), target = new BlockPos(64, 64, 0);
        BlockPos waypoint = planner.update(start, target, 100, access);
        assertEquals(new BlockPos(16, 64, 0), waypoint);
        int queries = access.queries;
        assertEquals(waypoint, planner.update(start.offset(1, 0, 0), target, 101, access));
        assertEquals(queries, access.queries);
        planner.update(start, target, 140, access);
        assertTrue(access.queries > queries);
    }

    @Test
    public void hysteresisReleasesAtArrivalOrFortyTicks() {
        BlockPos start = new BlockPos(0, 64, 0), goal = new BlockPos(16, 64, 0);
        assertTrue(MacroHorizonPlanner.shouldHold(start, goal, 100, 101));
        assertFalse(MacroHorizonPlanner.shouldHold(goal.offset(-3, 0, 0), goal, 100, 101));
        assertFalse(MacroHorizonPlanner.shouldHold(start, goal, 100, 140));
        assertFalse(MacroHorizonPlanner.shouldHold(start, goal, 100, 99));
        BlockPos verticalGoal = new BlockPos(0, 67, 0);
        assertFalse(MacroHorizonPlanner.shouldHold(start, verticalGoal, 100, 101));
        assertTrue(MacroHorizonPlanner.shouldHold(start, verticalGoal.above(), 100, 101));
    }

    @Test
    public void coarseStepsRejectLargeHeightChangesAndUnsafeFallback() {
        BlockPos start = new BlockPos(0, 64, 0), target = new BlockPos(64, 64, 0);
        for (int y : new int[]{60, 68}) {
            FakeAccess access = new FakeAccess().surface(4, y, 0);
            MacroHorizonPlanner planner = new MacroHorizonPlanner();
            planner.update(start, target, 0, access);
            assertFalse(planner.macroLine().contains(new BlockPos(4, y, 0)));
        }
        MacroHorizonPlanner planner = new MacroHorizonPlanner();
        assertEquals(start, planner.update(start, target, 0, new FakeAccess()));
    }

    @Test
    public void hazardousColumnsAreNotIncludedInMacroLine() {
        FakeAccess access = flatLine(64).hazard(8, 0);
        MacroHorizonPlanner planner = new MacroHorizonPlanner();
        planner.update(new BlockPos(0, 64, 0), new BlockPos(64, 64, 0), 0, access);
        assertFalse(planner.macroLine().contains(new BlockPos(8, 64, 0)));
    }

    @Test
    public void bestSoFarRouteEndsAtFrontierClosestToGoal() {
        List<BlockPos> nodes = List.of(new BlockPos(0, 64, 0), new BlockPos(4, 64, 0),
                new BlockPos(8, 64, 0), new BlockPos(12, 64, 0));
        BlockPos goal = new BlockPos(11, 64, 0);
        assertEquals(new BlockPos(12, 64, 0), MacroHorizonPlanner.bestSoFar(nodes, goal));
        List<BlockPos> route = MacroHorizonPlanner.bestSoFarRoute(nodes, goal);
        assertEquals(new BlockPos(12, 64, 0), route.get(route.size() - 1));
        assertTrue(MacroHorizonPlanner.bestSoFarRoute(List.of(), goal).isEmpty());
    }

    private static FakeAccess flatLine(int length) {
        FakeAccess access = new FakeAccess();
        for (int x = 0; x <= length; x += MacroHorizonPlanner.GRID_STRIDE) access.surface(x, 64, 0);
        return access;
    }

    private static final class FakeAccess implements MacroHorizonPlanner.Access {
        private final Map<BlockPos, Integer> surfaces = new HashMap<>();
        private final Set<BlockPos> hazards = new HashSet<>();
        private int queries;

        FakeAccess surface(int x, int y, int z) {
            surfaces.put(column(x, y, z), y);
            return this;
        }

        FakeAccess hazard(int x, int z) {
            hazards.add(column(x, 64, z));
            return this;
        }

        private static BlockPos column(int x, int y, int z) {
            return new BlockPos(x, 0, z);
        }

        private static BlockPos column(BlockPos pos) {
            return column(pos.getX(), pos.getY(), pos.getZ());
        }

        @Override public int surfaceY(BlockPos column, int previousY) {
            queries++;
            if (hazards.contains(column(column))) return MacroHorizonPlanner.INVALID_Y;
            Integer y = surfaces.get(column(column));
            return y == null ? MacroHorizonPlanner.INVALID_Y : y;
        }
    }
}
