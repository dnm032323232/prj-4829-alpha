package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import org.junit.Test;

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
