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
    public void lockUsesInclusiveFortyFiveDegreePlayerDirectionCone() {
        FakeAccess access = flatLine(64);
        MacroHorizonPlanner planner = new MacroHorizonPlanner();
        BlockPos start = new BlockPos(0, 64, 0), target = new BlockPos(64, 64, 0);
        BlockPos locked = planner.update(start, target, 100, access);
        assertEquals(new BlockPos(16, 64, 0), locked);
        assertEquals(locked, planner.update(start, new BlockPos(16, 64, 16), 101, access));
        assertFalse(locked.equals(planner.update(start, new BlockPos(16, 64, 32), 102, access)));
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
            FakeAccess access = new FakeAccess().surface(0, 64, 0).surface(4, y, 0).surface(64, 64, 0);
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
    public void horizonWaypointsAreForwardBoundedAndStrictlyProgressing() {
        BlockPos start = new BlockPos(0, 64, 0), target = start.offset(64, 0, 0);
        assertTrue(MacroHorizonPlanner.isForwardWaypoint(start, target, start.offset(16, 0, 0)));
        assertTrue(MacroHorizonPlanner.isForwardWaypoint(start, target, start.offset(20, 0, 0)));
        assertTrue(MacroHorizonPlanner.isForwardWaypoint(start, target, start.offset(12, 0, 12)));
        assertFalse(MacroHorizonPlanner.isForwardWaypoint(start, target, start.offset(11, 0, 12)));
        assertFalse(MacroHorizonPlanner.isForwardWaypoint(start, target, start.offset(15, 0, 0)));
        assertFalse(MacroHorizonPlanner.isForwardWaypoint(start, target, start.offset(21, 0, 0)));
        assertFalse(MacroHorizonPlanner.isForwardWaypoint(start, target, start.offset(22, 0, 0)));
        assertFalse(MacroHorizonPlanner.isForwardWaypoint(start, target, start.offset(23, 0, 0)));
        assertFalse(MacroHorizonPlanner.isForwardWaypoint(start, target, start.offset(-16, 0, 0)));
        assertFalse(MacroHorizonPlanner.isForwardWaypoint(start, target, start.offset(0, 0, 16)));
        assertFalse(MacroHorizonPlanner.isForwardWaypoint(start, target, start.offset(16, 3, 0)));
        assertFalse(MacroHorizonPlanner.isForwardWaypoint(start, target, start.offset(16, 50, 0)));
    }

    @Test
    public void longRangeScoutAlwaysChoosesForwardSixteenBlockWaypoint() {
        BlockPos start = new BlockPos(0, 64, 0);
        for (int distance : new int[]{30, 64, 256, 1000}) {
            BlockPos target = start.offset(distance, 0, 0);
            MacroHorizonPlanner planner = new MacroHorizonPlanner();
            BlockPos waypoint = planner.update(start, target, 0, flatLine(distance));
            assertEquals(new BlockPos(16, 64, 0), waypoint);
            assertTrue(MacroHorizonPlanner.horizontalDistance(waypoint, target)
                    < MacroHorizonPlanner.horizontalDistance(start, target));
        }
    }

    @Test
    public void reversedTargetInvalidatesOldForwardLock() {
        FakeAccess access = flatLine(64);
        for (int x = -4; x >= -64; x -= 4) access.surface(x, 64, 0);
        BlockPos start = new BlockPos(0, 64, 0), forward = start.offset(64, 0, 0);
        MacroHorizonPlanner planner = new MacroHorizonPlanner();
        assertEquals(new BlockPos(16, 64, 0), planner.update(start, forward, 100, access));
        BlockPos reversed = start.offset(-64, 0, 0);
        assertEquals(new BlockPos(-16, 64, 0), planner.update(start, reversed, 101, access));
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

    @Test
    public void rangeCeilingHaltsBeyondOneThousandBlocks() {
        BlockPos start = new BlockPos(0, 64, 0), target = start.offset(1001, 0, 0);
        FakeAccess access = flatLine(1001);
        MacroHorizonPlanner planner = new MacroHorizonPlanner();
        assertEquals(start, planner.update(start, target, 0, access));
        assertEquals(0, access.queries);
    }

    @Test
    public void unloadedStartOrTargetHoldsWithoutChoosingWaypoint() {
        BlockPos start = new BlockPos(0, 64, 0), target = start.offset(64, 0, 0);
        FakeAccess noStart = new FakeAccess();
        assertEquals(start, new MacroHorizonPlanner().update(start, target, 0, noStart));
        assertEquals(1, noStart.queries);
        FakeAccess noTarget = new FakeAccess().surface(0, 64, 0);
        assertEquals(start, new MacroHorizonPlanner().update(start, target, 0, noTarget));
        assertEquals(2, noTarget.queries);
    }

    @Test
    public void fallbackSnapsToWalkableSurfaceWithoutAllowingLargeStep() {
        BlockPos start = new BlockPos(0, 64, 0), target = start.offset(64, 0, 0);
        MacroHorizonPlanner planner = new MacroHorizonPlanner();
        assertEquals(new BlockPos(16, 66, 0), planner.update(start, target, 0,
                new FakeAccess().surface(0, 64, 0).surface(16, 66, 0).surface(64, 64, 0)));
        MacroHorizonPlanner rejected = new MacroHorizonPlanner();
        assertEquals(start, rejected.update(start, target, 0,
                new FakeAccess().surface(0, 64, 0).surface(16, 68, 0).surface(64, 64, 0)));
    }

    private static FakeAccess flatLine(int length) {
        FakeAccess access = new FakeAccess();
        for (int x = 0; x <= length; x += MacroHorizonPlanner.GRID_STRIDE) access.surface(x, 64, 0);
        access.surface(length, 64, 0);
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
