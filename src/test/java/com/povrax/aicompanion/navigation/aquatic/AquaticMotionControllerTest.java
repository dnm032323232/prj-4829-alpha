package com.povrax.aicompanion.navigation.aquatic;
import net.minecraft.core.BlockPos; import net.minecraft.world.level.block.Blocks; import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import java.util.HashSet;
import java.util.Set;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
public class AquaticMotionControllerTest {
    @Test public void diveSpeedScalesAndClamps() {
        assertEquals(0.12, AquaticMotionController.divingVerticalSpeed(1.0), 0.000001); assertEquals(-0.12, AquaticMotionController.divingVerticalSpeed(-1.0), 0.000001);
        assertEquals(0.22, AquaticMotionController.divingVerticalSpeed(10.0), 0.000001); assertEquals(-0.22, AquaticMotionController.divingVerticalSpeed(-10.0), 0.000001); assertEquals(0.0, AquaticMotionController.divingVerticalSpeed(Double.NaN), 0.0);
    }
    @Test public void onlyDeepSubmergedTargetsDive() {
        assertTrue(AquaticMotionController.shouldDive(64.0, 62.19, true, false));
        assertFalse(AquaticMotionController.shouldDive(64.0, 62.2, true, false));
        assertFalse(AquaticMotionController.shouldDive(64.0, 62.19, false, false));
        assertFalse(AquaticMotionController.shouldDive(64.0, 62.19, true, true));
        assertFalse(AquaticMotionController.shouldDive(new Vec3(0.0, -1.0, 0.0), false, false));
        assertFalse(AquaticMotionController.shouldDive(Vec3.ZERO, true, false));
        assertFalse(AquaticMotionController.shouldDive(new Vec3(0.0, -2.0, 0.0), true, false));
        assertFalse(AquaticMotionController.shouldDive(new Vec3(Double.NaN, -2.0, 0.0), true, false));
        Vec3 dive = AquaticMotionController.steeringVelocity(Vec3.ZERO, new Vec3(0.0, -1.0, 0.0),
                AquaticMotionController.verticalColumnSpeed(new Vec3(0.0, -1.0, 0.0)), 0.06, false);
        assertEquals(-0.16, dive.y, 0.000001);
    }
    @Test public void lowAirThresholdAndSurfaceBreathAreExplicit() {
        assertTrue(AquaticMotionController.needsSurfaceBreath(139)); assertFalse(AquaticMotionController.needsSurfaceBreath(140)); assertTrue(AquaticMotionController.shouldSurfaceBreath(false, false, 139, true)); assertFalse(AquaticMotionController.shouldSurfaceBreath(true, false, 139, true)); assertFalse(AquaticMotionController.shouldSurfaceBreath(false, true, 139, true)); assertFalse(AquaticMotionController.shouldSurfaceBreath(false, false, 140, true)); assertEquals(260, AquaticMotionController.SURFACE_AIR_SUPPLY); assertEquals(300, AquaticMotionController.MAX_AIR_SUPPLY); assertTrue(AquaticMotionController.shouldStandAtSurface(1.99, 300, true, false)); assertTrue(AquaticMotionController.shouldStandAtSurface(1.0, 259, true, false)); assertFalse(AquaticMotionController.shouldStandAtSurface(2.0, 300, true, false)); assertFalse(AquaticMotionController.shouldStandAtSurface(2.0, 259, true, false)); assertFalse(AquaticMotionController.shouldStandAtSurface(1.0, 259, false, false)); assertFalse(AquaticMotionController.shouldStandAtSurface(1.0, 139, true, true)); assertFalse(AquaticMotionController.shouldStandAtSurface(1.0, 139, true, false)); assertTrue(AquaticMotionController.shouldStandAtSurface(Double.NaN, 259, true, false)); assertFalse(AquaticMotionController.shouldStandAtSurface(Double.NaN, 260, true, false)); assertFalse(AquaticMotionController.shouldStandAtSurface(-0.01, 259, true, false)); assertFalse(AquaticMotionController.shouldStandAtSurface(Double.POSITIVE_INFINITY, 259, true, false)); assertTrue(AquaticMotionController.isDeepWater(2.0)); assertFalse(AquaticMotionController.isDeepWater(1.99)); assertFalse(AquaticMotionController.isDeepWater(Double.NaN));
        Vec3 breath = AquaticMotionController.surfaceBreathVelocity(new Vec3(0.1, -0.2, 0.2));
        assertEquals(0.14, breath.y, 0.000001); assertEquals(0.1, breath.x, 0.000001); assertEquals(0.2, breath.z, 0.000001);
        assertEquals(0.3, AquaticMotionController.surfaceBreathVelocity(new Vec3(0.0, 0.3, 0.0)).y, 0.000001); assertEquals(0.14, AquaticMotionController.surfaceBreathVelocity(null).y, 0.000001);
        assertEquals(0.16, AquaticMotionController.upwardAscentCap(0.22), 0.000001); assertEquals(0.16, AquaticMotionController.upwardAscentCap(0.16), 0.000001); assertEquals(-0.22, AquaticMotionController.upwardAscentCap(-0.22), 0.000001);
    }
    @Test public void sprintThresholdIsStrict() { assertFalse(AquaticMotionController.shouldSprintSwim(5.5, 3.0)); assertTrue(AquaticMotionController.shouldSprintSwim(5.5001, 3.0)); }
    @Test public void nearFarSpeedCapsUseApprovedConvention() {
        assertEquals(0.06, AquaticMotionController.horizontalSpeedLimit(4.5, 3.0), 0.0);
        assertEquals(0.09, AquaticMotionController.horizontalSpeedLimit(4.5001, 3.0), 0.0);
        assertEquals(0.06, AquaticMotionController.horizontalSpeedLimit(0.0, 3.0), 0.0);
    }
    @Test public void horizontalCapPreservesVerticalComponent() {
        Vec3 capped = AquaticMotionController.capHorizontal(new Vec3(1.0, -0.22, 0.0), 0.09);
        assertEquals(0.09, capped.x, 0.000001);
        assertEquals(-0.22, capped.y, 0.000001);
        assertEquals(0.0, capped.z, 0.000001);
        assertEquals(Vec3.ZERO, AquaticMotionController.capHorizontal(Vec3.ZERO, 0.09));
    }
    @Test public void full3DCapScalesTheWholeVector() {
        Vec3 capped = AquaticMotionController.cap3D(new Vec3(0.3, 0.4, 0.0), 0.25);
        assertEquals(0.25, capped.length(), 0.000001);
        assertEquals(0.15, capped.x, 0.000001);
        assertEquals(0.2, capped.y, 0.000001);
        assertEquals(Vec3.ZERO, AquaticMotionController.cap3D(Vec3.ZERO, 0.25));
    }
    @Test public void sprintSwimCapIncludesVerticalAndRetainedVelocity() {
        Vec3 velocity = AquaticMotionController.steeringVelocity(
                new Vec3(1.0, 0.0, 0.4), new Vec3(1.0, 0.0, 0.0), 0.16, 0.06, true);
        assertEquals(0.18, velocity.length(), 0.000001);
        assertTrue(velocity.horizontalDistance() <= 0.18);
    }
    @Test public void magmaLockVelocityIsAlwaysDownward() {
        assertEquals(-0.06, AquaticMotionController.magmaLockVelocity(0.2).y, 0.0); assertEquals(-0.06, AquaticMotionController.magmaLockVelocity(0.0).y, 0.0); assertEquals(-0.06, AquaticMotionController.magmaLockVelocity(-0.2).y, 0.0);
        Vec3 locked = AquaticMotionController.magmaLockVelocity(0.2);
        assertEquals(locked, AquaticMotionController.capHorizontal(locked, 0.06));
        assertEquals(-0.06, AquaticMotionController.upwardAscentCap(locked.y), 0.0);
        assertEquals(locked, AquaticMotionController.cap3D(locked, 0.18));
    }
    @Test public void surfaceBobbingUsesDepthAndInclusiveSixBlockRange() {
        assertTrue(AquaticMotionController.shouldSurfaceBob(true, true, 1.99, 6.0)); assertTrue(AquaticMotionController.shouldSurfaceBob(true, true, 0.0, 6.0)); assertEquals(AquaticMotionController.TARGET_SURFACE, AquaticMotionController.targetState(true, false)); assertEquals(AquaticMotionController.TARGET_UNDERWATER, AquaticMotionController.targetState(true, true));
        assertEquals(AquaticMotionController.TARGET_SURFACE, AquaticMotionController.targetStateWithHysteresis(AquaticMotionController.TARGET_SURFACE, AquaticMotionController.TARGET_DRY, 1, 64.0, 64.5)); assertEquals(AquaticMotionController.TARGET_DRY, AquaticMotionController.targetStateWithHysteresis(AquaticMotionController.TARGET_SURFACE, AquaticMotionController.TARGET_DRY, 3, 64.0, 64.5)); assertEquals(AquaticMotionController.TARGET_DRY, AquaticMotionController.targetStateWithHysteresis(AquaticMotionController.TARGET_SURFACE, AquaticMotionController.TARGET_DRY, 1, 64.0, 64.56));
        assertEquals(AquaticMotionController.TARGET_SURFACE, AquaticMotionController.targetStateWithHysteresis(AquaticMotionController.TARGET_SURFACE, AquaticMotionController.TARGET_UNDERWATER, 1, 64.0, 64.5)); assertEquals(AquaticMotionController.TARGET_UNDERWATER, AquaticMotionController.targetStateWithHysteresis(AquaticMotionController.TARGET_SURFACE, AquaticMotionController.TARGET_UNDERWATER, 3, 64.0, 64.5));
        assertEquals(AquaticMotionController.TARGET_SURFACE, AquaticMotionController.targetStateWithDryHysteresis(AquaticMotionController.TARGET_SURFACE, AquaticMotionController.TARGET_DRY, 9, 64.0, 65.0)); assertEquals(AquaticMotionController.TARGET_DRY, AquaticMotionController.targetStateWithDryHysteresis(AquaticMotionController.TARGET_SURFACE, AquaticMotionController.TARGET_DRY, 10, 64.0, 65.0)); assertTrue(AquaticMotionController.targetInWaterWithHysteresis(true, false, 9)); assertFalse(AquaticMotionController.targetInWaterWithHysteresis(true, false, 10)); assertTrue(AquaticMotionController.targetInWaterWithHysteresis(true, true, 10)); assertFalse(AquaticMotionController.shouldSurfaceBob(true, true, 2.0, 1.0)); assertFalse(AquaticMotionController.shouldSurfaceBob(true, true, Double.NaN, 1.0)); assertFalse(AquaticMotionController.shouldSurfaceBob(true, true, -0.01, 1.0));
        assertFalse(AquaticMotionController.shouldSurfaceBob(true, true, 1.0, 6.0001)); assertTrue(AquaticMotionController.shouldSurfaceBob(false, true, 1.0, 1.0)); assertFalse(AquaticMotionController.shouldSurfaceBob(true, false, 1.0, 1.0));
        assertTrue(AquaticMotionController.shouldSurfaceBob(false, true, false, true, 1.99, 6.0)); assertTrue(AquaticMotionController.shouldSurfaceBob(false, false, true, true, 0.0, 6.0));
        assertTrue(AquaticMotionController.shouldSurfaceBob(false, false, false, true, 1.0, 1.0)); assertFalse(AquaticMotionController.shouldSurfaceBob(false, true, false, true, 2.0, 1.0)); assertFalse(AquaticMotionController.shouldSurfaceBob(false, true, false, false, 1.0, 1.0)); assertFalse(AquaticMotionController.shouldSurfaceBob(false, true, false, true, 1.0, 6.0001));
        assertTrue(AquaticMotionController.shouldReleaseMagma(true, null)); assertFalse(AquaticMotionController.shouldReleaseMagma(false, null));
        assertFalse(AquaticMotionController.shouldReleaseMagma(true, new AquaticHazardAndAir.EmergencyIntent(AquaticHazardAndAir.Kind.MAGMA_COOP, null, false, true, false)));
        assertTrue(AquaticMotionController.isMagmaIntent(AquaticHazardAndAir.Kind.MAGMA_OXYGEN)); assertTrue(AquaticMotionController.isMagmaIntent(AquaticHazardAndAir.Kind.MAGMA_COOP)); assertFalse(AquaticMotionController.isMagmaIntent(AquaticHazardAndAir.Kind.HAZARD));
    }
    @Test public void magmaLockUsesHorizontalCenterAndPreservesHeight() {
        BlockPos stand = new BlockPos(0, 65, 0); Vec3 position = new Vec3(0.6, 64.0, 0.3);
        Vec3 lock = AquaticMotionController.magmaLockPosition(position, stand); assertEquals(0.5, lock.x, 0.0); assertEquals(64.0, lock.y, 0.0); assertEquals(0.5, lock.z, 0.0);
        assertTrue(AquaticMotionController.isMagmaHorizontalLock(position, stand)); assertFalse(AquaticMotionController.shouldLockMagma(position, stand));
        assertTrue(AquaticMotionController.shouldLockMagma(new Vec3(0.5, 65.0, 0.5), stand));
        assertTrue(AquaticMotionController.isMagmaHorizontalLock(lock.add(0.55, 0.0, 0.0), stand));
        assertFalse(AquaticMotionController.isMagmaHorizontalLock(lock.add(0.5501, 0.0, 0.0), stand));
        Vec3 velocity = AquaticMotionController.magmaLockVelocity(-0.08);
        assertEquals(0.0, velocity.x, 0.0); assertEquals(-0.06, velocity.y, 0.0); assertEquals(0.0, velocity.z, 0.0);
        Vec3 arrival = stand.getBottomCenter();
        assertEquals(arrival, AquaticMotionController.magmaDestination(stand));
        assertTrue(AquaticMotionController.atMagmaDestination(arrival, stand));
        assertTrue(AquaticMotionController.atMagmaDestination(arrival.add(0.4, 0.3, 0.0), stand));
        assertFalse(AquaticMotionController.atMagmaDestination(arrival.add(0.56, 0.0, 0.0), stand));
        assertFalse(AquaticMotionController.atMagmaDestination(arrival.add(0.0, 0.5501, 0.0), stand));
        assertFalse(AquaticMotionController.atMagmaDestination(arrival.add(0.0, -1.0, 0.0), stand));
        assertTrue(AquaticMotionController.shouldRefillMagmaAir(AquaticHazardAndAir.Kind.MAGMA_OXYGEN, arrival, stand)); assertEquals(0, AquaticMotionController.refillMagmaAir(-2, 300)); assertEquals(8, AquaticMotionController.refillMagmaAir(6, 300)); assertEquals(300, AquaticMotionController.refillMagmaAir(298, 300));
        assertFalse(AquaticMotionController.shouldRefillMagmaAir(AquaticHazardAndAir.Kind.MAGMA_COOP, arrival, stand)); assertEquals(300, AquaticMotionController.refillMagmaAir(299, 300)); assertEquals(300, AquaticMotionController.refillMagmaAir(300, 300));
        assertTrue(AquaticMotionController.shouldApproachMagmaOxygen(AquaticHazardAndAir.Kind.MAGMA_OXYGEN, false)); assertFalse(AquaticMotionController.shouldApproachMagmaOxygen(AquaticHazardAndAir.Kind.MAGMA_OXYGEN, true));
        assertFalse(AquaticMotionController.shouldApproachMagmaOxygen(AquaticHazardAndAir.Kind.MAGMA_COOP, false));
    }
    @Test public void bobbingVelocityPreservesUnclampedJumpAscent() {
        assertEquals(new Vec3(0.1, 0.42, 0.2), AquaticMotionController.bobbingVelocity(new Vec3(0.1, -0.02, 0.2), 0.42));
    }
    @Test public void surfaceClampAndShoreHopAreExplicit() {
        assertEquals(0.02, AquaticMotionController.clampSurfaceVy(0.2), 0.000001);
        assertEquals(-0.02, AquaticMotionController.clampSurfaceVy(-0.2), 0.000001);
        assertEquals(0.01, AquaticMotionController.clampSurfaceVy(0.01), 0.000001);
        Vec3 hop = AquaticMotionController.shoreHopVelocity(new Vec3(0.1, 0.1, 0.2));
        assertEquals(0.1, hop.x, 0.000001);
        assertEquals(0.42, hop.y, 0.000001);
        assertEquals(0.2, hop.z, 0.000001);
        assertEquals(0.42, AquaticMotionController.shoreHopVelocity(new Vec3(0.0, 0.5, 0.0)).y, 0.000001);
        Vec3 carried = AquaticMotionController.shoreHopVelocity(new Vec3(0.01, 0.1, 0.0), new Vec3(1.0, 0.0, 0.0));
        assertEquals(0.16, carried.horizontalDistance(), 0.000001); assertEquals(0.16, carried.x, 0.000001); assertEquals(0.42, carried.y, 0.000001);
        Vec3 redirected = AquaticMotionController.shoreHopVelocity(new Vec3(-0.2, 0.1, 0.0), new Vec3(1.0, 0.0, 0.0));
        assertTrue(redirected.x >= 0.16); assertEquals(0.42, redirected.y, 0.000001);
        assertTrue(AquaticMotionController.isReplaceableShorePlant(Blocks.SHORT_GRASS.defaultBlockState()));
        assertTrue(AquaticMotionController.isReplaceableShorePlant(Blocks.TALL_GRASS.defaultBlockState()));
        assertFalse(AquaticMotionController.isReplaceableShorePlant(Blocks.STONE.defaultBlockState()));
    }
    @Test public void shoreHopDoesNotStackWithJumpOrRisingVelocity() {
        assertTrue(AquaticMotionController.shouldShoreHop(new Vec3(0.0, 0.15, 0.0), true));
        assertFalse(AquaticMotionController.shouldShoreHop(new Vec3(0.0, 0.1501, 0.0), true));
        assertFalse(AquaticMotionController.shouldShoreHop(new Vec3(0.0, 0.0, 0.0), false));
        assertEquals(0.42, AquaticMotionController.capShoreExitVelocity(new Vec3(0.0, 0.8, 0.0)).y, 0.000001);
        assertEquals(-0.2, AquaticMotionController.capShoreExitVelocity(new Vec3(0.0, -0.2, 0.0)).y, 0.000001);
        assertEquals(Vec3.ZERO, AquaticMotionController.capShoreExitVelocity(null));
    }
    @Test public void underwaterVerticalSpeedIsProportionalAndClamped() {
        assertEquals(0.07, AquaticMotionController.underwaterVerticalSpeed(0.5), 0.000001);
        assertEquals(0.14, AquaticMotionController.underwaterVerticalSpeed(1.0), 0.000001);
        assertEquals(-0.14, AquaticMotionController.underwaterVerticalSpeed(-1.0), 0.000001);
        assertEquals(0.16, AquaticMotionController.underwaterVerticalSpeed(10.0), 0.000001);
        assertEquals(-0.16, AquaticMotionController.underwaterVerticalSpeed(-10.0), 0.000001);
        assertEquals(0.0, AquaticMotionController.underwaterVerticalSpeed(Double.NaN), 0.0);
    }
    @Test public void steeringVelocityUsesNormalized3DDirectionAndDampsLateralDrift() {
        Vec3 normalized = AquaticMotionController.steeringVelocity(Vec3.ZERO,
                new Vec3(0.5, 2.0, 0.0), 0.0, 0.6, false);
        assertEquals(0.6 * 0.5 / Math.sqrt(4.25), normalized.x, 0.000001);
        assertEquals(0.0, normalized.z, 0.000001);
        Vec3 damped = AquaticMotionController.steeringVelocity(new Vec3(0.0, 0.0, 0.2),
                new Vec3(1.0, 0.0, 0.0), 0.0, 0.06, false);
        assertTrue(damped.x > 0.0);
        assertTrue(damped.z > 0.0 && damped.z < 0.2);
        assertEquals(0.06, damped.horizontalDistance(), 0.000001);
        assertEquals(Vec3.ZERO, AquaticMotionController.steeringVelocity(
                new Vec3(0.2, 0.0, 0.1), Vec3.ZERO, 0.0, 0.06, false));
    }
    @Test public void underwaterMotionContinuesDuringAscentButDryTargetUsesSurface() {
        assertTrue(AquaticMotionController.isUnderwaterMotion(true, false, false));
        assertTrue(AquaticMotionController.isUnderwaterMotion(false, true, false));
        assertFalse(AquaticMotionController.isUnderwaterMotion(false, true, true));
        assertFalse(AquaticMotionController.isUnderwaterMotion(false, false, false));
    }
    @Test public void surfaceRecognitionRequiresWaterAtFeetAndNoWaterAbove() {
        assertTrue(AquaticMotionController.isSurfaceTarget(true, false)); assertFalse(AquaticMotionController.isSurfaceTarget(true, true)); assertFalse(AquaticMotionController.isSurfaceTarget(false, false)); BlockPos feet = new BlockPos(0, 64, 0);
        FakeAccess belowWater = new FakeAccess(); belowWater.water.add(new BlockPos(0, 63, 0)); assertTrue(AquaticMotionController.hasTargetWater(belowWater, feet, 64.2, false, false)); FakeAccess feetWater = new FakeAccess(); feetWater.water.add(feet); assertTrue(AquaticMotionController.hasTargetWater(feetWater, feet, 64.8, false, false)); assertFalse(AquaticMotionController.hasTargetWater(new FakeAccess(), feet, 64.2, false, false)); FakeAccess access = new FakeAccess(); access.water.add(feet); access.solid.add(feet.below()); assertTrue(AquaticMotionController.canHorizontalSwim(access, feet)); access.solid.add(feet.east()); assertFalse(AquaticMotionController.canHorizontalSwim(access, feet));
        FakeAccess stairWall = new FakeAccess(); stairWall.water.add(feet); stairWall.solid.add(feet.below()); stairWall.stairs.add(feet.east().above()); assertFalse(AquaticMotionController.canHorizontalSwim(stairWall, feet)); FakeAccess ceiling = new FakeAccess(); ceiling.water.add(feet); ceiling.solid.add(feet.below()); ceiling.blocked.add(feet.above()); assertFalse(AquaticMotionController.canHorizontalSwim(ceiling, feet));
        assertTrue(AquaticMotionController.isTopWater(access, feet));
        access.water.add(feet.above());
        assertFalse(AquaticMotionController.isTopWater(access, feet)); BlockPos bank = feet.east(); FakeAccess shore = new FakeAccess(); shore.water.add(feet); shore.solid.add(feet.below()); shore.solid.add(bank.below()); shore.plants.add(bank); shore.blocked.add(bank);
        assertTrue(AquaticMotionController.isVegetatedShoreExit(shore, feet, bank)); shore.plants.clear(); assertFalse(AquaticMotionController.isVegetatedShoreExit(shore, feet, bank));
    }
    @Test public void narrowDetectionRequiresWaterAndCorridorGeometry() {
        BlockPos feet = new BlockPos(0, 64, 0);
        FakeAccess corridor = new FakeAccess();
        corridor.water.add(feet); corridor.solid.add(feet.north()); corridor.solid.add(feet.south());
        assertTrue(AquaticMotionController.isNarrow(corridor, feet));
        FakeAccess side = new FakeAccess(); side.water.add(feet); side.solid.add(feet.north());
        assertTrue(AquaticMotionController.isNarrow(side, feet));
        FakeAccess open = new FakeAccess(); open.water.add(feet);
        assertFalse(AquaticMotionController.isNarrow(open, feet));
        FakeAccess ceiling = new FakeAccess(); ceiling.water.add(feet); ceiling.blocked.add(feet.above());
        assertTrue(AquaticMotionController.isNarrow(ceiling, feet));
        FakeAccess dry = new FakeAccess(); dry.blocked.add(feet.above());
        assertFalse(AquaticMotionController.isNarrow(dry, feet));
    }
    @Test public void centerPullIsSmoothAndDoesNotStopAtVoxelCenter() {
        Vec3 velocity = new Vec3(0.06, 0.16, -0.02), position = new Vec3(0.2, 64.2, 0.8);
        Vec3 pulled = AquaticMotionController.centerPull(velocity, new Vec3(0.5, 64.5, 0.5), position);
        assertEquals(0.105, pulled.x, 0.000001);
        assertEquals(0.16, pulled.y, 0.000001);
        assertEquals(-0.065, pulled.z, 0.000001);
        Vec3 centered = AquaticMotionController.centerPull(velocity, position, position);
        assertEquals(velocity.x, centered.x, 0.0); assertEquals(velocity.y, centered.y, 0.0); assertEquals(velocity.z, centered.z, 0.0);
    }
    @Test public void centerPullAndTunnelHandoffCoverOpenWaterAndDryTunnels() {
        BlockPos feet = new BlockPos(0, 64, 0);
        FakeAccess open = new FakeAccess(); open.water.add(feet);
        assertTrue(AquaticMotionController.shouldCenterPull(open, feet));
        assertFalse(AquaticMotionController.shouldCenterPull(open, feet.below()));
        assertFalse(AquaticMotionController.isTunnelHandoff(open, feet));
        FakeAccess dryTunnel = new FakeAccess(); dryTunnel.blocked.add(feet.above()); dryTunnel.solid.add(feet.below());
        assertTrue(AquaticMotionController.isTunnelHandoff(dryTunnel, feet));
        FakeAccess wetTunnel = new FakeAccess(); wetTunnel.water.add(feet); wetTunnel.blocked.add(feet.above());
        assertTrue(AquaticMotionController.isTunnelHandoff(wetTunnel, feet));
    }
    @Test public void facingHelpersUseBoundedSmoothRotation() {
        assertEquals(12.0F, AquaticMotionController.smoothYaw(0.0F, 90.0F, 12.0F), 0.0F);
        assertEquals(-12.0F, AquaticMotionController.smoothYaw(0.0F, -90.0F, 12.0F), 0.0F);
        assertEquals(-179.0F, AquaticMotionController.smoothYaw(179.0F, -179.0F, 12.0F), 0.0F);
        assertEquals(6.0F, AquaticMotionController.smoothPitch(0.0F, 90.0F), 0.0F);
        assertEquals(45.0F, AquaticMotionController.clampPitch(90.0F), 0.0F);
        assertEquals(-45.0F, AquaticMotionController.clampPitch(-90.0F), 0.0F);
        assertEquals(37.0F, AquaticMotionController.targetYaw(37.0F, null), 0.0F); assertEquals(37.0F, AquaticMotionController.targetYaw(37.0F, Vec3.ZERO), 0.0F); assertEquals(37.0F, AquaticMotionController.targetYaw(37.0F, new Vec3(0.0, 1.0, 0.0)), 0.0F);
        assertEquals(49.0F, AquaticMotionController.targetYaw(37.0F, new Vec3(-1.0, 0.0, 0.0)), 0.0F);
    }
    @Test public void verticalColumnFreezesYawAndKeepsVerticalSteering() {
        Vec3 up = new Vec3(0.2, 1.0, -0.1);
        assertTrue(AquaticMotionController.isVerticalColumn(up)); assertEquals(37.0F, AquaticMotionController.targetYaw(37.0F, up), 0.0F);
        assertEquals(0.16, AquaticMotionController.verticalColumnSpeed(up), 0.000001); assertEquals(-0.16, AquaticMotionController.verticalColumnSpeed(new Vec3(0.2, -1.0, -0.1)), 0.000001);
        assertFalse(AquaticMotionController.isVerticalColumn(new Vec3(0.36, 1.0, 0.0)));
        Vec3 velocity = AquaticMotionController.steeringVelocity(Vec3.ZERO, up, 0.16, 0.06, false);
        assertEquals(0.0, velocity.x, 0.0); assertEquals(0.0, velocity.z, 0.0);
        assertEquals(0.16, velocity.y, 0.000001);
    }
    @Test public void openingVelocityAndSupportedShoreExitDistanceAreValidated() {
        Vec3 rising = new Vec3(0.1, 0.16, 0.2);
        assertEquals(new Vec3(0.1, 0.0, 0.2), AquaticMotionController.clampOpeningVelocity(64.13, 64.0, rising)); assertEquals(rising, AquaticMotionController.clampOpeningVelocity(64.12, 64.0, rising));
        assertEquals(new Vec3(0.1, -0.1, 0.2), AquaticMotionController.clampOpeningVelocity(64.13, 64.0, new Vec3(0.1, -0.1, 0.2)));
        assertTrue(AquaticMotionController.shouldArmDryCaveShore(true, false, true, 2.5, true));
        assertTrue(AquaticMotionController.shouldArmDryCaveShore(true, false, true, 2.5001, true)); assertTrue(AquaticMotionController.shouldArmDryCaveShore(true, false, true, 3.5001, true)); assertTrue(AquaticMotionController.shouldArmDryCaveShore(true, false, true, 4.0, true));
        assertFalse(AquaticMotionController.shouldArmDryCaveShore(true, false, true, 4.0, false)); assertFalse(AquaticMotionController.shouldArmDryCaveShore(true, false, true, Double.NaN, true)); assertFalse(AquaticMotionController.shouldArmDryCaveShore(true, false, true, Double.POSITIVE_INFINITY, true));
        assertFalse(AquaticMotionController.shouldArmDryCaveShore(true, true, true, 1.0, true)); assertFalse(AquaticMotionController.shouldArmDryCaveShore(true, false, true, -0.01, true));
    }
    @Test public void shoreLatchCanBeArmedAndReset() {
        AquaticMotionController controller = new AquaticMotionController();
        assertFalse(controller.isShoreExitActive());
        controller.armShoreExit();
        assertTrue(controller.isShoreExitActive());
        controller.reset();
        assertFalse(controller.isShoreExitActive());
    }
    @Test public void shoreReleaseRequiresDryGroundOrTargetCancellation() {
        assertTrue(AquaticMotionController.shouldClearShore(false, true, false, false, false));
        assertFalse(AquaticMotionController.shouldClearShore(true, true, false, false, false));
        assertFalse(AquaticMotionController.shouldClearShore(false, true, false, false, true));
        assertFalse(AquaticMotionController.shouldClearShore(false, false, false, false, false));
        assertTrue(AquaticMotionController.shouldClearShore(true, false, true, false, true));
        assertTrue(AquaticMotionController.shouldClearShore(true, false, false, true, true));
    }
    private static final class FakeAccess implements AquaticContext.Access {
        private final Set<BlockPos> water = new HashSet<>(), solid = new HashSet<>(), blocked = new HashSet<>(), plants = new HashSet<>(), stairs = new HashSet<>();
        @Override public boolean waterAt(BlockPos pos) { return water.contains(pos); }
        @Override public boolean solidAt(BlockPos pos) { return solid.contains(pos) || stairs.contains(pos); }
        @Override public boolean clearAt(BlockPos pos) { return !blocked.contains(pos); }
        @Override public BlockState stateAt(BlockPos pos) { return stairs.contains(pos) ? Blocks.OAK_STAIRS.defaultBlockState() : plants.contains(pos) ? Blocks.SHORT_GRASS.defaultBlockState() : solid.contains(pos) || blocked.contains(pos) ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(); }
    }
}
