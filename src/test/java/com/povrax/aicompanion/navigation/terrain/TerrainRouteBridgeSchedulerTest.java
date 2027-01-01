package com.povrax.aicompanion.navigation.terrain;

import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Focused scheduler tests; no world or worker threads are required. */
public class TerrainRouteBridgeSchedulerTest {
    @Test
    public void rotatesSeventyFourCompanionsWithoutStarvation() {
        TerrainRouteBridge.resetSnapshotScheduler();
        UUID[] ids = new UUID[74];
        int[] claims = new int[74], perTick = new int[37];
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
            assertEquals(2, perTick[tick]);
        }
        for (int count : claims) assertEquals(1, count);
        assertTrue(TerrainRouteBridge.claimSnapshot(ids[0], 37));
        assertFalse(TerrainRouteBridge.claimSnapshot(ids[0], 37));
        assertTrue(TerrainRouteBridge.claimSnapshot(ids[1], 37));
        assertFalse(TerrainRouteBridge.claimSnapshot(ids[2], 37));
        TerrainRouteBridge.resetSnapshotScheduler();
    }

    @Test
    public void cancellationRemovesOrderedRegistryEntry() {
        TerrainRouteBridge.resetSnapshotScheduler();
        UUID first = UUID.randomUUID(), second = UUID.randomUUID(), third = UUID.randomUUID();
        TerrainRouteBridge.registerSnapshot(first);
        TerrainRouteBridge.registerSnapshot(second);
        TerrainRouteBridge.registerSnapshot(third);
        TerrainRouteBridge.unregisterSnapshot(first);
        assertTrue(TerrainRouteBridge.claimSnapshot(second, 0));
        assertTrue(TerrainRouteBridge.claimSnapshot(third, 0));
        assertFalse(TerrainRouteBridge.claimSnapshot(first, 0));
        TerrainRouteBridge.resetSnapshotScheduler();
    }

    @Test
    public void rollbackStartsFreshCyclicBudget() {
        TerrainRouteBridge.resetSnapshotScheduler();
        UUID first = UUID.randomUUID(), second = UUID.randomUUID(), third = UUID.randomUUID();
        TerrainRouteBridge.registerSnapshot(first);
        TerrainRouteBridge.registerSnapshot(second);
        TerrainRouteBridge.registerSnapshot(third);
        assertTrue(TerrainRouteBridge.claimSnapshot(first, 5));
        assertTrue(TerrainRouteBridge.claimSnapshot(second, 5));
        assertFalse(TerrainRouteBridge.claimSnapshot(third, 5));
        assertTrue(TerrainRouteBridge.claimSnapshot(first, 4));
        assertTrue(TerrainRouteBridge.claimSnapshot(second, 4));
        assertFalse(TerrainRouteBridge.claimSnapshot(third, 4));
        assertFalse(TerrainRouteBridge.claimSnapshot(first, 4));
        assertTrue(TerrainRouteBridge.claimSnapshot(third, 6));
        assertTrue(TerrainRouteBridge.claimSnapshot(second, 6));
        assertFalse(TerrainRouteBridge.claimSnapshot(first, 6));
        TerrainRouteBridge.resetSnapshotScheduler();
    }

    @Test
    public void skippedRequestsDoNotBlockLaterTurns() {
        TerrainRouteBridge.resetSnapshotScheduler();
        UUID[] ids = new UUID[74];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = UUID.randomUUID();
            TerrainRouteBridge.registerSnapshot(ids[i]);
        }
        int grants = 0;
        for (int tick = 0; tick < 75; tick++) if (TerrainRouteBridge.claimSnapshot(ids[0], tick)) grants++;
        assertEquals(3, grants);
        TerrainRouteBridge.resetSnapshotScheduler();
    }
}
