package com.povrax.aicompanion.navigation.aquatic;

import com.povrax.aicompanion.core.CompanionPlayer;
import com.povrax.aicompanion.navigation.aquatic.AquaticHazardAndAir.EmergencyIntent;
import com.povrax.aicompanion.navigation.aquatic.AquaticHazardAndAir.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

/** Single-authority server-side aquatic movement and pose policy. */
public final class AquaticMotionController {
    private static final double ASCENT_CAP = AquaticContext.VERTICAL_SWIM_SPEED;
    private static final double SURFACE_VY = 0.02, SHORE_HOP = 0.42;
    private final AquaticContext context;
    private boolean shoreExitActive;

    public AquaticMotionController() { this(null); }
    public AquaticMotionController(AquaticContext context) { this.context = context; }
    public boolean isShoreExitActive() { return shoreExitActive; }
    public void armShoreExit() { shoreExitActive = true; }
    public void reset() { shoreExitActive = false; }
    private AquaticContext context(CompanionPlayer self) { return context != null ? context : new AquaticContext(self); }

    public boolean tick(CompanionPlayer self, ServerPlayer target, Vec3 targetPos, double followDistance) {
        return tick(self, target, targetPos, followDistance, null);
    }

    /** Emergency intent has priority over the shoreline latch and normal following. */
    public boolean tick(CompanionPlayer self, ServerPlayer target, Vec3 targetPos, double followDistance,
                        EmergencyIntent emergency) {
        if (emergency != null) return emergency(self, emergency, followDistance);
        if (target == null && targetPos == null) {
            shoreExitActive = false;
            clearInputs(self);
            return false;
        }
        if (shoreExitActive && shouldClearShore(self, target)) shoreExitActive = false;
        if (shoreExitActive) return shore(self, target, targetPos);
        if (shouldArmShore(self, target)) {
            shoreExitActive = true;
            return shore(self, target, targetPos);
        }
        return normal(self, target, targetPos, followDistance);
    }

    private boolean normal(CompanionPlayer self, ServerPlayer target, Vec3 targetPos, double followDistance) {
        if (!isAquatic(self)) return false;
        Vec3 destination = targetPos != null ? targetPos : target.position();
        Vec3 direction = destination.subtract(self.position());
        double distance = self.position().distanceTo(destination);
        boolean surface = isDryTarget(self, target) && !self.isUnderWater();
        boolean sprint = shouldSprintSwim(distance, followDistance);
        clearInputs(self);
        self.setSwimming(true);
        self.setPose(Pose.SWIMMING);
        self.setJumping(false);
        double vertical = surface ? clampSurfaceVy(self.getDeltaMovement().y) : divingVerticalSpeed(direction.y);
        writeVelocity(self, direction, vertical, sprint, horizontalSpeedLimit(distance, followDistance), surface);
        return true;
    }

    private boolean shore(CompanionPlayer self, ServerPlayer target, Vec3 targetPos) {
        shoreExitActive = true;
        clearInputs(self);
        self.setSwimming(false);
        self.setPose(Pose.STANDING);
        self.setXRot(0.0F);
        self.setJumping(self.horizontalCollision);
        self.zza = 1.0F;
        Vec3 destination = targetPos != null ? targetPos : target == null ? self.position() : target.position();
        face(self, destination.subtract(self.position()));
        if (self.horizontalCollision) self.setDeltaMovement(shoreHopVelocity(self.getDeltaMovement()));
        return true;
    }

    private boolean emergency(CompanionPlayer self, EmergencyIntent intent, double followDistance) {
        BlockPos escape = intent.escape();
        Vec3 direction = escape == null ? Vec3.ZERO : escape.getCenter().subtract(self.position());
        boolean swimming = intent.kind() == Kind.AIR || intent.swimming();
        clearInputs(self);
        self.setSwimming(swimming);
        self.setPose(swimming ? Pose.SWIMMING : intent.crouch() ? Pose.CROUCHING : Pose.STANDING);
        self.setJumping(false);
        self.setShiftKeyDown(intent.shift());
        double distance = escape == null ? 0.0 : self.position().distanceTo(escape.getCenter());
        double vertical = swimming ? upwardAscentCap(divingVerticalSpeed(direction.y)) : 0.0;
        writeVelocity(self, direction, vertical, false, horizontalSpeedLimit(distance, followDistance), false);
        if (escape == null) self.setDeltaMovement(Vec3.ZERO);
        return true;
    }

    private boolean shouldArmShore(CompanionPlayer self, ServerPlayer target) {
        if (target == null || !target.onGround() || !self.isInWater() || !isDryTarget(self, target)) return false;
        AquaticContext.Access access = context(self).access();
        BlockPos feet = self.blockPosition();
        if (AquaticContext.isSupportedShoreExit(access, feet, target.blockPosition())) return true;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos side = feet.relative(direction);
            if (AquaticContext.isSupportedShoreExit(access, feet, side)
                    || AquaticContext.isSupportedShoreExit(access, feet, side.above())) return true;
        }
        return false;
    }

    private boolean shouldClearShore(CompanionPlayer self, ServerPlayer target) {
        AquaticContext.Access access = context(self).access();
        boolean targetInWater = target != null && (target.isInWater() || target.isUnderWater()
                || access.waterAt(target.blockPosition()) || access.waterAt(target.blockPosition().below()));
        return shouldClearShore(self.isInWater(), self.onGround(), targetInWater, target == null,
                hasShoreWater(access, self.blockPosition()));
    }

    private static boolean hasShoreWater(AquaticContext.Access access, BlockPos feet) {
        return access.waterAt(feet) || access.waterAt(feet.below());
    }

    private boolean isDryTarget(CompanionPlayer self, ServerPlayer target) {
        if (target == null || target.isInWater() || target.isUnderWater()) return false;
        AquaticContext.Access access = context(self).access();
        BlockPos feet = target.blockPosition();
        return !access.waterAt(feet) && !access.waterAt(feet.below());
    }

    private static boolean isAquatic(CompanionPlayer self) {
        return self.isInWater() || self.isEyeInFluid(FluidTags.WATER);
    }

    private static void writeVelocity(CompanionPlayer self, Vec3 direction, double vertical, boolean sprint,
                                      double maxSpeed, boolean surface) {
        boolean horizontal = direction.horizontalDistanceSqr() > 1.0E-6;
        if (horizontal) face(self, direction);
        self.zza = horizontal ? surface || sprint ? 1.0F : 0.55F : 0.0F;
        self.xxa = 0.0F;
        self.yya = 0.0F;
        self.setJumping(false);
        self.setSprinting(sprint && self.hasPose(Pose.SWIMMING));
        Vec3 current = self.getDeltaMovement();
        Vec3 desired = new Vec3(current.x, vertical, current.z);
        if (!sprint) desired = capHorizontal(desired, maxSpeed);
        if (surface) desired = new Vec3(desired.x, clampSurfaceVy(desired.y), desired.z);
        else if (desired.y > 0.0) desired = new Vec3(desired.x, upwardAscentCap(desired.y), desired.z);
        self.setDeltaMovement(desired);
    }

    private static void clearInputs(CompanionPlayer self) {
        self.zza = 0.0F;
        self.xxa = 0.0F;
        self.yya = 0.0F;
        self.setJumping(false);
        self.setSprinting(false);
        self.setShiftKeyDown(false);
    }

    private static void face(CompanionPlayer self, Vec3 direction) {
        if (direction.horizontalDistanceSqr() > 1.0E-6) {
            self.setYRot((float) Math.toDegrees(Math.atan2(-direction.x, direction.z)));
        }
    }

    public static boolean shouldClearShore(boolean inWater, boolean grounded, boolean targetInWater,
                                           boolean targetNull, boolean shoreWater) {
        return targetNull || targetInWater || !inWater && grounded && !shoreWater;
    }

    public static double divingVerticalSpeed(double dy) {
        if (!Double.isFinite(dy)) return 0.0;
        return Math.max(-0.22, Math.min(0.22, dy * 0.12));
    }

    public static double upwardAscentCap(double vy) { return Math.min(vy, ASCENT_CAP); }
    public static boolean shouldSprintSwim(double distance, double followDistance) {
        return distance > followDistance + 2.5;
    }

    /** Near cap is 0.06 through followDistance + 1.5; farther movement uses 0.09. */
    public static double horizontalSpeedLimit(double distance, double followDistance) {
        return distance <= followDistance + 1.5 ? 0.06 : 0.09;
    }

    public static Vec3 capHorizontal(Vec3 velocity, double maxSpeed) {
        double horizontal = velocity.horizontalDistance();
        if (horizontal <= maxSpeed || horizontal < 1.0E-6) return velocity;
        return new Vec3(velocity.x * maxSpeed / horizontal, velocity.y, velocity.z * maxSpeed / horizontal);
    }

    public static Vec3 cap3D(Vec3 velocity, double maxSpeed) {
        double length = velocity.length();
        return length <= maxSpeed || length < 1.0E-6 ? velocity : velocity.scale(maxSpeed / length);
    }

    public static double clampSurfaceVy(double vy) { return Math.max(-SURFACE_VY, Math.min(SURFACE_VY, vy)); }
    public static Vec3 shoreHopVelocity(Vec3 velocity) {
        return new Vec3(velocity.x, Math.max(velocity.y, SHORE_HOP), velocity.z);
    }
}
