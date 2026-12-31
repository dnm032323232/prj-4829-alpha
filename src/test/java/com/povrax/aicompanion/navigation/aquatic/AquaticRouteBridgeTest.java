package com.povrax.aicompanion.navigation.aquatic;

import com.povrax.aicompanion.navigation.aquatic.AquaticHazardAndAir.EmergencyIntent;
import com.povrax.aicompanion.navigation.aquatic.AquaticHazardAndAir.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AquaticRouteBridgeTest {
    @Test
    public void resolvesGroundedAirborneUnderwaterAndSurfaceGoals() {
        BlockPos target = new BlockPos(4, 80, -2);
        BlockPos support = target.below(8);
        assertEquals(target, AquaticRouteBridge.resolveGoal(target, false, false, true, null,
                pos -> pos.equals(support)));
        assertEquals(support.above(), AquaticRouteBridge.resolveGoal(target, false, false, false, null,
                pos -> pos.equals(support)));
        assertEquals(target, AquaticRouteBridge.resolveGoal(target, true, true, false, null,
                pos -> false));
        BlockPos surface = target.above();
        assertEquals(surface, AquaticRouteBridge.resolveGoal(target, false, true, false, surface,
                pos -> false));
        assertNull(AquaticRouteBridge.selectGoal(false, false, target, surface));
    }

    @Test
    public void emergencyPrecedesShoreLatchAndNormalMotion() {
        EmergencyIntent air = new EmergencyIntent(Kind.AIR, BlockPos.ZERO, false, false);
        assertEquals(AquaticRouteBridge.Mode.EMERGENCY,
                AquaticRouteBridge.mode(air, true, true, true));
        assertEquals(AquaticRouteBridge.Mode.SHORE,
                AquaticRouteBridge.mode(null, true, true, true));
        assertEquals(AquaticRouteBridge.Mode.NORMAL,
                AquaticRouteBridge.mode(null, false, true, true));
        assertEquals(AquaticRouteBridge.Mode.NONE,
                AquaticRouteBridge.mode(null, false, false, true));
        assertFalse(AquaticRouteBridge.shoreLatchForBoard(true, true));
        assertTrue(AquaticRouteBridge.shoreLatchForBoard(false, true));
        assertFalse(AquaticRouteBridge.shoreLatchForBoard(false, false));
    }

    @Test
    public void refreshUsesFifteenTicksTwoPointFiveMovementAndStalledProgress() {
        Vec3 origin = new Vec3(0.0, 64.0, 0.0);
        assertTrue(AquaticRouteBridge.shouldRefresh(null, origin, 0, 0));
        assertFalse(AquaticRouteBridge.shouldRefresh(origin, origin, 100, 114));
        assertTrue(AquaticRouteBridge.shouldRefresh(origin, origin, 100, 115));
        assertFalse(AquaticRouteBridge.shouldRefresh(origin, origin.add(2.5, 0.0, 0.0), 100, 101));
        assertTrue(AquaticRouteBridge.shouldRefresh(origin, origin.add(2.5001, 0.0, 0.0), 100, 101));
        assertFalse(AquaticRouteBridge.shouldRefreshStalled(origin, origin, 100, 114));
        assertTrue(AquaticRouteBridge.shouldRefreshStalled(origin, origin, 100, 115));
        assertFalse(AquaticRouteBridge.shouldRefreshStalled(origin, origin.add(0.2, 0.0, 0.0), 100, 115));
    }

    @Test
    public void routeProgressionAndRemainingSnapshotsStayBounded() {
        List<BlockPos> route = List.of(new BlockPos(0, 64, 0), new BlockPos(1, 64, 0),
                new BlockPos(2, 64, 0));
        assertEquals(route.subList(1, 3), AquaticRouteBridge.remainingRoute(route, 1));
        assertEquals(route, AquaticRouteBridge.remainingRoute(route, -1));
        assertEquals(List.of(), AquaticRouteBridge.remainingRoute(route, 9));
        assertTrue(AquaticRouteBridge.shouldAdvance(new Vec3(0.2, 0.0, 0.0), Vec3.ZERO, true, 0.35));
        assertFalse(AquaticRouteBridge.shouldAdvance(new Vec3(0.8, 0.0, 0.0),
                new Vec3(0.8, 0.0, 0.0), true, 0.35));
    }

    @Test
    public void shorelineHandoffReleasesOnlyOnDryGroundOrWaterTarget() {
        assertTrue(AquaticMotionController.shouldClearShore(false, true, false, false, false));
        assertFalse(AquaticMotionController.shouldClearShore(true, true, false, false, false));
        assertTrue(AquaticMotionController.shouldClearShore(true, false, true, false, true));
        assertTrue(AquaticMotionController.shouldClearShore(true, false, false, true, true));
    }
}
