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
        EmergencyIntent hazard = hazard(self, target, targetPos, access);
        boolean atMagmaDestination = magmaRefill && airTarget != null
                && (self.blockPosition().equals(airTarget)
                || self.position().distanceToSqr(airTarget.getBottomCenter()) <= 0.1225);
        if (hazard != null && !atMagmaDestination) return hazard;
        boolean aquatic = self.isInWater() || self.isEyeInFluid(FluidTags.WATER);
        if (!aquatic) { clearAir(); return null; }
        int air = self.getAirSupply(), maxAir = self.getMaxAirSupply();
        if (airSurfacing || waterBreathingSurfacing || magmaRefill) {
            if (shouldResumeAfterAirSurface(air, maxAir)) { clearAir(); return null; }
            return airIntent(self, access);
        }
        if (shouldStartAirSurface(air) && self.isInWater()) {
            airSurfacing = true; waterBreathingSurfacing = false;
            return airIntent(self, access);
        }
        if (waterBreathingDemand(self, access)) {
            airSurfacing = true; waterBreathingSurfacing = true;
            return airIntent(self, access);
        }
        return null;
    }

    private EmergencyIntent airIntent(CompanionPlayer self, AquaticContext.Access access) {
        if (!validAirTarget(access)) {
            BlockPos eye = BlockPos.containing(self.getX(), self.getEyeY(), self.getZ());
            BlockPos surface = AquaticAStarPathfinder.findAirEscape(access, eye);
            BlockPos magma = AquaticAStarPathfinder.findMagmaOxygen(access, eye);
            magmaRefill = useMagmaOxygen(self.position(), surface, magma);
            airTarget = magmaRefill ? magma.above() : surface;
            if (airTarget == null) { clearAir(); return null; }
        }
        return new EmergencyIntent(magmaRefill ? Kind.MAGMA_OXYGEN : Kind.AIR,
                airTarget, false, magmaRefill, !magmaRefill);
    }

    private boolean validAirTarget(AquaticContext.Access access) {
        if (airTarget == null) return false;
        return magmaRefill ? AquaticAStarPathfinder.isNode(access, airTarget)
                && AquaticAStarPathfinder.isMagmaOxygen(access, airTarget.below())
                : AquaticContext.isOpenWaterSurface(access, airTarget);
    }

    /** Chooses the closer refill destination; an equal distance keeps the open surface. */
    public static boolean useMagmaOxygen(Vec3 origin, BlockPos surface, BlockPos magma) {
        if (magma == null) return false;
        if (surface == null) return true;
        double magmaDistance = origin.distanceToSqr(magma.above().getBottomCenter());
        double surfaceDistance = origin.distanceToSqr(surface.getCenter());
        return magmaDistance < surfaceDistance;
    }

    private static boolean waterBreathingDemand(CompanionPlayer self, AquaticContext.Access access) {
        if (!self.isEyeInFluid(FluidTags.WATER) || !self.hasEffect(MobEffects.WATER_BREATHING)) return false;
        MobEffectInstance effect = self.getEffect(MobEffects.WATER_BREATHING);
        return effect != null && shouldSurfaceForWaterBreathing(effect.getDuration(), depth(self, access));
    }

    private static boolean waterBreathingRecovered(CompanionPlayer self, AquaticContext.Access access) {
        if (!self.hasEffect(MobEffects.WATER_BREATHING)) return true;
        MobEffectInstance effect = self.getEffect(MobEffects.WATER_BREATHING);
        if (effect == null) return true;
        double depth = depth(self, access);
        return !Double.isFinite(depth) || depth < 0.0
                || shouldResumeWaterBreathing(true, effect.getDuration(), depth);
    }

    private void clearAir() {
        airSurfacing = false;
        waterBreathingSurfacing = false;
        magmaRefill = false;
        airTarget = null;
    }

    private static EmergencyIntent hazard(CompanionPlayer self, ServerPlayer target, Vec3 targetPos,
                                          AquaticContext.Access access) {
        BlockPos feet = self.blockPosition();
        BlockPos hazard = nearbyHazard(access, feet);
        Vec3 destination = targetPos != null ? targetPos : target == null ? null : target.position();
        if (hazard == null && target != null && destination != null
                && self.position().distanceTo(destination) <= CONTROLLER_APPROACH_DISTANCE) {
            hazard = nearbyHazard(access, target.blockPosition());
        }
        boolean hazardAtFeet = isHazard(access, feet);
        boolean hazardBelow = isHazard(access, feet.below());
        double heightAboveHazard = self.getY() - (feet.below().getY() + 1.0);
        boolean underfoot = isUnderfoot(hazardAtFeet, hazardBelow, heightAboveHazard);
        if (hazard == null && !underfoot) return null;
        double distance = hazard == null ? 0.0 : self.position().distanceTo(hazard.getBottomCenter());
        if (!withinApproach(distance, underfoot)) return null;
        boolean swimmingPose = self.hasPose(Pose.SWIMMING);
        boolean thermalUnderfoot = AquaticContext.isMagmaHazard(access, feet)
                || AquaticContext.isMagmaHazard(access, feet.below());
        boolean swimming = swimmingPose && !thermalUnderfoot;
        boolean crouch = !swimmingPose && (underfoot || shouldCrouchForMagma(self.isInWater(), distance));
        BlockPos origin = hazard == null ? feet : hazard;
        BlockPos escape = escapeDestination(self.position(), origin, pos -> safeWater(access, pos));
        return new EmergencyIntent(Kind.HAZARD, escape, crouch, true, swimming);
    }

    private static BlockPos nearbyHazard(AquaticContext.Access access, BlockPos center) {
        BlockPos best = null;
        double bestDistance = CONTROLLER_APPROACH_DISTANCE * CONTROLLER_APPROACH_DISTANCE;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
            if (!isHazard(access, pos)) continue;
            double distance = center.getCenter().distanceToSqr(pos.getCenter());
            if (distance <= bestDistance && (best == null || distance < bestDistance)) {
                best = pos.immutable();
                bestDistance = distance;
            }
        }
        return best;
    }

    private static boolean isHazard(AquaticContext.Access access, BlockPos pos) {
        return AquaticContext.isMagmaHazard(access, pos) || AquaticContext.isDownwardBubble(access, pos);
    }

    private static boolean safeWater(AquaticContext.Access access, BlockPos pos) {
        return access.isLoaded(pos.above()) && access.isLoaded(pos.below())
                && AquaticContext.isSwimmable(access, pos) && access.clearAt(pos.above())
                && isSafeEscapeWater(true, true,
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
            if (distance < best) {
                best = distance;
                nearest = candidate.immutable();
            }
        }
        return nearest;
    }

    private static double depth(CompanionPlayer self, AquaticContext.Access access) {
        BlockPos start = self.blockPosition();
        for (int y = start.getY(); y < self.serverLevel().getMaxBuildHeight(); y++) {
            BlockPos pos = new BlockPos(start.getX(), y, start.getZ());
            if (AquaticContext.isOpenWaterSurface(access, pos)) return pos.getY() + 1.0 - self.getY();
        }
        return Double.NaN;
    }

    public static boolean shouldStartAirSurface(int airSupply) { return airSupply <= AIR_SURFACE_TRIGGER; }
    public static boolean shouldResumeAfterAirSurface(int airSupply, int maxAir) { return airSupply >= maxAir; }
    public static boolean shouldHoldAirSurfacing(boolean active, int airSupply, int maxAir) {
        return active && airSupply < maxAir;
    }
    public static int requiredTicks(double depth) { return (int) Math.ceil(depth) * 8 + 60; }
    public static boolean shouldSurfaceForWaterBreathing(int remainingDuration, double depth) {
        return Double.isFinite(depth) && depth >= 0.0 && remainingDuration <= requiredTicks(depth);
    }
    public static boolean shouldResumeWaterBreathing(boolean hasEffect, int remainingDuration, double depth) {
        return hasEffect && Double.isFinite(depth) && depth >= 0.0 && remainingDuration > requiredTicks(depth);
    }
    public static boolean withinApproach(double distance, boolean underfoot) {
        return underfoot || Double.isFinite(distance) && distance >= 0.0
                && distance <= CONTROLLER_APPROACH_DISTANCE;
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

    public enum Kind { AIR, HAZARD, MAGMA_OXYGEN }
    public record EmergencyIntent(Kind kind, BlockPos escape, boolean crouch, boolean shift, boolean swimming) {
        public EmergencyIntent(Kind kind, BlockPos escape, boolean crouch, boolean shift) {
            this(kind, escape, crouch, shift, kind == Kind.AIR);
        }
    }
}
