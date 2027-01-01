package com.povrax.aicompanion.navigation.terrain;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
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

    @Test
    public void rotatesSeventyFourCompanionsWithoutStarvation() {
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

    @Test
    public void asyncRouteAcceptsOnlyGoalDriftWithinSixBlocks() {
        BlockPos goal = new BlockPos(0, 64, 0);
        assertTrue(TerrainRouteBridge.isAsyncRouteCurrent(goal, goal));
        assertTrue(TerrainRouteBridge.isAsyncRouteCurrent(goal, goal.offset(6, 0, 0)));
        assertTrue(TerrainRouteBridge.isAsyncRouteCurrent(goal, goal.offset(4, 4, 2)));
        assertFalse(TerrainRouteBridge.isAsyncRouteCurrent(goal, goal.offset(7, 0, 0)));
        assertFalse(TerrainRouteBridge.isAsyncRouteCurrent(goal, goal.offset(4, 4, 3)));
        assertFalse(TerrainRouteBridge.isAsyncRouteCurrent(goal, null));
        assertFalse(TerrainRouteBridge.isAsyncRouteCurrent(null, goal));
    }

    @Test
    public void plannerBudgetCannotBeBypassedByBridgeClaims() {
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

    @Test
    public void cancellationRemovesOrderedRegistryEntry() {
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

    @Test
    public void rollbackStartsFreshCyclicBudget() {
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

    @Test
    public void skippedRequestsDoNotBlockLaterTurns() {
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

    @Test
    public void fallbackRoutesRejectGlassAndSolidWallsButAllowDoorwayDetours() {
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

    @Test
    public void progressPrefixAllowsUturnTowardIntermediateWaypoint() {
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

    @Test
    public void progressPrefixRejectsBacktrackingAndPreservesCompleteRoutes() {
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
}
