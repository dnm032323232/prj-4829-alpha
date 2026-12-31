package com.povrax.aicompanion.navigation.aquatic;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/** Server-side oxygen, Water Breathing and thermal/bubble emergency policy. */
public final class AquaticHazardAndAir {
    public static final int AIR_SURFACE_TRIGGER = 45;
    public static final double CONTROLLER_APPROACH_DISTANCE = 1.5;
    private final AquaticContext context;
    private boolean airSurfacing, waterBreathingSurfacing, magmaRefill;
    private BlockPos airTarget;

    public AquaticHazardAndAir() { this(null); }
    public AquaticHazardAndAir(AquaticContext context) { this.context = context; }
    private AquaticContext context(CompanionPlayer self) { return context != null ? context : new AquaticContext(self); }
    public boolean isAirSurfacing() { return airSurfacing; }
    public boolean isWaterBreathingSurfacing() { return waterBreathingSurfacing; }
    public boolean isMagmaRefill() { return magmaRefill; }
    public void reset() { clearAir(); }
    public EmergencyIntent tick(CompanionPlayer self) { return tick(self, null, self.position()); }

    /** Returns an intent for the motion controller; this class never writes entity inputs. */
    public EmergencyIntent tick(CompanionPlayer self, ServerPlayer target, Vec3 targetPos) {
        AquaticContext.Access access = context(self).access();
        AquaticEmergencyPolicy.CoopTarget coop = AquaticEmergencyPolicy.cooperativeTarget(self, target, access);
        EmergencyIntent hazard = hazard(self, target, targetPos, access, coop == null ? null : coop.magma());
        boolean atMagmaDestination = magmaRefill && airTarget != null
                && (self.blockPosition().equals(airTarget) || self.position().distanceToSqr(airTarget.getBottomCenter()) <= 0.1225);
        if (hazard != null && !atMagmaDestination) return hazard;
        if (!self.isInWater() && !self.isEyeInFluid(FluidTags.WATER)) {
            clearAir();
            return coop == null ? null : new EmergencyIntent(Kind.MAGMA_COOP, coop.stand(), false, true, false);
        }
        int air = self.getAirSupply(), maxAir = self.getMaxAirSupply();
        if (airSurfacing || waterBreathingSurfacing || magmaRefill) {
            if (shouldStopAir(self, access, air, maxAir)) clearAir();
            else return airIntent(self, target, access);
        }
        if (!airSurfacing && !waterBreathingSurfacing && !magmaRefill) {
            if (shouldStartAirSurface(air) && self.isInWater()) {
                airSurfacing = true; waterBreathingSurfacing = false; magmaRefill = false;
                return airIntent(self, target, access);
            }
            if (waterBreathingDemand(self, access)) {
                airSurfacing = true; waterBreathingSurfacing = true; magmaRefill = false;
                return airIntent(self, target, access);
            }
        }
        if (coop != null) return new EmergencyIntent(Kind.MAGMA_COOP, coop.stand(), false, true, false);
        return null;
    }

    private boolean shouldStopAir(CompanionPlayer self, AquaticContext.Access access, int air, int maxAir) {
        if (magmaRefill) return air >= maxAir;
        if (waterBreathingSurfacing && !shouldStartAirSurface(air)) return waterBreathingRecovered(self, access);
        return air >= maxAir;
    }

    private EmergencyIntent airIntent(CompanionPlayer self, ServerPlayer target, AquaticContext.Access access) {
        if (magmaRefill && !validMagmaTarget(self, access)) { magmaRefill = false; airTarget = null; }
        if (magmaRefill) return magmaIntent(airTarget);
        double selfDepth = AquaticEmergencyPolicy.depth(self, access);
        double targetDepth = target == null ? Double.NaN : AquaticEmergencyPolicy.depth(target, access);
        if (!AquaticEmergencyPolicy.surfaceRefillAllowed(selfDepth, targetDepth)) {
            BlockPos magma = AquaticAStarPathfinder.findMagmaOxygen(access, self.getEyePosition());
            if (magma != null) { magmaRefill = true; airTarget = magma.above(); return magmaIntent(airTarget); }
            airTarget = null;
            return holdAir();
        }
        BlockPos eye = BlockPos.containing(self.getX(), self.getEyeY(), self.getZ());
        BlockPos surface = AquaticAStarPathfinder.findAirEscape(access, eye,
                pos -> AquaticEmergencyPolicy.surfaceRefillAllowed(self, target, access, pos));
        BlockPos magma = AquaticAStarPathfinder.findMagmaOxygen(access, self.getEyePosition());
        magmaRefill = useMagmaOxygen(self.position(), surface, magma);
        airTarget = magmaRefill ? magma.above() : surface;
        if (airTarget == null) return holdAir();
        return magmaRefill ? magmaIntent(airTarget) : new EmergencyIntent(Kind.AIR, airTarget, false, false, true);
    }
    private EmergencyIntent magmaIntent(BlockPos stand) {
        return new EmergencyIntent(Kind.MAGMA_OXYGEN, stand, false, true, false);
    }
    private EmergencyIntent holdAir() { return new EmergencyIntent(Kind.AIR, null, false, true, true); }
    private boolean validMagmaTarget(CompanionPlayer self, AquaticContext.Access access) {
        return airTarget != null && AquaticAStarPathfinder.isNode(access, airTarget)
                && AquaticAStarPathfinder.isMagmaOxygen(access, airTarget.below());
    }
    /** Chooses the closer refill destination; an equal distance keeps the open surface. */
    public static boolean useMagmaOxygen(Vec3 origin, BlockPos surface, BlockPos magma) {
        if (magma == null) return false;
        if (surface == null) return true;
        return origin.distanceToSqr(magma.above().getBottomCenter()) < origin.distanceToSqr(surface.getCenter());
    }
    private static boolean waterBreathingDemand(CompanionPlayer self, AquaticContext.Access access) {
        if (!self.isEyeInFluid(FluidTags.WATER) || !self.hasEffect(MobEffects.WATER_BREATHING)) return false;
        MobEffectInstance effect = self.getEffect(MobEffects.WATER_BREATHING);
        return effect != null && shouldSurfaceForWaterBreathing(effect.getDuration(), AquaticEmergencyPolicy.depth(self, access));
    }
    private static boolean waterBreathingRecovered(CompanionPlayer self, AquaticContext.Access access) {
        if (!self.hasEffect(MobEffects.WATER_BREATHING)) return true;
        MobEffectInstance effect = self.getEffect(MobEffects.WATER_BREATHING);
        if (effect == null) return true;
        double depth = AquaticEmergencyPolicy.depth(self, access);
        return Double.isFinite(depth) && depth >= 0.0 && shouldResumeWaterBreathing(true, effect.getDuration(), depth);
    }
    private void clearAir() { airSurfacing = false; waterBreathingSurfacing = false; magmaRefill = false; airTarget = null; }

    private static EmergencyIntent hazard(CompanionPlayer self, ServerPlayer target, Vec3 targetPos,
                                          AquaticContext.Access access, BlockPos cooperativeMagma) {
        BlockPos feet = self.blockPosition();
        BlockPos hazard = nearbyHazard(access, feet, cooperativeMagma);
        Vec3 destination = targetPos != null ? targetPos : target == null ? null : target.position();
        if (hazard == null && target != null && destination != null && self.position().distanceTo(destination) <= CONTROLLER_APPROACH_DISTANCE)
            hazard = nearbyHazard(access, target.blockPosition(), cooperativeMagma);
        boolean hazardAtFeet = isHazard(access, feet) && !feet.equals(cooperativeMagma);
        boolean hazardBelow = isHazard(access, feet.below()) && !feet.below().equals(cooperativeMagma);
        double heightAboveHazard = self.getY() - (feet.below().getY() + 1.0);
        boolean underfoot = isUnderfoot(hazardAtFeet, hazardBelow, heightAboveHazard);
        if (hazard == null && !underfoot) return null;
        double distance = hazard == null ? 0.0 : self.position().distanceTo(hazard.getBottomCenter());
        if (!withinApproach(distance, underfoot)) return null;
        boolean swimmingPose = self.hasPose(Pose.SWIMMING);
        boolean thermalUnderfoot = AquaticContext.isMagmaHazard(access, feet) && !feet.equals(cooperativeMagma)
                || AquaticContext.isMagmaHazard(access, feet.below()) && !feet.below().equals(cooperativeMagma);
        boolean swimming = swimmingPose && !thermalUnderfoot;
        boolean crouch = !swimmingPose && (underfoot || shouldCrouchForMagma(self.isInWater(), distance));
        BlockPos origin = hazard == null ? feet : hazard;
        BlockPos escape = escapeDestination(self.position(), origin, pos -> safeWater(access, pos));
        return new EmergencyIntent(Kind.HAZARD, escape, crouch, true, swimming);
    }
    private static BlockPos nearbyHazard(AquaticContext.Access access, BlockPos center, BlockPos excluded) {
        BlockPos best = null;
        double bestDistance = CONTROLLER_APPROACH_DISTANCE * CONTROLLER_APPROACH_DISTANCE;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
            if (!isHazard(access, pos) || pos.equals(excluded)) continue;
            double distance = center.getCenter().distanceToSqr(pos.getCenter());
            if (distance <= bestDistance && (best == null || distance < bestDistance)) { best = pos.immutable(); bestDistance = distance; }
        }
        return best;
    }
    private static boolean isHazard(AquaticContext.Access access, BlockPos pos) {
        return AquaticContext.isMagmaHazard(access, pos) || AquaticContext.isDownwardBubble(access, pos);
    }
    private static boolean safeWater(AquaticContext.Access access, BlockPos pos) {
        return access.isLoaded(pos.above()) && access.isLoaded(pos.below()) && AquaticContext.isSwimmable(access, pos)
                && access.clearAt(pos.above()) && isSafeEscapeWater(true, true,
                AquaticContext.isDownwardBubble(access, pos) || AquaticContext.isDownwardBubble(access, pos.below()),
                AquaticContext.isMagmaHazard(access, pos) || AquaticContext.isMagmaHazard(access, pos.below()));
    }
    /** Nearest safe horizontal candidate around the hazard's upper water column. */
    public static BlockPos escapeDestination(Vec3 origin, BlockPos hazard, Predicate<BlockPos> safe) {
        BlockPos nearest = null;
        double best = Double.MAX_VALUE;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos candidate = hazard.above().relative(direction);
            if (!safe.test(candidate)) continue;
            double distance = origin.distanceToSqr(candidate.getCenter());
            if (distance < best) { best = distance; nearest = candidate.immutable(); }
        }
        return nearest;
    }

    public static boolean surfaceRefillAllowed(double selfDepth, double targetDepth) {
        return AquaticEmergencyPolicy.surfaceRefillAllowed(selfDepth, targetDepth);
    }
    public static boolean shouldStartAirSurface(int airSupply) { return airSupply <= AIR_SURFACE_TRIGGER; }
    public static boolean shouldResumeAfterAirSurface(int airSupply, int maxAir) { return airSupply >= maxAir; }
    public static boolean shouldHoldAirSurfacing(boolean active, int airSupply, int maxAir) { return active && airSupply < maxAir; }
    public static int requiredTicks(double depth) { return (int) Math.ceil(depth) * 8 + 60; }
    public static boolean shouldSurfaceForWaterBreathing(int remainingDuration, double depth) {
        return Double.isFinite(depth) && depth >= 0.0 && remainingDuration <= requiredTicks(depth);
    }
    public static boolean shouldResumeWaterBreathing(boolean hasEffect, int remainingDuration, double depth) {
        return hasEffect && Double.isFinite(depth) && depth >= 0.0 && remainingDuration > requiredTicks(depth);
    }
    public static boolean withinApproach(double distance, boolean underfoot) {
        return underfoot || Double.isFinite(distance) && distance >= 0.0 && distance <= CONTROLLER_APPROACH_DISTANCE;
    }
    public static boolean shouldCrouchForMagma(boolean inWater, double distance) {
        return inWater && Double.isFinite(distance) && distance >= 0.0 && distance <= CONTROLLER_APPROACH_DISTANCE;
    }
    public static boolean shouldCrouchInWater(boolean swimming, boolean underfoot) { return underfoot && !swimming; }
    public static boolean isUnderfoot(boolean hazardAtFeet, boolean hazardBelow, double heightAboveHazard) {
        return hazardAtFeet || hazardBelow && Double.isFinite(heightAboveHazard) && heightAboveHazard <= 0.0;
    }
    public static boolean shouldHoldShift(boolean hazard, boolean safeWater) { return hazard || !safeWater; }
    public static boolean isSafeEscapeWater(boolean water, boolean clear, boolean downwardBubble, boolean magma) {
        return water && clear && !downwardBubble && !magma;
    }

    public enum Kind { AIR, HAZARD, MAGMA_OXYGEN, MAGMA_COOP }
    public record EmergencyIntent(Kind kind, BlockPos escape, boolean crouch, boolean shift, boolean swimming) {
        public EmergencyIntent(Kind kind, BlockPos escape, boolean crouch, boolean shift) {
            this(kind, escape, crouch, shift, kind == Kind.AIR);
        }
    }
}
