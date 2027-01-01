package com.povrax.aicompanion.navigation.terrain;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.junit.BeforeClass;
import org.junit.Test;
import java.util.List;
import java.util.UUID;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
/** Focused scheduler and asynchronous-route tests; no world or worker threads are required. */
public class TerrainRouteBridgeSchedulerTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }
    @Test public void rotatesSeventyFourCompanionsWithoutStarvation() {
        TerrainRouteBridge.resetSnapshotScheduler();
        UUID[] ids = new UUID[74];
        int[] claims = new int[74], perTick = new int[19];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = UUID.randomUUID();
            TerrainRouteBridge.registerSnapshot(ids[i]);
        }
        for (int tick = 0; tick < perTick.length; tick++) {
            for (int i = 0; i < ids.length; i++) {
                if (TerrainRouteBridge.claimSnapshot(ids[i], tick)) {
                    claims[i]++;
                    perTick[tick]++;
                }
            }
            assertEquals(8, perTick[tick]);
        }
        int total = 0;
        for (int count : claims) {
            assertTrue(count >= 2 && count <= 3);
            total += count;
        }
        assertEquals(152, total);
        assertTrue(TerrainRouteBridge.claimSnapshot(ids[4], 19));
        assertFalse(TerrainRouteBridge.claimSnapshot(ids[4], 19));
        for (int i = 5; i <= 11; i++) assertTrue(TerrainRouteBridge.claimSnapshot(ids[i], 19));
        assertFalse(TerrainRouteBridge.claimSnapshot(ids[12], 19));
        TerrainRouteBridge.resetSnapshotScheduler();
    }
    @Test public void asyncRouteAcceptsOnlyGoalDriftWithinSixBlocks() {
        BlockPos goal = new BlockPos(0, 64, 0);
        assertTrue(TerrainRouteBridge.isAsyncRouteCurrent(goal, goal));
        assertTrue(TerrainRouteBridge.isAsyncRouteCurrent(goal, goal.offset(6, 0, 0)));
        assertTrue(TerrainRouteBridge.isAsyncRouteCurrent(goal, goal.offset(4, 4, 2)));
        assertFalse(TerrainRouteBridge.isAsyncRouteCurrent(goal, goal.offset(7, 0, 0)));
        assertFalse(TerrainRouteBridge.isAsyncRouteCurrent(goal, goal.offset(4, 4, 3)));
        assertFalse(TerrainRouteBridge.isAsyncRouteCurrent(goal, null));
        assertFalse(TerrainRouteBridge.isAsyncRouteCurrent(null, goal));
    }
    @Test public void plannerBudgetCannotBeBypassedByBridgeClaims() {
        TerrainRouteBridge.resetSnapshotScheduler();
        UUID[] ids = new UUID[5];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = UUID.randomUUID();
            TerrainRouteBridge.registerSnapshot(ids[i]);
        }
        for (int i = 0; i < AsyncTerrainPlanner.SNAPSHOT_SLOTS; i++) assertTrue(AsyncTerrainPlanner.claimSnapshot(30));
        assertFalse(TerrainRouteBridge.claimSnapshot(ids[0], 30));
        assertTrue(TerrainRouteBridge.claimSnapshot(ids[0], 31));
        TerrainRouteBridge.resetSnapshotScheduler();
    }
    @Test public void cancellationRemovesOrderedRegistryEntry() {
        TerrainRouteBridge.resetSnapshotScheduler();
        UUID[] ids = new UUID[5];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = UUID.randomUUID();
            TerrainRouteBridge.registerSnapshot(ids[i]);
        }
        TerrainRouteBridge.unregisterSnapshot(ids[0]);
        int claims = 0;
        for (int i = 1; i < ids.length; i++) if (TerrainRouteBridge.claimSnapshot(ids[i], 0)) claims++;
        assertEquals(4, claims);
        assertFalse(TerrainRouteBridge.claimSnapshot(ids[0], 0));
        TerrainRouteBridge.resetSnapshotScheduler();
    }
    @Test public void rollbackStartsFreshCyclicBudget() {
        TerrainRouteBridge.resetSnapshotScheduler();
        UUID[] ids = new UUID[5];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = UUID.randomUUID();
            TerrainRouteBridge.registerSnapshot(ids[i]);
        }
        for (int i = 0; i < ids.length; i++) assertTrue(TerrainRouteBridge.claimSnapshot(ids[i], 5));
        assertFalse(TerrainRouteBridge.claimSnapshot(ids[0], 5));
        for (int i = 0; i < ids.length; i++) assertTrue(TerrainRouteBridge.claimSnapshot(ids[i], 4));
        assertFalse(TerrainRouteBridge.claimSnapshot(ids[0], 4));
        for (int i = 0; i < ids.length; i++) assertTrue(TerrainRouteBridge.claimSnapshot(ids[i], 6));
        assertFalse(TerrainRouteBridge.claimSnapshot(ids[0], 6));
        TerrainRouteBridge.resetSnapshotScheduler();
    }
    @Test public void skippedRequestsDoNotBlockLaterTurns() {
        TerrainRouteBridge.resetSnapshotScheduler();
        UUID[] ids = new UUID[5];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = UUID.randomUUID();
            TerrainRouteBridge.registerSnapshot(ids[i]);
        }
        int grants = 0;
        for (int tick = 0; tick < 5; tick++) if (TerrainRouteBridge.claimSnapshot(ids[4], tick)) grants++;
        assertEquals(5, grants);
        TerrainRouteBridge.resetSnapshotScheduler();
    }
    @Test public void backoffYieldsToDeferredDetoursAndValidRoutesAtSixtyTickBoundary() {
        long failure = 100;
        assertTrue(TerrainRouteBridge.shouldHoldForBackoff(false, true, failure, failure));
        assertTrue(TerrainRouteBridge.shouldHoldForBackoff(false, true, failure + 59, failure));
        assertFalse(TerrainRouteBridge.shouldHoldForBackoff(false, true, failure + 60, failure));
        assertFalse(TerrainRouteBridge.shouldHoldForBackoff(true, true, failure + 1, failure));
        assertFalse(TerrainRouteBridge.shouldHoldForBackoff(false, false, failure + 1, failure));
        BlockPos start = new BlockPos(0, 64, 0);
        assertFalse(TerrainRouteBridge.shouldEnterUnreachableBackoff(false, true, List.of(), List.of()));
        assertFalse(TerrainRouteBridge.shouldEnterUnreachableBackoff(false, false, List.of(), List.of(start, start.east())));
        assertFalse(TerrainRouteBridge.shouldEnterUnreachableBackoff(true, false, List.of(), List.of()));
        assertTrue(TerrainRouteBridge.shouldEnterUnreachableBackoff(false, false, List.of(), List.of()));
    }
    @Test public void nineteenNodeGlassRoomDetourUsesClosedWoodenDoorway() {
        BlockPos start = new BlockPos(-45, 63, 55), goal = new BlockPos(-43, 63, 67);
        BlockPos doorLane = start.offset(-2, 0, 0), landing = doorLane.offset(0, 0, 7), goalBase = landing.offset(4, 0, 0);
        BlockPos door = doorLane.offset(0, 0, 6);
        List<BlockPos> route = List.of(start, start.west(), doorLane,
                doorLane.offset(0, 0, 1), doorLane.offset(0, 0, 2), doorLane.offset(0, 0, 3),
                doorLane.offset(0, 0, 4), doorLane.offset(0, 0, 5), door, landing,
                landing.east(), landing.offset(2, 0, 0), landing.offset(3, 0, 0), goalBase,
                goalBase.offset(0, 0, 1), goalBase.offset(0, 0, 2), goalBase.offset(0, 0, 3),
                goalBase.offset(0, 0, 4), goal);
        TerrainContextTest.FakeAccess access = new TerrainContextTest.FakeAccess();
        for (BlockPos node : route) access.solid(node.below());
        for (int x = -46; x <= -42; x++) {
            BlockPos glass = new BlockPos(x, 63, 61);
            access.solid(glass, glass.above()).state(glass, Blocks.GLASS.defaultBlockState())
                    .state(glass.above(), Blocks.GLASS.defaultBlockState());
        }
        access.solid(door).state(door, Blocks.OAK_DOOR.defaultBlockState());
        assertEquals(19, route.size());
        assertEquals(goal, route.get(route.size() - 1));
        assertTrue(TerrainRouteBridge.validFallbackRoute(access, route, start));
        access.state(door, Blocks.IRON_DOOR.defaultBlockState());
        assertFalse(TerrainRouteBridge.validFallbackRoute(access, route, start));
    }
    @Test public void fallbackRoutesRejectGlassAndSolidWallsButAllowDoorwayDetours() {
        BlockPos start = new BlockPos(0, 64, 0), glass = start.east(), behind = glass.east();
        BlockPos doorway = start.north(), detour = doorway.east(), detour2 = detour.east(), solid = start.south();
        TerrainContextTest.FakeAccess access = new TerrainContextTest.FakeAccess()
                .solid(start.below(), glass.below(), behind.below(), doorway.below(), detour.below(), detour2.below(), solid.below(), solid)
                .state(glass, Blocks.GLASS.defaultBlockState()).state(solid, Blocks.STONE.defaultBlockState());
        assertFalse(TerrainRouteBridge.validFallbackRoute(access, List.of(behind), start));
        assertFalse(TerrainRouteBridge.validFallbackRoute(access, List.of(glass, behind), start));
        assertFalse(TerrainRouteBridge.validFallbackRoute(access, List.of(solid), start));
        assertTrue(TerrainRouteBridge.validFallbackRoute(access, List.of(doorway, detour, detour2, behind), start));
    }
    @Test public void progressPrefixAllowsUturnTowardIntermediateWaypoint() {
        BlockPos start = new BlockPos(0, 64, 0), goal = start.offset(0, 0, 8);
        List<BlockPos> route = List.of(start, start.offset(-1, 0, 0), start.offset(-2, 0, 0),
                start.offset(-2, 0, 1), start.offset(-2, 0, 2), start.offset(-2, 0, 3),
                start.offset(-2, 0, 4), start.offset(-2, 0, 5), start.offset(-2, 0, 6));
        TerrainContextTest.FakeAccess access = new TerrainContextTest.FakeAccess();
        for (BlockPos node : route) access.solid(node.below());
        assertTrue(start.distSqr(goal) < route.get(1).distSqr(goal));
        assertEquals(route, TerrainRouteBridge.selectFallbackRoute(access, route, start, goal, false));
        assertTrue(TerrainRouteBridge.selectFallbackRoute(access, route.subList(0, 4), start, goal, false).isEmpty());
    }
    @Test public void progressPrefixRejectsBacktrackingAndPreservesCompleteRoutes() {
        BlockPos start = new BlockPos(0, 64, 0), goal = start.offset(0, 0, 8);
        List<BlockPos> zigzag = List.of(start, start.east(), start, start.east().east(), start.offset(3, 0, 0));
        TerrainContextTest.FakeAccess access = new TerrainContextTest.FakeAccess();
        for (BlockPos node : zigzag) access.solid(node.below());
        assertTrue(TerrainRouteBridge.selectFallbackRoute(access, zigzag, start, goal, false).isEmpty());
        List<BlockPos> complete = List.of(start, start.east());
        TerrainContextTest.FakeAccess completeAccess = new TerrainContextTest.FakeAccess();
        for (BlockPos node : complete) completeAccess.solid(node.below());
        assertEquals(complete, TerrainRouteBridge.selectFallbackRoute(completeAccess, complete, start, start.east(), true));
        assertTrue(TerrainRouteBridge.selectFallbackRoute(completeAccess, complete, start, goal, false).isEmpty());
    }
    @Test public void progressPrefixRejectsUniqueNodeBacktrackingAfterSafePrefix() {
        BlockPos start = new BlockPos(0, 64, 0), goal = start.offset(0, 0, 8);
        List<BlockPos> backtrack = List.of(start, start.east(), start.east().east(), start.offset(3, 0, 0),
                start.offset(4, 0, 0), start.offset(5, 0, 0), start.offset(4, 0, 1), start.offset(5, 0, 1));
        TerrainContextTest.FakeAccess access = new TerrainContextTest.FakeAccess();
        for (BlockPos node : backtrack) access.solid(node.below());
        assertEquals(backtrack.subList(0, 5), TerrainRouteBridge.selectFallbackRoute(access, backtrack, start, goal, false));
    }
    @Test
    public void progressPrefixRejectsGlassAndSolidWallCrossings() {
        BlockPos start = new BlockPos(0, 64, 0), goal = start.offset(0, 0, 8), glass = start.west();
        List<BlockPos> glassRoute = List.of(start, glass, start.offset(-2, 0, 0), start.offset(-3, 0, 0), start.offset(-4, 0, 0));
        TerrainContextTest.FakeAccess glassAccess = new TerrainContextTest.FakeAccess().solid(glass).state(glass, Blocks.GLASS.defaultBlockState());
        for (BlockPos node : glassRoute) glassAccess.solid(node.below());
        assertTrue(TerrainRouteBridge.selectFallbackRoute(glassAccess, glassRoute, start, goal, false).isEmpty());
        BlockPos wall = start.east();
        List<BlockPos> solidRoute = List.of(start, start.offset(2, 0, 0), start.offset(3, 0, 0), start.offset(4, 0, 0), start.offset(5, 0, 0));
        TerrainContextTest.FakeAccess solidAccess = new TerrainContextTest.FakeAccess().solid(wall).state(wall, Blocks.STONE.defaultBlockState());
        for (BlockPos node : solidRoute) solidAccess.solid(node.below());
        assertTrue(TerrainRouteBridge.selectFallbackRoute(solidAccess, solidRoute, start, goal, false).isEmpty());
    }
    @Test
    public void backWallEnclosureRequiresExteriorDetourThroughClosedWoodenDoor() {
        BlockPos start = new BlockPos(0, 64, 0), goal = new BlockPos(0, 64, 3), door = new BlockPos(0, 64, 5);
        List<BlockPos> route = new java.util.ArrayList<>(); route.add(start);
        for (int x = 1; x <= 3; x++) route.add(start.offset(x, 0, 0));
        for (int z = 1; z <= 6; z++) route.add(start.offset(3, 0, z));
        route.add(new BlockPos(2, 64, 5)); route.add(new BlockPos(2, 64, 6));
        route.add(new BlockPos(1, 64, 6)); route.add(new BlockPos(0, 64, 6));
        route.add(door); route.add(new BlockPos(0, 64, 4)); route.add(goal);
        TerrainContextTest.FakeAccess access = new TerrainContextTest.FakeAccess();
        for (int x = -4; x <= 4; x++) for (int z = -1; z <= 7; z++) access.solid(new BlockPos(x, 63, z));
        for (int x = -1; x <= 1; x++) {
            access.solid(new BlockPos(x, 64, 1), new BlockPos(x, 65, 1));
            if (x != 0) access.solid(new BlockPos(x, 64, 5), new BlockPos(x, 65, 5));
        }
        for (int z = 1; z <= 5; z++) for (int x : new int[]{-1, 1}) access.solid(new BlockPos(x, 64, z), new BlockPos(x, 65, z));
        access.solid(door).state(door, Blocks.OAK_DOOR.defaultBlockState());
        assertTrue(TerrainRouteBridge.validFallbackRoute(access, route, start));
        assertEquals(route, TerrainRouteBridge.selectFallbackRoute(access, route, start, goal, true));
        List<BlockPos> partial = route.subList(0, route.size() - 2);
        assertEquals(partial, TerrainRouteBridge.selectFallbackRoute(access, partial, start, goal, false));
        List<BlockPos> astar = TerrainAStarPathfinder.findPath(access, start, goal);
        assertFalse(astar.isEmpty()); assertTrue(astar.contains(door)); assertEquals(goal, astar.get(astar.size() - 1));
        access.state(door, Blocks.IRON_DOOR.defaultBlockState());
        assertFalse(TerrainRouteBridge.validFallbackRoute(access, route, start));
        assertTrue(TerrainAStarPathfinder.findPath(access, start, goal).isEmpty());
    }
    @Test
    public void doorwaySupportAndQueuedApproachRemainConservative() {
        BlockPos lower = new BlockPos(0, 64, 0), upper = lower.above();
        TerrainContextTest.FakeAccess support = new TerrainContextTest.FakeAccess()
                .state(lower, Blocks.OAK_DOOR.defaultBlockState())
                .state(upper, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        assertFalse(TerrainRouteBridge.validFallbackRoute(support, List.of(upper), lower));
        BlockPos start = lower.west(), door = lower;
        TerrainContextTest.FakeAccess queued = new TerrainContextTest.FakeAccess().solid(start.below(), door.below()).state(door, Blocks.OAK_DOOR.defaultBlockState());
        assertEquals(door.getCenter(), TerrainRouteBridge.queuedStepTarget(start.getCenter(), door.east().getCenter(), queued));
        assertFalse(TerrainRouteBridge.hasForbiddenBarrier(queued, List.of(door)));
        queued.state(door, Blocks.IRON_DOOR.defaultBlockState());
        assertEquals(start.getCenter(), TerrainRouteBridge.queuedStepTarget(start.getCenter(), door.east().getCenter(), queued));
        assertTrue(TerrainRouteBridge.hasForbiddenBarrier(queued, List.of(door)));
        queued.state(door, Blocks.GLASS.defaultBlockState());
        assertTrue(TerrainRouteBridge.hasForbiddenBarrier(queued, List.of(door)));
    }
}
