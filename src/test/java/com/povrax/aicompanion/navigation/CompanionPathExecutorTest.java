package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CompanionPathExecutorTest {

    @Test
    public void transitionTypesKeepGridDistancesExplicit() {
        BlockPos from = new BlockPos(0, 2, 0);
        assertEquals(CompanionPathExecutor.Transition.TRAVERSE,
                PathExecutorGeometry.transitionType(from, from.offset(1, 0, 0)));
        assertEquals(CompanionPathExecutor.Transition.ASCEND,
                PathExecutorGeometry.transitionType(from, from.offset(1, 1, 0)));
        assertEquals(CompanionPathExecutor.Transition.DESCEND,
                PathExecutorGeometry.transitionType(from, from.offset(1, -1, 0)));
        assertEquals(CompanionPathExecutor.Transition.PARKOUR,
                PathExecutorGeometry.transitionType(from, from.offset(2, 0, 0)));
        assertEquals(CompanionPathExecutor.Transition.PARKOUR,
                PathExecutorGeometry.transitionType(from, from.offset(3, 1, 0)));
    }

    @Test
    public void nodeAdvanceUsesInclusivePointSixFiveBlockTolerance() {
        BlockPos pos = new BlockPos(4, 2, -3);
        assertEquals(0.65, CompanionPathExecutor.NODE_TOLERANCE, 0.0);
        assertTrue(PathExecutorGeometry.nearNode(new Vec3(5.15, 2.65, -1.85), pos));
        assertFalse(PathExecutorGeometry.nearNode(new Vec3(5.16, 2.0, -2.5), pos));
        assertFalse(PathExecutorGeometry.nearNode(new Vec3(4.5, 2.66, -2.5), pos));
        assertFalse(PathExecutorGeometry.nearNode(new Vec3(4.5, 2.0, -1.84), pos));
    }

    @Test
    public void overshootRequiresCloseIncreasingDistance() {
        assertTrue(CompanionPathExecutor.isOvershoot(0.8, 0.9));
        assertFalse(CompanionPathExecutor.isOvershoot(0.9, 0.8));
        assertFalse(CompanionPathExecutor.isOvershoot(0.8, 1.1));
        assertFalse(CompanionPathExecutor.isOvershoot(1.2, 1.3));
        assertFalse(CompanionPathExecutor.isOvershoot(-1.0, 0.2));
    }

    @Test
    public void routeRequestsUseStrictTargetAndDeviationThresholds() {
        List<BlockPos> route = List.of(new BlockPos(0, 0, 0), new BlockPos(10, 0, 0));
        Vec3 origin = Vec3.ZERO;
        Vec3 onRoute = new Vec3(5.5, 0.0, 0.5);
        assertFalse(PathExecutorGeometry.shouldRequestNewRoute(origin,
                new Vec3(3.5, 0.0, 0.0), onRoute, route));
        assertTrue(PathExecutorGeometry.shouldRequestNewRoute(origin,
                new Vec3(3.5001, 0.0, 0.0), onRoute, route));
        assertFalse(PathExecutorGeometry.shouldRequestNewRoute(origin, origin,
                new Vec3(5.5, 0.0, 3.0), route));
        assertTrue(PathExecutorGeometry.shouldRequestNewRoute(origin, origin,
                new Vec3(5.5, 0.0, 3.0001), route));
    }

    @Test
    public void finishedRouteRequestsAgainOnlyBeyondProximityExitDistance() {
        double followDistance = 1.8;
        double threshold = FollowProximityController.EXIT_DISTANCE;
        Vec3 origin = Vec3.ZERO;
        assertFalse(CompanionPathExecutor.finishedRouteNeedsPath(origin,
                new Vec3(followDistance + 0.35, 0.0, 0.0), followDistance, false));
        assertFalse(CompanionPathExecutor.finishedRouteNeedsPath(origin,
                new Vec3(threshold - 0.01, 0.0, 0.0), followDistance, false));
        assertTrue(CompanionPathExecutor.finishedRouteNeedsPath(origin,
                new Vec3(threshold + 0.01, 0.0, 0.0), followDistance, false));
        assertFalse(CompanionPathExecutor.finishedRouteNeedsPath(origin,
                new Vec3(10.0, 0.0, 0.0), followDistance, true));
    }
}
