package com.povrax.aicompanion.navigation;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowWaterRouteProgressTest {
    @Test
    public void landTargetRefreshesAtFifteenTicksWithoutProgress() {
        FollowWaterRouteProgress progress = new FollowWaterRouteProgress();
        Vec3 position = new Vec3(0.0, 64.0, 0.0);
        assertFalse(progress.shouldRefresh(position, true, 0));
        for (int tick = 1; tick < FollowWaterRouteProgress.REFRESH_TICKS; tick++) {
            assertFalse(progress.shouldRefresh(position, true, tick));
        }
        assertTrue(progress.shouldRefresh(position, true, FollowWaterRouteProgress.REFRESH_TICKS));
        assertFalse(progress.shouldRefresh(position, true, FollowWaterRouteProgress.REFRESH_TICKS + 1));
    }

    @Test
    public void pointTwoProgressRestartsWindowAndUnderwaterTargetUsesSameTimer() {
        FollowWaterRouteProgress progress = new FollowWaterRouteProgress();
        Vec3 start = new Vec3(0.0, 64.0, 0.0);
        Vec3 moved = start.add(0.2, 0.0, 0.0);
        assertFalse(progress.shouldRefresh(start, true, 0));
        assertFalse(progress.shouldRefresh(moved, true, 1));
        assertFalse(progress.shouldRefresh(moved, true, 15));
        assertTrue(progress.shouldRefresh(moved, true, 16));
        assertFalse(progress.shouldRefresh(start, false, 100));
        assertFalse(progress.shouldRefresh(start, true, 101));
        assertFalse(progress.shouldRefresh(start, true, 114));
        assertTrue(progress.shouldRefresh(start, true, 115));
        assertFalse(progress.shouldRefresh(start, true, 116));
        assertFalse(FollowWaterRouteProgress.shouldRefresh(14));
        assertTrue(FollowWaterRouteProgress.shouldRefresh(15));
    }

    @Test
    public void underwaterTargetAlsoRefreshesAfterFifteenStationaryTicks() {
        FollowWaterRouteProgress progress = new FollowWaterRouteProgress();
        Vec3 position = new Vec3(0.0, 60.0, 0.0);
        assertFalse(progress.shouldRefresh(position, false, 0));
        for (int tick = 1; tick < FollowWaterRouteProgress.REFRESH_TICKS; tick++) {
            assertFalse(progress.shouldRefresh(position, false, tick));
        }
        assertTrue(progress.shouldRefresh(position, false, FollowWaterRouteProgress.REFRESH_TICKS));
    }

    @Test
    public void flyingTargetSuppressesStationaryProgressRefresh() {
        FollowWaterRouteProgress progress = new FollowWaterRouteProgress();
        Vec3 position = new Vec3(0.0, 80.0, 0.0);
        assertFalse(progress.shouldRefresh(position, true, true, 0));
        assertFalse(progress.shouldRefresh(position, true, true, FollowWaterRouteProgress.REFRESH_TICKS));
        assertFalse(progress.shouldRefresh(position, true, true, FollowWaterRouteProgress.REFRESH_TICKS + 1));
    }

    @Test
    public void leavingWaterClearsTheWaterRouteImmediately() {
        assertTrue(FollowWaterRoute.shouldClearOnLand(false));
        assertFalse(FollowWaterRoute.shouldClearOnLand(true));
    }
}
