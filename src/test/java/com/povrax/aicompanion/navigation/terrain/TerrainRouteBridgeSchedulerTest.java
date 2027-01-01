package com.povrax.aicompanion.navigation.terrain;

import net.minecraft.core.BlockPos;
import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Focused scheduler and asynchronous-route tests; no world or worker threads are required. */
public class TerrainRouteBridgeSchedulerTest {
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
            assertEquals(4, perTick[tick]);
        }
        int total = 0;
        for (int count : claims) {
            assertTrue(count >= 1 && count <= 2);
            total += count;
        }
        assertEquals(76, total);
        assertTrue(TerrainRouteBridge.claimSnapshot(ids[2], 19));
        assertFalse(TerrainRouteBridge.claimSnapshot(ids[2], 19));
        assertTrue(TerrainRouteBridge.claimSnapshot(ids[3], 19));
        assertTrue(TerrainRouteBridge.claimSnapshot(ids[4], 19));
        assertTrue(TerrainRouteBridge.claimSnapshot(ids[5], 19));
        assertFalse(TerrainRouteBridge.claimSnapshot(ids[6], 19));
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
        for (int i = 0; i < 4; i++) assertTrue(TerrainRouteBridge.claimSnapshot(ids[i], 5));
        assertFalse(TerrainRouteBridge.claimSnapshot(ids[4], 5));
        for (int i = 0; i < 4; i++) assertTrue(TerrainRouteBridge.claimSnapshot(ids[i], 4));
        assertFalse(TerrainRouteBridge.claimSnapshot(ids[4], 4));
        assertFalse(TerrainRouteBridge.claimSnapshot(ids[0], 4));
        assertTrue(TerrainRouteBridge.claimSnapshot(ids[4], 6));
        assertTrue(TerrainRouteBridge.claimSnapshot(ids[3], 6));
        assertTrue(TerrainRouteBridge.claimSnapshot(ids[0], 6));
        assertTrue(TerrainRouteBridge.claimSnapshot(ids[1], 6));
        assertFalse(TerrainRouteBridge.claimSnapshot(ids[2], 6));
        assertFalse(TerrainRouteBridge.claimSnapshot(ids[4], 6));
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
        assertEquals(4, grants);
        TerrainRouteBridge.resetSnapshotScheduler();
    }
}
