package com.povrax.aicompanion.navigation.parkour;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class ParkourControllerTest {
    @Test
    public void narrowBrakeHasExactRadiusAndOnlyAppliesToPillars() {
        assertTrue(ParkourController.shouldBrake(true, 0.35));
        assertFalse(ParkourController.shouldBrake(true, 0.350001));
        assertFalse(ParkourController.shouldBrake(false, 0.0));
        assertEquals(25, ParkourController.TIMEOUT_TICKS);
    }

    @Test
    public void diagonalAndNarrowLandingsCenterWithinOneBlock() {
        assertTrue(ParkourController.shouldCenter(true, false, 1.0));
        assertFalse(ParkourController.shouldCenter(true, false, 1.000001));
        assertTrue(ParkourController.shouldCenter(false, true, 0.5));
        assertFalse(ParkourController.shouldCenter(false, false, 0.0));
        Vec3 center = new Vec3(2.5, 64.0, 0.5), edge = center.add(1.0, 0.0, 0.0);
        assertTrue(ParkourController.nearLanding(edge, center, 64.0, true));
        assertFalse(ParkourController.nearLanding(edge.add(0.000001, 0.0, 0.0), center, 64.0, true));
        assertFalse(ParkourController.nearLanding(edge, center, 64.0, false));
        assertEquals(1.0, ParkourController.CENTERING_RADIUS, 0.0);
    }

    @Test
    public void landingAndTakeoffBoundariesAreExplicit() {
        Vec3 center = new Vec3(2.5, 64.0, 0.5);
        assertTrue(ParkourController.nearLanding(new Vec3(3.25, 64.0, 0.5), center, 64.0));
        assertFalse(ParkourController.nearLanding(new Vec3(3.250001, 64.0, 0.5), center, 64.0));
        assertFalse(ParkourController.nearLanding(new Vec3(2.5, 64.66, 0.5), center, 64.0));

        Vec3 fromCenter = new Vec3(0.5, 64.0, 0.5), direction = new Vec3(1.0, 0.0, 0.0);
        Vec3 front = ParkourMovementGeometry.frontEdge(fromCenter, direction);
        assertEquals(0.88, front.x, 0.0001);
        assertTrue(ParkourMovementGeometry.atTakeOffEdge(new Vec3(0.75, 64.0, 0.5), fromCenter, direction));
        assertFalse(ParkourMovementGeometry.atTakeOffEdge(new Vec3(0.749999, 64.0, 0.5), fromCenter, direction));
        assertTrue(ParkourMovementGeometry.atTakeOffEdge(new Vec3(1.35, 64.0, 0.5), fromCenter, direction));
        assertFalse(ParkourMovementGeometry.atTakeOffEdge(new Vec3(1.350001, 64.0, 0.5), fromCenter, direction));
        assertTrue(ParkourMovementGeometry.atTakeOffEdge(new Vec3(0.8, 64.0, 0.95), fromCenter, direction));
        assertFalse(ParkourMovementGeometry.atTakeOffEdge(new Vec3(0.8, 64.0, 0.950001), fromCenter, direction));
        assertTrue(ParkourMovementGeometry.atTakeOffEdge(new Vec3(0.8, 64.65, 0.5), fromCenter, direction));
        assertFalse(ParkourMovementGeometry.atTakeOffEdge(new Vec3(0.8, 64.650001, 0.5), fromCenter, direction));
        assertFalse(ParkourMovementGeometry.atTakeOffEdge(new Vec3(0.8, 64.0, 0.5), fromCenter, Vec3.ZERO));
        assertTrue(ParkourMovementGeometry.atTakeOffEdge(front, fromCenter, direction));
        assertFalse(ParkourController.atTakeOffEdge(fromCenter, front, fromCenter, true));
        assertTrue(ParkourController.atTakeOffEdge(new Vec3(0.8, 64.0, 0.5), front, fromCenter, false));
    }

    @Test
    public void rearRunwayUsesBoundedRunUpDistances() {
        Vec3 center = new Vec3(0.5, 64.0, 0.5), direction = new Vec3(1.0, 0.0, 0.0);
        Vec3 one = ParkourMovementGeometry.rearRunway(center, direction, 1);
        Vec3 two = ParkourMovementGeometry.rearRunway(center, direction, 2);
        Vec3 three = ParkourMovementGeometry.rearRunway(center, direction, 3);
        assertEquals(0.15, one.x, 0.0001);
        assertEquals(-1.0, two.x, 0.0001);
        assertEquals(-1.0, three.x, 0.0001);
        assertEquals(center, ParkourMovementGeometry.rearRunway(center, direction, 0));
        assertEquals(center.y, three.y, 0.0);
        assertEquals(12, ParkourController.RUN_UP_PHASE_LIMIT);
    }

    @Test
    public void backstepAndLandingDampingPreserveVerticalVelocity() {
        Vec3 position = new Vec3(1.0, 64.0, 2.0);
        Vec3 direction = new Vec3(1.0, 0.0, 0.0);
        assertEquals(new Vec3(0.4, 64.0, 2.0), ParkourController.backstepTarget(position, direction));
        Vec3 damped = ParkourController.dampHorizontal(new Vec3(2.0, -0.3, -4.0), 0.25);
        assertEquals(new Vec3(0.5, -0.3, -1.0), damped);
        Vec3 landingDamped = ParkourController.dampHorizontal(new Vec3(2.0, -0.3, -4.0),
                ParkourController.LANDING_DAMPING);
        assertEquals(new Vec3(0.4, -0.3, -0.8), landingDamped);
        assertEquals(0.6, ParkourController.BACKSTEP_DISTANCE, 0.0);
        assertEquals(0.35, ParkourController.NARROW_RADIUS, 0.0);
        assertEquals(0.20, ParkourController.LANDING_DAMPING, 0.0);
    }

    @Test
    public void pillarEdgeUsesTheBottomCenterForZeroRunUpAlignment() {
        BlockPos from = new BlockPos(0, 64, 0), to = new BlockPos(2, 64, 0);
        ParkourJumpPolicy.Rule rule = ParkourJumpPolicy.evaluate(1, 0, false, true, 0, false, true, true);
        SprintJumpSimulator.SimulationResult simulation = new SprintJumpSimulator.SimulationResult(
                true, 0, false, true, -90.0F, new Vec3(2.5, 64.0, 0.5));
        ParkourEdge edge = new ParkourEdge(from, to, 1, 0.0, false, 64.0, 64.0, rule, simulation);
        assertEquals(from.getBottomCenter(), edge.takeOffCenter());
        assertEquals(0, edge.runUpTicks());
    }

    @Test
    public void airDampingRemovesOnlyLateralVelocity() {
        Vec3 damped = ParkourMovementGeometry.dampLateral(new Vec3(2.0, -0.3, 1.0),
                new Vec3(1.0, 0.0, 0.0), ParkourMovementGeometry.LATERAL_DAMPING);
        assertEquals(new Vec3(2.0, -0.3, 0.45), damped);
        Vec3 diagonal = ParkourMovementGeometry.dampLateral(new Vec3(2.0, -0.3, 1.0),
                new Vec3(2.0, 0.0, 0.0), ParkourMovementGeometry.LATERAL_DAMPING);
        assertEquals(damped, diagonal);
        Vec3 diagonalDirection = new Vec3(1.0, 0.0, 1.0).normalize();
        Vec3 diagonalDamped = ParkourMovementGeometry.dampLateral(new Vec3(1.0, -0.3, 0.0),
                diagonalDirection, ParkourMovementGeometry.LATERAL_DAMPING);
        assertEquals(0.725, diagonalDamped.x, 0.000001);
        assertEquals(-0.3, diagonalDamped.y, 0.0);
        assertEquals(0.275, diagonalDamped.z, 0.000001);
    }
}
