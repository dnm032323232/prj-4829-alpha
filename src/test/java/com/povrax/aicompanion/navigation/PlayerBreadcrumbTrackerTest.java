package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PlayerBreadcrumbTrackerTest {
    @Test
    public void ringKeepsNewest128PositionsInOriginalOrder() {
        PlayerBreadcrumbTracker tracker = new PlayerBreadcrumbTracker();
        for (int index = 0; index < PlayerBreadcrumbTracker.MAX_BREADCRUMBS + 10; index++) {
            tracker.record(new BlockPos(index, 64, 0));
        }
        List<BlockPos> snapshot = tracker.snapshot();
        assertEquals(PlayerBreadcrumbTracker.MAX_BREADCRUMBS, tracker.size());
        assertEquals(PlayerBreadcrumbTracker.MAX_BREADCRUMBS, snapshot.size());
        assertEquals(new BlockPos(10, 64, 0), snapshot.get(0));
        assertEquals(new BlockPos(137, 64, 0), snapshot.get(snapshot.size() - 1));
    }

    @Test
    public void pruneRemovesOnlyCrumbsWithinOnePointFiveBlocks() {
        PlayerBreadcrumbTracker tracker = new PlayerBreadcrumbTracker();
        BlockPos near = new BlockPos(0, 64, 0), far = new BlockPos(4, 64, 0);
        tracker.record(near);
        tracker.record(far);
        tracker.prune(near.getBottomCenter());
        assertEquals(List.of(far), tracker.snapshot());
        tracker.record(near);
        tracker.prune(near.getBottomCenter().add(1.5, 0, 0));
        assertEquals(List.of(far), tracker.snapshot());
        PlayerBreadcrumbTracker outside = new PlayerBreadcrumbTracker();
        outside.record(near);
        outside.record(far);
        outside.prune(near.getBottomCenter().add(1.5001, 0, 0));
        assertEquals(List.of(near, far), outside.snapshot());
    }

    @Test
    public void candidatesAreFurthestFirstAndLimitedToHorizon() {
        PlayerBreadcrumbTracker tracker = new PlayerBreadcrumbTracker();
        BlockPos near = new BlockPos(0, 64, 0), middle = new BlockPos(5, 64, 0), outside = new BlockPos(20, 64, 0);
        tracker.record(near);
        tracker.record(middle);
        tracker.record(outside);
        Vec3 companion = near.getBottomCenter();
        assertEquals(List.of(middle, near), tracker.candidates(companion, 16));
        assertEquals(List.of(), tracker.candidates(companion, -1));
    }

    @Test
    public void recordingRequiresInclusiveDistanceAndSupportedSurface() {
        Vec3 previous = new Vec3(0, 64, 0);
        assertFalse(PlayerBreadcrumbTracker.hasMovedFarEnough(previous, previous.add(1.49, 0, 0)));
        assertTrue(PlayerBreadcrumbTracker.hasMovedFarEnough(previous, previous.add(1.5, 0, 0)));
        assertFalse(PlayerBreadcrumbTracker.hasMovedFarEnough(null, previous));
        assertTrue(PlayerBreadcrumbTracker.supported(true, false, false, false));
        assertTrue(PlayerBreadcrumbTracker.supported(false, true, false, false));
        assertTrue(PlayerBreadcrumbTracker.supported(false, false, true, false));
        assertFalse(PlayerBreadcrumbTracker.supported(false, true, true, true));
        assertFalse(PlayerBreadcrumbTracker.supported(false, false, false, false));
    }

    @Test
    public void verticalTriggerIsInclusiveAndUnreachableDirectRouteAlsoFallsBack() {
        assertFalse(PlayerBreadcrumbTracker.shouldUseBreadcrumbGoal(66.99, 64, true));
        assertTrue(PlayerBreadcrumbTracker.shouldUseBreadcrumbGoal(67, 64, true));
        assertTrue(PlayerBreadcrumbTracker.shouldUseBreadcrumbGoal(64, 64, false));
        assertFalse(PlayerBreadcrumbTracker.shouldUseBreadcrumbGoal(64, 64, true));
    }
}
