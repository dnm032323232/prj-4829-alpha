package com.povrax.aicompanion.navigation.aquatic;
import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import com.povrax.aicompanion.navigation.aquatic.AquaticHazardAndAir.EmergencyIntent;
import com.povrax.aicompanion.navigation.aquatic.AquaticHazardAndAir.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
/** Single-authority server-side aquatic movement and pose policy. */
public final class AquaticMotionController {
    private static final double ASCENT_CAP = AquaticContext.VERTICAL_SWIM_SPEED;
    public static final double MAGMA_APPROACH_DISTANCE = 1.5, MAGMA_CENTER_DISTANCE = 0.55, MAGMA_CENTER_PULL = 0.35;
    public static final double SURFACE_BOB_DISTANCE = 6.0;
    private static final double SURFACE_VY = 0.02, SHORE_HOP = 0.42, LATERAL_DAMPING = 0.2;
    private static final double CENTER_PULL = 0.15;
    private final AquaticContext context;
    private boolean shoreExitActive, emergencyActive;
    public AquaticMotionController() { this(null); }
    public AquaticMotionController(AquaticContext context) { this.context = context; }
    public boolean isShoreExitActive() { return shoreExitActive; }
    public boolean isEmergencyActive() { return emergencyActive; }
    public void armShoreExit() { shoreExitActive = true; }
    public void reset() { shoreExitActive = false; emergencyActive = false; }
    private AquaticContext context(CompanionPlayer self) { return context != null ? context : new AquaticContext(self); }
    public boolean tick(CompanionPlayer self, ServerPlayer target, Vec3 targetPos, double followDistance) { return tick(self, target, targetPos, followDistance, null); }
    /** Emergency intent has priority over the shoreline latch and normal following. */
    public boolean tick(CompanionPlayer self, ServerPlayer target, Vec3 targetPos, double followDistance,
                        EmergencyIntent emergency) { return tick(self, target, targetPos, followDistance, emergency, targetPos); }
    public boolean tick(CompanionPlayer self, ServerPlayer target, Vec3 targetPos, double followDistance,
                        EmergencyIntent emergency, Vec3 movementTarget) {
        if (emergency != null) {
            emergencyActive = true;
            return emergency(self, target, targetPos, emergency, followDistance, movementTarget);
        }
        emergencyActive = false;
        if (target == null && targetPos == null) { shoreExitActive = false; AquaticPoseAndTravel.clearInputs(self); return false; }
        prepareShoreExit(self, target);
        if (shoreExitActive) return shore(self, target, targetPos);
        return normal(self, target, targetPos, movementTarget, followDistance);
    }
    /** Update the latch before proximity or route work; emergency ticks deliberately skip this. */
    public boolean prepareShoreExit(CompanionPlayer self, ServerPlayer target) {
        emergencyActive = false; if (shoreExitActive && shouldClearShore(self, target)) shoreExitActive = false;
        if (!shoreExitActive && shouldArmShore(self, target)) shoreExitActive = true;
        self.getBlackboard().aiShoreExitActive = shoreExitActive; return shoreExitActive;
    }
    private boolean normal(CompanionPlayer self, ServerPlayer target, Vec3 targetPos, Vec3 movementTarget,
                           double followDistance) {
        if (!isAquatic(self)) return false;
        Vec3 destination = targetPos != null ? targetPos : target == null ? self.position() : target.position();
        boolean dry = isDryTarget(self, target), bobbing = !emergencyActive && shouldSurfaceBob(self, target);
        boolean targetUnderwater = target != null && AquaticContext.isTargetUnderwater(self.serverLevel(), target);
        boolean underwater = !bobbing && isUnderwaterMotion(targetUnderwater, self.isUnderWater(), dry);
        Vec3 steering = bobbing ? destination : movementTarget != null ? movementTarget : underwater ? self.position() : destination;
        Vec3 direction = steering.subtract(self.position()); double distance = self.position().distanceTo(destination);
        AquaticPoseAndTravel.clearInputs(self);
        if (bobbing) {
            CompanionBlackboard board = self.getBlackboard(); board.aiSwimming = false; board.aiStandingUnderwater = true; board.aiTunnelSwimming = false;
            self.setSwimming(false); self.setPose(Pose.STANDING);
        } else if (dry) AquaticPoseAndTravel.lockSurfaceSwimming(self);
        else if (underwater) AquaticPoseAndTravel.syncUnderwaterPose(self, target);
        else AquaticPoseAndTravel.updateSurfacePose(self, Math.hypot(destination.x - self.getX(), destination.z - self.getZ()));
        double vertical = bobbing ? AquaticPoseAndTravel.surfaceVerticalSpeed(self, self.getDeltaMovement().y)
                : dry ? AquaticPoseAndTravel.dryTargetVerticalSpeed(self.isUnderWater(), self.getDeltaMovement().y)
                : underwater ? underwaterVerticalSpeed(direction.y) : AquaticPoseAndTravel.surfaceVerticalSpeed(self, self.getDeltaMovement().y);
        boolean surface = !bobbing && dry && !self.isUnderWater(); if (bobbing) {
            if (target != null) face(self, target.getEyePosition().subtract(self.getEyePosition()), false);
        } else face(self, direction, underwater); writeVelocity(self, direction, vertical, !bobbing && shouldSprintSwim(distance, followDistance),
                horizontalSpeedLimit(distance, followDistance), surface);
        if (bobbing) {
            self.setDeltaMovement(bobbingVelocity(self.getDeltaMovement(), vertical)); self.setJumping(AquaticPoseAndTravel.shouldSurfaceBobJump(self)); self.setSprinting(false);
        } else if (!underwater) self.setJumping(AquaticPoseAndTravel.allowWaterJump(self, AquaticPoseAndTravel.shouldSurfaceJump(self))); markAscent(self, direction, underwater);
        return true;
    }
    private boolean shore(CompanionPlayer self, ServerPlayer target, Vec3 targetPos) {
        shoreExitActive = true; AquaticPoseAndTravel.clearInputs(self); CompanionBlackboard board = self.getBlackboard();
        if (isTunnelHandoff(context(self).access(), self.blockPosition())
                && AquaticPoseAndTravel.retainTunnel(self, context(self).access().clearAt(self.blockPosition().above()))) {
            shoreExitActive = false; board.aiShoreExitActive = false;
            return normal(self, target, targetPos, targetPos, board.followDistance);
        }
        board.aiShoreExitActive = true; board.aiSwimming = false; board.aiStandingUnderwater = true; board.aiTunnelSwimming = false;
        self.setSwimming(false); self.setPose(Pose.STANDING); self.setXRot(0.0F); self.setJumping(self.horizontalCollision); self.zza = 1.0F;
        Vec3 destination = targetPos != null ? targetPos : target == null ? self.position() : target.position(); face(self, destination.subtract(self.position()), false);
        if (self.horizontalCollision) self.setDeltaMovement(shoreHopVelocity(self.getDeltaMovement()));
        return true;
    }
    private boolean emergency(CompanionPlayer self, ServerPlayer target, Vec3 targetPos,
                              EmergencyIntent intent, double followDistance, Vec3 movementTarget) {
        if (intent.kind() == Kind.LIFE_VEST)
            return lifeVest(self, target, targetPos, followDistance, movementTarget);
        if (intent.kind() == Kind.MAGMA_OXYGEN) return magmaOxygen(self, target, intent, followDistance);
        if (intent.kind() == Kind.MAGMA_COOP) return magmaCoop(self, target, intent, followDistance);
        BlockPos escape = intent.escape(); Vec3 direction = escape == null ? Vec3.ZERO : escape.getCenter().subtract(self.position());
        boolean swimming = intent.kind() == Kind.AIR || intent.swimming(); AquaticPoseAndTravel.clearInputs(self);
        self.setSwimming(swimming); self.setPose(swimming ? Pose.SWIMMING : intent.crouch() ? Pose.CROUCHING : Pose.STANDING);
        self.setJumping(false); self.setShiftKeyDown(intent.shift());
        if (escape == null) {
            Vec3 velocity = self.getDeltaMovement();
            self.setDeltaMovement(new Vec3(velocity.x * 0.2, intent.kind() == Kind.HAZARD ? Math.min(velocity.y, -0.08) : 0.0, velocity.z * 0.2)); return true;
        }
        double distance = self.position().distanceTo(escape.getCenter()); double vertical = swimming ? upwardAscentCap(divingVerticalSpeed(direction.y)) : 0.0;
        face(self, direction, swimming); writeVelocity(self, direction, vertical, false, horizontalSpeedLimit(distance, followDistance), false);
        markAscent(self, direction, swimming);
        return true;
    }
    private boolean magmaOxygen(CompanionPlayer self, ServerPlayer target, EmergencyIntent intent, double followDistance) {
        return magma(self, target, intent, followDistance, true);
    }
    private boolean magmaCoop(CompanionPlayer self, ServerPlayer target, EmergencyIntent intent, double followDistance) {
        return magma(self, target, intent, followDistance, false);
    }
    private boolean magma(CompanionPlayer self, ServerPlayer target, EmergencyIntent intent,
                          double followDistance, boolean oxygen) {
        BlockPos stand = intent.escape(); if (stand == null) return false; AquaticPoseAndTravel.clearInputs(self);
        CompanionBlackboard board = self.getBlackboard(); board.aiControlledAscent = false; board.aiAscentDirection = Vec3.ZERO; board.aiAscentTarget = null;
        Vec3 center = stand.getBottomCenter(), direction = center.subtract(self.position()); double distance = self.position().distanceTo(center);
        boolean centered = isMagmaHorizontalLock(self.position(), stand); boolean locking = centered || direction.horizontalDistance() <= MAGMA_APPROACH_DISTANCE;
        boolean standing = centered || locking || !oxygen; boolean retain = oxygen && !context(self).access().clearAt(self.blockPosition().above());
        board.aiSwimming = !standing; board.aiStandingUnderwater = standing; board.aiTunnelSwimming = retain && !standing;
        self.setSwimming(!standing); self.setPose(standing ? Pose.STANDING : Pose.SWIMMING); self.setJumping(false); self.setShiftKeyDown(true); self.setSprinting(false);
        if (target != null) face(self, target.getEyePosition().subtract(self.getEyePosition()), locking);
        if (centered) {
            Vec3 lock = magmaLockPosition(self.position(), stand);
            self.setPos(lock.x, self.getY(), lock.z); self.setDeltaMovement(magmaLockVelocity(self.getDeltaMovement().y));
            self.zza = 0.0F; self.xxa = 0.0F; self.yya = 0.0F; self.setSwimming(false); self.setPose(Pose.CROUCHING);
            self.setShiftKeyDown(true); self.setJumping(false); self.setSprinting(false); board.aiSwimming = false; board.aiStandingUnderwater = true; return true;
        }
        if (locking) {
            self.zza = direction.horizontalDistanceSqr() > 1.0E-6 ? 0.55F : 0.0F; self.setDeltaMovement(magmaCenterVelocity(self.getDeltaMovement(), direction));
        } else {
            writeVelocity(self, direction, underwaterVerticalSpeed(direction.y), false, horizontalSpeedLimit(distance, followDistance), false); self.setShiftKeyDown(true);
        }
        return true;
    }
    private boolean lifeVest(CompanionPlayer self, ServerPlayer target, Vec3 targetPos,
                             double followDistance, Vec3 movementTarget) {
        boolean handled = normal(self, target, targetPos, movementTarget, followDistance);
        if (!handled) return false;
        CompanionBlackboard board = self.getBlackboard(); board.aiSwimming = true; board.aiStandingUnderwater = false; board.aiTunnelSwimming = false;
        self.setSwimming(true); self.setPose(Pose.SWIMMING); self.setJumping(true); self.setSprinting(false);
        return true;
    }
    private boolean shouldArmShore(CompanionPlayer self, ServerPlayer target) {
        if (target == null || !self.isInWater() || !isDryTarget(self, target)) return false;
        AquaticContext.Access access = context(self).access(); BlockPos feet = self.blockPosition();
        if (isShallowShore(access, feet)) return true;
        if (!target.onGround()) return false;
        if (AquaticContext.isSupportedShoreExit(access, feet, target.blockPosition())) return true;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos side = feet.relative(direction);
            if (AquaticContext.isSupportedShoreExit(access, feet, side) || AquaticContext.isSupportedShoreExit(access, feet, side.above())) return true;
        }
        return false;
    }
    private static boolean isShallowShore(AquaticContext.Access access, BlockPos feet) {
        return hasShoreWater(access, feet) && !access.waterAt(feet.above()) && access.solidAt(feet.below());
    }
    private boolean shouldClearShore(CompanionPlayer self, ServerPlayer target) {
        AquaticContext.Access access = context(self).access();
        return shouldClearShore(self.isInWater(), self.onGround(), AquaticContext.isTargetInWater(self.serverLevel(), target), target == null, hasShoreWater(access, self.blockPosition()));
    }
    private static boolean hasShoreWater(AquaticContext.Access access, BlockPos feet) { return access.waterAt(feet) || access.waterAt(feet.below()); }
    private boolean isDryTarget(CompanionPlayer self, ServerPlayer target) { return AquaticContext.isTargetOnDryLand(self.serverLevel(), target); }
    public static boolean isTopWater(AquaticContext.Access access, BlockPos feet) { return access.waterAt(feet) && !access.waterAt(feet.above()); }
    public static boolean isAquatic(CompanionPlayer self) { return AquaticContext.isAquatic(self); }
    public static boolean isUnderwaterMotion(boolean targetUnderwater, boolean selfUnderwater, boolean dry) { return targetUnderwater || selfUnderwater && !dry; }
    public static boolean shouldSurfaceBob(CompanionPlayer self, ServerPlayer target) {
        if (target == null) return false;
        double dx = target.getX() - self.getX(), dz = target.getZ() - self.getZ();
        return shouldSurfaceBob(self.isInWater(), target.isInWater(), target.isUnderWater(), Math.hypot(dx, dz));
    }
    public static boolean shouldSurfaceBob(boolean selfInWater, boolean targetInWater,
                                           boolean targetUnderwater, double horizontalDistance) {
        return selfInWater && targetInWater && !targetUnderwater && horizontalDistance <= SURFACE_BOB_DISTANCE;
    }
    public static boolean isMagmaHorizontalLock(Vec3 position, BlockPos stand) {
        Vec3 delta = position.subtract(magmaLockPosition(position, stand));
        return delta.horizontalDistanceSqr() <= MAGMA_CENTER_DISTANCE * MAGMA_CENTER_DISTANCE;
    }
    public static Vec3 magmaLockPosition(Vec3 position, BlockPos stand) {
        Vec3 center = stand.getBottomCenter(); return new Vec3(center.x, position.y, center.z);
    }
    private Vec3 pullToWaypoint(CompanionPlayer self, Vec3 velocity, Vec3 direction) {
        AquaticContext.Access access = context(self).access(); BlockPos feet = self.blockPosition(); BlockPos waypoint = BlockPos.containing(self.position().add(direction));
        if (!shouldCenterPull(access, feet) && !shouldCenterPull(access, waypoint)) return velocity;
        return centerPull(velocity, (shouldCenterPull(access, waypoint) ? waypoint : feet).getCenter(), self.position()); }
    private void writeVelocity(CompanionPlayer self, Vec3 direction, double vertical, boolean sprint, double maxSpeed, boolean surface) {
        boolean horizontal = direction.horizontalDistanceSqr() > 1.0E-6; self.zza = horizontal ? surface || sprint ? 1.0F : 0.55F : 0.0F;
        self.xxa = 0.0F; self.yya = 0.0F; self.setJumping(false); self.setSprinting(sprint && self.hasPose(Pose.SWIMMING));
        Vec3 desired = pullToWaypoint(self, steeringVelocity(self.getDeltaMovement(), direction, vertical, maxSpeed, sprint), direction);
        if (!sprint) desired = capHorizontal(desired, maxSpeed);
        if (surface) desired = new Vec3(desired.x, clampSurfaceVy(desired.y), desired.z); else if (desired.y > 0.0) desired = new Vec3(desired.x, upwardAscentCap(desired.y), desired.z);
        if (sprint) desired = cap3D(desired, AquaticContext.SPRINT_SWIM_MAX_SPEED);
        self.setDeltaMovement(desired);
    }
    private static void face(CompanionPlayer self, Vec3 direction, boolean node) {
        double horizontal = direction.horizontalDistance(); float yaw = horizontal > 1.0E-6 ? (float) Math.toDegrees(Math.atan2(-direction.x, direction.z)) : self.getYRot();
        float bodyYaw = smoothYaw(self.getYRot(), yaw, 12.0F);
        self.setYRot(bodyYaw); self.yBodyRot = smoothYaw(self.yBodyRot, bodyYaw, 12.0F); self.yHeadRot = smoothYaw(self.yHeadRot, bodyYaw, 18.0F);
        float pitch = node ? (float) -Math.toDegrees(Math.atan2(direction.y, Math.max(horizontal, 1.0E-6))) : 0.0F; self.setXRot(clampPitch(smoothPitch(self.getXRot(), pitch))); }
    public static float smoothYaw(float current, float target, float maxStep) {
        float delta = (target - current) % 360.0F; if (delta > 180.0F) delta -= 360.0F; if (delta < -180.0F) delta += 360.0F;
        float next = current + Math.max(-maxStep, Math.min(maxStep, delta)); return next > 180.0F ? next - 360.0F : next < -180.0F ? next + 360.0F : next; }
    public static float smoothPitch(float current, float target) { return current + Math.max(-6.0F, Math.min(6.0F, target - current)); }
    public static float clampPitch(float pitch) { return Math.max(-45.0F, Math.min(45.0F, pitch)); }
    public static boolean shouldCenterPull(AquaticContext.Access access, BlockPos feet) { return access.waterAt(feet); }
    public static boolean isTunnelHandoff(AquaticContext.Access access, BlockPos feet) {
        return access.clearAt(feet) && !access.clearAt(feet.above()) && (access.waterAt(feet) || AquaticContext.isSupportedDryTunnel(access, feet)); }
    public static boolean isNarrow(AquaticContext.Access access, BlockPos feet) {
        return access.waterAt(feet) && (!access.clearAt(feet.above()) || access.solidAt(feet.north()) || access.solidAt(feet.south()) || access.solidAt(feet.east()) || access.solidAt(feet.west())); }
    public static Vec3 centerPull(Vec3 velocity, Vec3 center, Vec3 position) { double dx = center.x - position.x, dz = center.z - position.z; return new Vec3(velocity.x + dx * CENTER_PULL, velocity.y, velocity.z + dz * CENTER_PULL); }
    static Vec3 bobbingVelocity(Vec3 velocity, double vertical) { return new Vec3(velocity.x, vertical, velocity.z); }
    public static Vec3 magmaLockVelocity(double currentVy) { return new Vec3(0.0, Math.min(currentVy, -0.06), 0.0); }
    public static Vec3 magmaCenterVelocity(Vec3 current, Vec3 direction) {
        if (direction.horizontalDistanceSqr() <= MAGMA_CENTER_DISTANCE * MAGMA_CENTER_DISTANCE) return Vec3.ZERO;
        double vy = Math.max(-ASCENT_CAP, Math.min(ASCENT_CAP, current.y * 0.2 + underwaterVerticalSpeed(direction.y)));
        return capHorizontal(new Vec3(current.x * 0.2 + direction.x * MAGMA_CENTER_PULL, vy,
                current.z * 0.2 + direction.z * MAGMA_CENTER_PULL), AquaticContext.NON_SPRINT_HORIZONTAL_SPEED);
    }
    private static void markAscent(CompanionPlayer self, Vec3 direction, boolean underwater) {
        CompanionBlackboard board = self.getBlackboard(); board.aiControlledAscent = underwater && direction.y > 0.0; board.aiAscentDirection = direction; }
    public static boolean shouldClearShore(boolean inWater, boolean grounded, boolean targetInWater, boolean targetNull, boolean shoreWater) {
        return targetNull || targetInWater || !inWater && grounded && !shoreWater; }
    public static double divingVerticalSpeed(double dy) { return Double.isFinite(dy) ? Math.max(-0.22, Math.min(0.22, dy * 0.12)) : 0.0; }
    public static double underwaterVerticalSpeed(double dy) { return Double.isFinite(dy) ? Math.max(-ASCENT_CAP, Math.min(ASCENT_CAP, dy * 0.14)) : 0.0; }
    public static double upwardAscentCap(double vy) { return Math.min(vy, ASCENT_CAP); }
    public static boolean shouldSprintSwim(double distance, double followDistance) { return distance > followDistance + 2.5; }
    public static double horizontalSpeedLimit(double distance, double followDistance) {
        return distance <= followDistance + 1.5 ? AquaticContext.NEAR_HORIZONTAL_SPEED : AquaticContext.NON_SPRINT_HORIZONTAL_SPEED;
    }
    public static Vec3 steeringVelocity(Vec3 current, Vec3 direction, double vertical, double maxSpeed, boolean sprint) {
        double lengthSqr = direction.lengthSqr(); Vec3 unit = Double.isFinite(lengthSqr) && lengthSqr > 1.0E-12 ? direction.normalize() : Vec3.ZERO;
        double speed = sprint ? AquaticContext.SPRINT_SWIM_MAX_SPEED : maxSpeed;
        Vec3 desired = new Vec3(unit.x * speed, vertical, unit.z * speed), flat = new Vec3(unit.x, 0.0, unit.z);
        if (flat.lengthSqr() > 1.0E-12) {
            flat = flat.normalize(); Vec3 currentFlat = new Vec3(current.x, 0.0, current.z);
            desired = desired.add(currentFlat.subtract(flat.scale(currentFlat.dot(flat))).scale(LATERAL_DAMPING)); }
        return sprint ? cap3D(desired, AquaticContext.SPRINT_SWIM_MAX_SPEED) : capHorizontal(desired, maxSpeed);
    }
    public static Vec3 capHorizontal(Vec3 velocity, double maxSpeed) {
        double horizontal = velocity.horizontalDistance(); return horizontal <= maxSpeed || horizontal < 1.0E-6 ? velocity : new Vec3(velocity.x * maxSpeed / horizontal, velocity.y, velocity.z * maxSpeed / horizontal); }
    public static Vec3 cap3D(Vec3 velocity, double maxSpeed) {
        double length = velocity.length(); return length <= maxSpeed || length < 1.0E-6 ? velocity : velocity.scale(maxSpeed / length); }
    public static double clampSurfaceVy(double vy) { return Math.max(-SURFACE_VY, Math.min(SURFACE_VY, vy)); }
    public static Vec3 shoreHopVelocity(Vec3 velocity) { return new Vec3(velocity.x, Math.max(velocity.y, SHORE_HOP), velocity.z); }
}
