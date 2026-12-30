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
        Vec3 from = new Vec3(0.5, 64.0, 0.5), edge = new Vec3(1.0, 64.0, 0.5);
        assertFalse(ParkourController.atTakeOffEdge(from, edge, from, false));
        assertTrue(ParkourController.atTakeOffEdge(new Vec3(0.8, 64.0, 0.5), edge, from, false));
        assertTrue(ParkourController.atTakeOffEdge(from, edge, from, true));
        Vec3 centerEdge = new Vec3(0.5, 64.0, 0.5);
        assertTrue(ParkourController.atTakeOffEdge(new Vec3(0.7, 64.0, 0.5), centerEdge, from, false));
        assertFalse(ParkourController.atTakeOffEdge(new Vec3(0.9, 64.0, 0.5), centerEdge, from, false));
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
}
