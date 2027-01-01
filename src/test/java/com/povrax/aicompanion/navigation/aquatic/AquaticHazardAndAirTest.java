package com.povrax.aicompanion.navigation.aquatic;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AquaticHazardAndAirTest {
    @Test
    public void airThresholdsHaveInclusiveEdges() {
        assertTrue(AquaticHazardAndAir.shouldStartAirSurface(45));
        assertFalse(AquaticHazardAndAir.shouldStartAirSurface(46));
        assertEquals(50, AquaticHazardAndAir.requiredAirTicks(0.0));
        assertEquals(51, AquaticHazardAndAir.requiredAirTicks(0.01));
        assertEquals(60, AquaticHazardAndAir.requiredAirTicks(1.0));
        assertEquals(240, AquaticHazardAndAir.requiredAirTicks(20.0));
        assertEquals(45, AquaticHazardAndAir.requiredAirTicks(-1.0));
        assertTrue(AquaticHazardAndAir.shouldStartAirSurface(60, 1.0));
        assertFalse(AquaticHazardAndAir.shouldStartAirSurface(61, 1.0));
        assertTrue(AquaticHazardAndAir.shouldStartMagmaOxygen(150, 0.0)); assertFalse(AquaticHazardAndAir.shouldStartMagmaOxygen(151, 0.0));
        assertTrue(AquaticHazardAndAir.shouldStartMagmaOxygen(280, 20.0)); assertFalse(AquaticHazardAndAir.shouldStartMagmaOxygen(281, 20.0));
        assertFalse(AquaticHazardAndAir.shouldStartAirSurface(150, 0.0));
        assertTrue(AquaticHazardAndAir.shouldStartLifeVest(70, 300, 2.5, false, 3.0));
        assertFalse(AquaticHazardAndAir.shouldStartLifeVest(81, 300, 2.5, false, 3.0));
        assertTrue(AquaticHazardAndAir.shouldResumeAfterAirSurface(300, 300));
        assertFalse(AquaticHazardAndAir.shouldResumeAfterAirSurface(299, 300));
        assertFalse(AquaticHazardAndAir.shouldResumeAfterAirSurface(300, 400));
        assertTrue(AquaticHazardAndAir.shouldHoldAirSurfacing(true, 299, 300));
        assertFalse(AquaticHazardAndAir.shouldHoldAirSurfacing(true, 300, 300));
    }

    @Test
    public void lifeVestRequiresNearSurfaceDemandAndReleasesAtFullAir() {
        assertTrue(AquaticHazardAndAir.shouldStartLifeVest(45, 300, 2.5, false));
        assertTrue(AquaticHazardAndAir.shouldStartLifeVest(46, 300, 2.5, true));
        assertFalse(AquaticHazardAndAir.shouldStartLifeVest(46, 300, 2.5, false));
        assertFalse(AquaticHazardAndAir.shouldStartLifeVest(45, 300, 2.5001, false));
        assertFalse(AquaticHazardAndAir.shouldStartLifeVest(45, 300, Double.NaN, false));
        assertFalse(AquaticHazardAndAir.shouldStartLifeVest(300, 300, 2.5, false));
        assertTrue(AquaticHazardAndAir.shouldHoldLifeVest(true, 299, 300));
        assertFalse(AquaticHazardAndAir.shouldHoldLifeVest(true, 300, 300));
        AquaticHazardAndAir.EmergencyIntent intent = new AquaticHazardAndAir.EmergencyIntent(
                AquaticHazardAndAir.Kind.LIFE_VEST, null, false, false);
        assertTrue(intent.swimming());
        assertNull(intent.escape());
    }

    @Test
    public void lifeVestDepthRequiresAnOpenSurfaceInTheSameColumn() {
        BlockPos feet = new BlockPos(0, 62, 0), surface = feet.above(2);
        FakeAccess access = new FakeAccess();
        access.addWater(feet); access.addWater(feet.above()); access.addWater(surface);
        access.clear.add(surface.above()); access.clear.add(surface.above(2));
        assertEquals(2.5, AquaticHazardAndAir.ownColumnDepth(access, feet, 62.5, 320), 0.0);
        FakeAccess otherColumn = new FakeAccess();
        otherColumn.addWater(feet); otherColumn.addWater(feet.above());
        BlockPos nearby = surface.east();
        otherColumn.addWater(nearby); otherColumn.addWater(nearby.below());
        otherColumn.clear.add(nearby.above()); otherColumn.clear.add(nearby.above(2));
        assertTrue(Double.isNaN(AquaticHazardAndAir.ownColumnDepth(otherColumn, feet, 62.5, 320)));
        access.addWater(surface.above());
        assertTrue(Double.isNaN(AquaticHazardAndAir.ownColumnDepth(access, feet, 62.5, 320)));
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
    @Test public void waterBreathingCancellationHonorsDurationAndCooperativeMagma() {
        assertFalse(AquaticHazardAndAir.shouldCancelAirForWaterBreathing(100, false)); assertTrue(AquaticHazardAndAir.shouldCancelAirForWaterBreathing(101, false)); assertFalse(AquaticHazardAndAir.shouldCancelAirForWaterBreathing(101, true)); assertFalse(AquaticHazardAndAir.shouldCancelAirForWaterBreathing(0, false));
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
        AquaticHazardAndAir.EmergencyIntent magma = AquaticHazardAndAir.magmaIntent(escape);
        assertFalse(magma.shift());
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
    public void oxygenSourceChoiceUsesSurfaceAirBottomCenter() {
        Vec3 origin = new Vec3(0.0, 4.4, 0.5);
        BlockPos surface = new BlockPos(4, 4, 0), magma = new BlockPos(4, 3, 0);
        assertTrue(AquaticHazardAndAir.useMagmaOxygen(origin, surface, magma));
    }

    @Test
    public void magmaAndBubblesSkipSideEscapeButUnrelatedThermalHazardRemains() {
        BlockPos center = new BlockPos(0, 64, 0), active = center.east(), unrelated = center.south();
        FakeAccess access = new FakeAccess(); access.addMagma(active); access.addHazard(unrelated);
        assertEquals(unrelated, AquaticHazardAndAir.nearbyHazard(access, center, active));
        FakeAccess postMagma = new FakeAccess(); postMagma.addMagma(center.below()); postMagma.bubbles.add(center); postMagma.bubbles.add(center.above());
        assertNull(AquaticHazardAndAir.nearbyHazard(postMagma, center, null));
        FakeAccess onlyActive = new FakeAccess(); onlyActive.addMagma(active); onlyActive.bubbles.add(active.above());
        assertNull(AquaticHazardAndAir.nearbyHazard(onlyActive, center, active));
    }

    @Test
    public void surfaceRefillUsesEitherNearEntity() {
        assertTrue(AquaticHazardAndAir.surfaceRefillAllowed(3.0, 20.0));
        assertTrue(AquaticHazardAndAir.surfaceRefillAllowed(20.0, 3.0));
        assertFalse(AquaticHazardAndAir.surfaceRefillAllowed(3.1, 20.0));
        assertFalse(AquaticHazardAndAir.surfaceRefillAllowed(20.0, 3.1));
        assertFalse(AquaticHazardAndAir.surfaceRefillAllowed(Double.NaN, Double.NaN));
    }

    @Test
    public void cooperativeMagmaHasSeparateStandingShiftIntent() {
        assertTrue(AquaticEmergencyPolicy.cooperativePose(Pose.STANDING));
        assertTrue(AquaticEmergencyPolicy.cooperativePose(Pose.CROUCHING));
        assertFalse(AquaticEmergencyPolicy.cooperativePose(Pose.SWIMMING));
        AquaticHazardAndAir.EmergencyIntent coop = new AquaticHazardAndAir.EmergencyIntent(
                AquaticHazardAndAir.Kind.MAGMA_COOP, new BlockPos(1, 65, 0), false, true, false);
        assertEquals(AquaticHazardAndAir.Kind.MAGMA_COOP, coop.kind());
        assertTrue(coop.shift());
        assertFalse(coop.swimming());
        assertFalse(coop.crouch());
    }

    @Test
    public void cooperativeStandUsesOnlyDirectClearColumn() {
        BlockPos magma = new BlockPos(0, 64, 0), direct = magma.above(), adjacent = direct.east();
        FakeAccess access = new FakeAccess();
        access.addMagma(magma);
        access.addWater(direct); access.addWater(direct.above());
        access.addWater(adjacent); access.addWater(adjacent.above());
        assertEquals(direct, AquaticEmergencyPolicy.cooperativeStand(access, magma, direct.getCenter()));
        access.clear.remove(direct);
        assertNull(AquaticEmergencyPolicy.cooperativeStand(access, magma, direct.getCenter()));
        access.clear.add(direct); access.bubbles.add(direct);
        assertEquals(direct, AquaticEmergencyPolicy.cooperativeStand(access, magma, direct.getCenter()));
        access.bubbles.add(adjacent);
        assertFalse(AquaticEmergencyPolicy.isMagmaStand(access, adjacent));
    }

    @Test
    public void magmaColumnIncludesStandAndBubbleColumnButNotAdjacentBlocks() {
        BlockPos magma = new BlockPos(0, 64, 0);
        assertTrue(AquaticEmergencyPolicy.isMagmaColumn(magma, magma));
        assertTrue(AquaticEmergencyPolicy.isMagmaColumn(magma, magma.above()));
        assertTrue(AquaticEmergencyPolicy.isMagmaColumn(magma, magma.above(2)));
        assertFalse(AquaticEmergencyPolicy.isMagmaColumn(magma, magma.east()));
        assertFalse(AquaticEmergencyPolicy.isMagmaColumn(null, magma));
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

    private static final class FakeAccess implements AquaticContext.Access {
        private final Set<BlockPos> water = new HashSet<>(), clear = new HashSet<>(), fitted = new HashSet<>();
        private final Set<BlockPos> bubbles = new HashSet<>();
        private final Map<BlockPos, BlockState> states = new HashMap<>();
        private void addMagma(BlockPos pos) { states.put(pos, Blocks.MAGMA_BLOCK.defaultBlockState()); }
        private void addHazard(BlockPos pos) { states.put(pos, Blocks.LAVA.defaultBlockState()); }
        private void addWater(BlockPos pos) { water.add(pos); clear.add(pos); fitted.add(pos); }
        @Override public BlockState stateAt(BlockPos pos) { return states.get(pos); }
        @Override public boolean waterAt(BlockPos pos) { return water.contains(pos); }
        @Override public boolean clearAt(BlockPos pos) { return clear.contains(pos); }
        @Override public boolean fitsSwimBox(BlockPos pos) { return fitted.contains(pos); }
        @Override public boolean downwardBubbleAt(BlockPos pos) { return bubbles.contains(pos); }
    }
}
