package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class FollowWaterRouteTest {
    @Test
    public void nodeCenterIsUsedOnlyForUnderwaterNodes() {
        BlockPos node = new BlockPos(1, 64, 2);
        assertVector(node.getCenter(), FollowWaterRoute.nodeCenter(node, true));
        assertVector(node.getBottomCenter(), FollowWaterRoute.nodeCenter(node, false));
    }

    @Test
    public void underwaterApproachRadiusDoesNotChangeLandRadius() {
        assertEquals(1.15, FollowWaterRoute.nodeApproachDistance(true), 0.0);
        assertEquals(0.75, FollowWaterRoute.nodeApproachDistance(false), 0.0);
    }

    @Test
    public void deepDiveFollowsValidAStarNodeCenter() {
        Vec3 self = new Vec3(0.0, 64.0, 0.0);
        Vec3 target = new Vec3(5.0, 60.0, 0.0);
        BlockPos next = new BlockPos(1, 64, 0);
        Vec3 routeDirection = new Vec3(1.0, 0.0, 0.0);

        Vec3 actual = FollowWaterRoute.deepDiveDirection(self, target, routeDirection, next, true, false);

        assertVector(next.getCenter().subtract(self), actual);
    }

    @Test
    public void invalidAStarDirectionDoesNotBecomeDirectTargetMovement() {
        Vec3 self = Vec3.ZERO;
        Vec3 target = new Vec3(5.0, 60.0, 0.0);
        BlockPos next = new BlockPos(1, 64, 0);
        assertVector(Vec3.ZERO, FollowWaterRoute.deepDiveDirection(
                self, target, Vec3.ZERO, next, true, false));
    }

    @Test
    public void directTargetIsReservedForDirectFallbackOrExhaustedRoute() {
        Vec3 self = new Vec3(0.0, 64.0, 0.0);
        Vec3 target = new Vec3(5.0, 60.0, 0.0);
        BlockPos next = new BlockPos(1, 64, 0);
        Vec3 routeDirection = new Vec3(1.0, 0.0, 0.0);

        assertVector(target.subtract(self), FollowWaterRoute.deepDiveDirection(
                self, target, routeDirection, next, true, true));
        assertVector(target.subtract(self), FollowWaterRoute.deepDiveDirection(
                self, target, routeDirection, null, true, false));
    }

    @Test
    public void escapeDirectionUsesRouteNodeBeforeGoalFallback() {
        Vec3 self = new Vec3(0.0, 64.0, 0.0);
        BlockPos goal = new BlockPos(4, 66, 0);
        BlockPos next = new BlockPos(1, 64, 0);

        assertVector(next.getCenter().subtract(self), FollowWaterRoute.escapeNodeDirection(
                self, goal, next, true));
        assertVector(next.getBottomCenter().subtract(self), FollowWaterRoute.escapeNodeDirection(
                self, goal, next, false));
        assertVector(goal.getCenter().subtract(self), FollowWaterRoute.escapeNodeDirection(
                self, goal, null, false));
    }

    @Test
    public void escapeGoalCanBeRestoredAfterAStalledRouteReset() {
        FollowWaterRoute route = new FollowWaterRoute();
        BlockPos goal = new BlockPos(2, 65, 0);
        assertNull(route.currentEscapeGoal());
        route.rememberEscapeGoal(goal);
        assertEquals(goal, route.currentEscapeGoal());
        route.reset();
        assertNull(route.currentEscapeGoal());
        route.rememberEscapeGoal(goal);
        assertEquals(goal, route.currentEscapeGoal());
    }

    private static void assertVector(Vec3 expected, Vec3 actual) {
        assertEquals(expected.x, actual.x, 0.000001);
        assertEquals(expected.y, actual.y, 0.000001);
        assertEquals(expected.z, actual.z, 0.000001);
    }
}
