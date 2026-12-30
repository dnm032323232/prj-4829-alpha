package com.povrax.aicompanion.navigation.parkour;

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
    public void landingAndTakeoffBoundariesAreExplicit() {
        Vec3 center = new Vec3(2.5, 64.0, 0.5);
        assertTrue(ParkourController.nearLanding(new Vec3(3.25, 64.0, 0.5), center, 64.0));
        assertFalse(ParkourController.nearLanding(new Vec3(3.250001, 64.0, 0.5), center, 64.0));
        assertFalse(ParkourController.nearLanding(new Vec3(2.5, 64.66, 0.5), center, 64.0));

        Vec3 fromCenter = new Vec3(0.5, 64.0, 0.5), direction = new Vec3(1.0, 0.0, 0.0);
        Vec3 front = ParkourMovementGeometry.frontEdge(fromCenter, direction);
        assertEquals(0.88, front.x, 0.0001);
        assertTrue(ParkourMovementGeometry.atTakeOffEdge(new Vec3(0.8, 64.0, 0.5), fromCenter, direction));
        assertTrue(ParkourMovementGeometry.atTakeOffEdge(front, fromCenter, direction));
        assertFalse(ParkourMovementGeometry.atTakeOffEdge(new Vec3(0.7, 64.0, 0.5), fromCenter, direction));
        assertFalse(ParkourMovementGeometry.atTakeOffEdge(new Vec3(0.2, 64.0, 0.5), fromCenter, direction));
        assertFalse(ParkourMovementGeometry.atTakeOffEdge(new Vec3(0.8, 64.0, 0.8), fromCenter, direction));
        assertTrue(ParkourMovementGeometry.atTakeOffEdge(front.add(new Vec3(0.0, 0.18, 0.0)), fromCenter, direction));
        assertFalse(ParkourMovementGeometry.atTakeOffEdge(front.add(new Vec3(0.0, 0.18001, 0.0)), fromCenter, direction));
        assertFalse(ParkourController.atTakeOffEdge(fromCenter, front, fromCenter, true));
        assertTrue(ParkourController.atTakeOffEdge(new Vec3(0.8, 64.0, 0.5), front, fromCenter, false));
    }

    @Test
    public void rearRunwayUsesOneBlockPerRunUpTick() {
        Vec3 center = new Vec3(0.5, 64.0, 0.5), direction = new Vec3(1.0, 0.0, 0.0);
        Vec3 one = ParkourMovementGeometry.rearRunway(center, direction, 1);
        Vec3 three = ParkourMovementGeometry.rearRunway(center, direction, 3);
        assertEquals(-0.5, one.x, 0.0001);
        assertEquals(-2.5, three.x, 0.0001);
        assertEquals(center, ParkourMovementGeometry.rearRunway(center, direction, 0));
        assertEquals(center.y, three.y, 0.0);
    }

    @Test
    public void backstepAndLandingDampingPreserveVerticalVelocity() {
        Vec3 position = new Vec3(1.0, 64.0, 2.0);
        Vec3 direction = new Vec3(1.0, 0.0, 0.0);
        assertEquals(new Vec3(0.4, 64.0, 2.0), ParkourController.backstepTarget(position, direction));
        Vec3 damped = ParkourController.dampHorizontal(new Vec3(2.0, -0.3, -4.0), 0.25);
        assertEquals(new Vec3(0.5, -0.3, -1.0), damped);
        assertEquals(0.6, ParkourController.BACKSTEP_DISTANCE, 0.0);
        assertEquals(0.35, ParkourController.NARROW_RADIUS, 0.0);
    }

    @Test
    public void airDampingRemovesOnlyLateralVelocity() {
        Vec3 damped = ParkourMovementGeometry.dampLateral(new Vec3(2.0, -0.3, 1.0),
                new Vec3(1.0, 0.0, 0.0), ParkourMovementGeometry.LATERAL_DAMPING);
        assertEquals(new Vec3(2.0, -0.3, 0.8), damped);
        Vec3 diagonal = ParkourMovementGeometry.dampLateral(new Vec3(2.0, -0.3, 1.0),
                new Vec3(2.0, 0.0, 0.0), ParkourMovementGeometry.LATERAL_DAMPING);
        assertEquals(damped, diagonal);
    }
}
