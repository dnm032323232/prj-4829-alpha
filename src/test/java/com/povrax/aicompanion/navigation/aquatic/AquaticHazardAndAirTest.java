package com.povrax.aicompanion.navigation.aquatic;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AquaticHazardAndAirTest {
    @Test
    public void airThresholdsHaveInclusiveEdges() {
        assertTrue(AquaticHazardAndAir.shouldStartAirSurface(45));
        assertFalse(AquaticHazardAndAir.shouldStartAirSurface(46));
        assertTrue(AquaticHazardAndAir.shouldResumeAfterAirSurface(300, 300));
        assertFalse(AquaticHazardAndAir.shouldResumeAfterAirSurface(299, 300));
        assertFalse(AquaticHazardAndAir.shouldResumeAfterAirSurface(300, 400));
        assertTrue(AquaticHazardAndAir.shouldHoldAirSurfacing(true, 299, 300));
        assertFalse(AquaticHazardAndAir.shouldHoldAirSurfacing(true, 300, 300));
    }

    @Test
    public void waterBreathingUsesDepthDerivedRequiredTicks() {
        assertEquals(76, AquaticHazardAndAir.requiredTicks(2.0));
        assertEquals(84, AquaticHazardAndAir.requiredTicks(2.1));
        assertTrue(AquaticHazardAndAir.shouldSurfaceForWaterBreathing(84, 2.1));
        assertFalse(AquaticHazardAndAir.shouldSurfaceForWaterBreathing(85, 2.1));
        assertTrue(AquaticHazardAndAir.shouldResumeWaterBreathing(true, 85, 2.1));
        assertFalse(AquaticHazardAndAir.shouldResumeWaterBreathing(true, 84, 2.1));
        assertFalse(AquaticHazardAndAir.shouldResumeWaterBreathing(false, 100, 2.1));
        assertFalse(AquaticHazardAndAir.shouldSurfaceForWaterBreathing(60, Double.NaN));
    }

    @Test
    public void approachAndUnderfootBoundariesAreExplicit() {
        assertTrue(AquaticHazardAndAir.withinApproach(1.5, false));
        assertFalse(AquaticHazardAndAir.withinApproach(1.5001, false));
        assertTrue(AquaticHazardAndAir.withinApproach(Double.NaN, true));
        assertFalse(AquaticHazardAndAir.withinApproach(-0.1, false));
        assertTrue(AquaticHazardAndAir.shouldCrouchForMagma(true, 1.5));
        assertFalse(AquaticHazardAndAir.shouldCrouchForMagma(true, 1.5001));
        assertFalse(AquaticHazardAndAir.shouldCrouchForMagma(false, 1.0));
        assertFalse(AquaticHazardAndAir.shouldCrouchForMagma(true, Double.NaN));
        assertFalse(AquaticHazardAndAir.shouldCrouchInWater(true, true));
        assertTrue(AquaticHazardAndAir.shouldCrouchInWater(false, true));
        assertTrue(AquaticHazardAndAir.isUnderfoot(true, false, Double.NaN));
        assertTrue(AquaticHazardAndAir.isUnderfoot(false, true, 0.0));
        assertFalse(AquaticHazardAndAir.isUnderfoot(false, true, 0.1));
        assertTrue(AquaticHazardAndAir.shouldHoldShift(true, true));
        assertTrue(AquaticHazardAndAir.shouldHoldShift(false, false));
        assertFalse(AquaticHazardAndAir.shouldHoldShift(false, true));
    }

    @Test
    public void safeEscapeRequiresClearSafeWater() {
        assertTrue(AquaticHazardAndAir.isSafeEscapeWater(true, true, false, false));
        assertFalse(AquaticHazardAndAir.isSafeEscapeWater(false, true, false, false));
        assertFalse(AquaticHazardAndAir.isSafeEscapeWater(true, false, false, false));
        assertFalse(AquaticHazardAndAir.isSafeEscapeWater(true, true, true, false));
        assertFalse(AquaticHazardAndAir.isSafeEscapeWater(true, true, false, true));
    }

    @Test
    public void escapeDestinationChoosesNearestSafeHorizontalCandidate() {
        BlockPos hazard = new BlockPos(0, 64, 0);
        BlockPos east = hazard.above().east(), west = hazard.above().west();
        Vec3 origin = east.getCenter();
        assertEquals(east, AquaticHazardAndAir.escapeDestination(origin, hazard,
                pos -> pos.equals(east) || pos.equals(west)));
        assertNull(AquaticHazardAndAir.escapeDestination(origin, hazard, pos -> false));
    }

    @Test
    public void emergencyIntentCarriesPoseAndShiftPolicy() {
        BlockPos escape = new BlockPos(1, 65, 0);
        AquaticHazardAndAir.EmergencyIntent air = new AquaticHazardAndAir.EmergencyIntent(
                AquaticHazardAndAir.Kind.AIR, escape, false, false);
        assertTrue(air.swimming());
        assertFalse(air.shift());
        AquaticHazardAndAir.EmergencyIntent hazard = new AquaticHazardAndAir.EmergencyIntent(
                AquaticHazardAndAir.Kind.HAZARD, escape, true, true);
        assertFalse(hazard.swimming());
        assertTrue(hazard.crouch());
        assertTrue(hazard.shift());
        AquaticHazardAndAir.EmergencyIntent bubble = new AquaticHazardAndAir.EmergencyIntent(
                AquaticHazardAndAir.Kind.HAZARD, escape, false, true, true);
        assertTrue(bubble.swimming());
        assertEquals(escape, bubble.escape());
        AquaticHazardAndAir.EmergencyIntent magma = new AquaticHazardAndAir.EmergencyIntent(
                AquaticHazardAndAir.Kind.MAGMA_OXYGEN, escape, false, true, false);
        assertTrue(magma.shift());
        assertFalse(magma.swimming());
        assertFalse(magma.crouch());
    }

    @Test
    public void oxygenSourceChoiceComparesActualRefillDestinations() {
        Vec3 origin = new Vec3(0.5, 64.5, 0.5);
        BlockPos surface = new BlockPos(4, 65, 0), nearMagma = new BlockPos(1, 64, 0);
        BlockPos farMagma = new BlockPos(8, 64, 0);
        assertTrue(AquaticHazardAndAir.useMagmaOxygen(origin, null, nearMagma));
        assertFalse(AquaticHazardAndAir.useMagmaOxygen(origin, surface, null));
        assertTrue(AquaticHazardAndAir.useMagmaOxygen(origin, surface, nearMagma));
        assertFalse(AquaticHazardAndAir.useMagmaOxygen(origin, surface, farMagma));
    }

    @Test
    public void controllerResetClearsAirState() {
        AquaticHazardAndAir controller = new AquaticHazardAndAir();
        assertFalse(controller.isAirSurfacing());
        assertFalse(controller.isWaterBreathingSurfacing());
        assertFalse(controller.isMagmaRefill());
        controller.reset();
        assertFalse(controller.isAirSurfacing());
    }
}
