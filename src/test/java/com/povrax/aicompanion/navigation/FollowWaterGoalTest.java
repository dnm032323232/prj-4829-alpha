package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import org.junit.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

public class FollowWaterGoalTest {
    @Test
    public void underwaterTargetUsesItsRealPositionWithoutSurfaceScan() {
        BlockPos target = new BlockPos(2, 60, -3);
        BlockPos surface = target.above(8);
        AtomicInteger scans = new AtomicInteger();

        BlockPos resolved = FollowWaterGoal.selectGoal(true, true, target, () -> {
            scans.incrementAndGet();
            return surface;
        });

        assertSame(target, resolved);
        assertEquals(0, scans.get());
    }

    @Test
    public void flyingTargetUsesNearestSurfaceBelowInsteadOfAirPosition() {
        BlockPos target = new BlockPos(4, 80, -2);
        BlockPos near = new BlockPos(5, 79, -2);
        BlockPos far = new BlockPos(8, 78, -2);
        BlockPos above = target.above();
        BlockPos ground = new BlockPos(4, 70, -2);

        assertEquals(near, FollowWaterGoal.selectFlyingGoal(target, List.of(far, above, near), ground));
        assertEquals(12, FollowWaterGoal.FLYING_SURFACE_RADIUS);
    }

    @Test
    public void flyingTargetFallsBackToSupportedGroundOnlyBelowTarget() {
        BlockPos target = new BlockPos(4, 80, -2);
        BlockPos ground = new BlockPos(4, 70, -2);
        assertEquals(ground, FollowWaterGoal.selectFlyingGoal(target, List.of(), ground));
        assertNull(FollowWaterGoal.selectFlyingGoal(target, List.of(), target));
        assertNull(FollowWaterGoal.selectFlyingGoal(target, List.of(), null));
    }

    @Test
    public void onlySurfaceSwimmerUsesTopWaterGoal() {
        BlockPos target = new BlockPos(2, 64, -3);
        BlockPos surface = target.above(3);
        AtomicInteger scans = new AtomicInteger();

        assertEquals(surface, FollowWaterGoal.selectGoal(false, true, target, () -> {
            scans.incrementAndGet();
            return surface;
        }));
        assertNull(FollowWaterGoal.selectGoal(false, false, target, () -> {
            scans.incrementAndGet();
            return surface;
        }));
        assertEquals(1, scans.get());
    }
}
