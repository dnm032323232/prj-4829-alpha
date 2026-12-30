package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WaterRouteSteeringTest {
    @Test
    public void lookAheadSelectsFarthestClearNodeWithinThree() {
        List<BlockPos> route = route(5);
        Vec3 self = route.get(0).getCenter();

        Vec3 actual = WaterRouteSteering.direction(route, 0, self, true, target -> true);

        assertVector(route.get(3).getCenter().subtract(self), actual);
    }

    @Test
    public void centerNextSkipsLookAheadAndUsesExactNodeCenter() {
        List<BlockPos> route = route(5);
        Vec3 self = route.get(0).getCenter().add(0.2, 0.1, 0.2);

        Vec3 actual = WaterRouteSteering.direction(route, 0, self, true, true, target -> true);
        assertVector(route.get(0).getCenter().subtract(self), actual);
        Vec3 surface = WaterRouteSteering.direction(route, 0, self, false, true, target -> true);
        assertVector(route.get(0).getCenter().subtract(self), surface);
    }

    @Test
    public void solidCeilingLowersCenterAndLookAheadTargets() {
        BlockPos first = new BlockPos(0, 64, 0);
        BlockPos second = new BlockPos(1, 64, 0);
        List<BlockPos> route = List.of(first, second);
        Vec3 self = first.getCenter();

        Vec3 centered = WaterRouteSteering.direction(route, 0, self, true, true,
                target -> true, pos -> pos.equals(first));
        assertVector(new Vec3(0.5, 64.20, 0.5).subtract(self), centered);

        Vec3 lookAhead = WaterRouteSteering.direction(route, 0, self, true, false,
                target -> true, pos -> pos.equals(second));
        assertVector(new Vec3(1.5, 64.20, 0.5).subtract(self), lookAhead);
    }

    @Test
    public void blockedLookAheadFallsBackToNearestClearNode() {
        List<BlockPos> route = route(4);
        Vec3 self = route.get(0).getCenter();

        Vec3 actual = WaterRouteSteering.direction(route, 0, self, true,
                target -> target.x < 2.5);

        assertVector(route.get(1).getCenter().subtract(self), actual);
    }

    @Test
    public void blockedWindowUsesActiveNodeCenter() {
        List<BlockPos> route = route(3);
        Vec3 self = route.get(0).getBottomCenter();

        Vec3 actual = WaterRouteSteering.direction(route, 0, self, true, target -> false);

        assertVector(route.get(0).getCenter().subtract(self), actual);
    }

    @Test
    public void upwardUnderwaterRouteCentersActiveNodeInsteadOfLookingAhead() {
        BlockPos below = new BlockPos(0, 63, 0);
        BlockPos above = below.above();
        Vec3 self = below.getCenter().add(0.2, 0.0, 0.2);

        Vec3 actual = WaterRouteSteering.direction(List.of(below, above), 0, self, true,
                target -> true);

        assertVector(below.getCenter().subtract(self), actual);
        assertTrue(WaterRouteSteering.shouldCenterAscendingUnderwater(
                List.of(below, above), 0, self, true));
        assertFalse(WaterRouteSteering.shouldCenterAscendingUnderwater(
                List.of(below, above), 0, self, false));
    }

    @Test
    public void activeNodeAboveCompanionForcesCenterWithoutRisingAhead() {
        BlockPos active = new BlockPos(0, 65, 0);
        List<BlockPos> route = List.of(active, active.east());
        Vec3 self = new BlockPos(0, 64, 0).getCenter();

        assertTrue(WaterRouteSteering.shouldCenterAscendingUnderwater(route, 0, self, true));
        assertVector(active.getCenter().subtract(self), WaterRouteSteering.direction(
                route, 0, self, true, target -> true));
    }

    @Test
    public void risingNodeInsideLookAheadWindowForcesActiveNodeCenter() {
        BlockPos active = new BlockPos(0, 64, 0);
        List<BlockPos> route = List.of(active, active.east(), active.east().east(),
                active.east().east().east().above());
        Vec3 self = active.getCenter().add(0.2, 0.0, 0.2);

        assertTrue(WaterRouteSteering.shouldCenterAscendingUnderwater(route, 0, self, true));
        assertVector(active.getCenter().subtract(self), WaterRouteSteering.direction(
                route, 0, self, true, target -> true));
    }

    @Test
    public void risingNodeOutsideLookAheadWindowDoesNotDisableIt() {
        BlockPos active = new BlockPos(0, 64, 0);
        List<BlockPos> route = List.of(active, active.east(), active.east().east(),
                active.east().east().east(), active.east().east().east().east().above());
        Vec3 self = active.getCenter().add(0.2, 0.0, 0.2);

        assertFalse(WaterRouteSteering.shouldCenterAscendingUnderwater(route, 0, self, true));
        assertVector(route.get(3).getCenter().subtract(self), WaterRouteSteering.direction(
                route, 0, self, true, target -> true));
    }

    private static List<BlockPos> route(int count) {
        BlockPos[] nodes = new BlockPos[count];
        for (int i = 0; i < count; i++) nodes[i] = new BlockPos(i, 64, 0);
        return List.of(nodes);
    }

    private static void assertVector(Vec3 expected, Vec3 actual) {
        assertEquals(expected.x, actual.x, 0.000001);
        assertEquals(expected.y, actual.y, 0.000001);
        assertEquals(expected.z, actual.z, 0.000001);
    }
}
