package com.povrax.aicompanion.core;
import com.mojang.authlib.GameProfile;
import com.povrax.aicompanion.navigation.FollowAscentPolicy;
import com.povrax.aicompanion.navigation.FollowModule;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
/** A real ServerPlayer whose AI pipeline is driven by the independent companion ticker. */
public class CompanionPlayer extends ServerPlayer {
    private static final byte ALL_SKIN_LAYERS = 0x7F;
    private final CompanionBlackboard blackboard = new CompanionBlackboard();
    private final CompanionLifeCycle lifeCycle = new CompanionLifeCycle(this);
    private final CompanionDamageController damage = new CompanionDamageController(this);
    private final CompanionFallController fall = new CompanionFallController();
    private final FollowAscentPolicy ascent = new FollowAscentPolicy();
    private final List<CompanionModule> modules = new ArrayList<>();
    private UUID ownerUuid;
    private boolean knockbackRestorePending;
    public CompanionPlayer(MinecraftServer server, ServerLevel level, GameProfile profile, ClientInformation clientInfo) {
        super(server, level, profile, clientInfo);
        this.invulnerableTime = 0;
        this.getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION, ALL_SKIN_LAYERS);
        registerDefaultModules();
    }
    private void registerDefaultModules() { addModule(new FollowModule()); }
    public void addModule(CompanionModule module) {
        modules.add(module);
        modules.sort(Comparator.comparingInt(CompanionModule::priority));
    }
    public CompanionBlackboard getBlackboard() { return blackboard; }
    public void setOwner(UUID owner) { ownerUuid = owner; }
    public UUID getOwner() { return ownerUuid; }
    public void companionTick() {
        if (!blackboard.alive || lifeCycle.isLocked() || !isAlive() || isRemoved() || hasDisconnected()) return;
        restoreKnockback();
        for (CompanionModule module : modules) module.tick(blackboard, this);
        blackboard.tickKnockback();
    }
    public void tickCompanionDeath() { lifeCycle.tick(); }
    public boolean isDying() { return lifeCycle.isDying(); }
    public void markCompanionHurt() { CompanionDebugEvents.log("CompanionPlayer", "hurt marked"); markHurt(); }
    @Override
    protected void markHurt() {
        if (damage.allowEffects()) super.markHurt();
    }
    void afterHurt(boolean hurt) { lifeCycle.afterHurt(hurt); }
    boolean vanillaHurt(DamageSource source, float amount) { return super.hurt(source, amount); }
    public void stopCompanionMotion() {
        FollowModule.clearInputs(this);
        setDeltaMovement(Vec3.ZERO);
    }
    void recordKnockback() {
        blackboard.recordKnockback(getDeltaMovement());
        knockbackRestorePending = true;
        FollowModule.clearInputs(this);
    }
    /** Restore once after ServerEntity/Player.attack clears hurtMarked, not on every physics tick. */
    private void restoreKnockback() {
        if (knockbackRestorePending && !hurtMarked) {
            setDeltaMovement(blackboard.knockbackVelocity);
            knockbackRestorePending = false;
        }
    }
    @Override
    public boolean hurt(DamageSource source, float amount) {
        return !lifeCycle.isLocked() && damage.hurt(source, amount, () -> vanillaHurt(source, amount));
    }
    @Override
    public void knockback(double strength, double x, double z) {
        if (lifeCycle.isLocked() || !damage.allowEffects()) return;
        super.knockback(strength, x, z);
        recordKnockback();
        lifeCycle.afterKnockback();
    }
    @Override
    public void attack(Entity target) {
        if (isDying()) return;
        super.attack(target);
        swing(InteractionHand.MAIN_HAND);
    }
    @Override
    public InteractionResult interactOn(Entity target, InteractionHand hand) {
        if (isDying()) return InteractionResult.PASS;
        InteractionResult result = super.interactOn(target, hand);
        swing(InteractionHand.MAIN_HAND);
        return result;
    }
    @Override
    public void die(DamageSource source) {
        if (lifeCycle.beginDeath()) super.die(source);
    }
    @Override
    public void aiStep() {
        if (lifeCycle.isLocked()) {
            lifeCycle.stop();
            return;
        }
        restoreKnockback();
        if (blackboard.isKnockbackActive()) {
            FollowModule.yieldInputs(this);
        }
        super.aiStep();
    }
    @Override
    public void updateSwimming() {
        if (CompanionSwimmingPose.updateSwimming(this, blackboard.aiSwimming)) return;
        super.updateSwimming();
    }
    @Override
    public boolean isControlledByLocalInstance() { return true; }
    private void travelVanilla(Vec3 movement) {
        fall.beforeTravel(this);
        ascent.beforeTravel(this);
        try { super.travel(movement); } finally { ascent.afterTravel(this); fall.afterTravel(this); }
    }
    @Override
    public void travel(Vec3 movement) {
        if (lifeCycle.isLocked()) {
            lifeCycle.stop();
            return;
        }
        if (blackboard.isKnockbackActive()) {
            FollowModule.yieldInputs(this);
            // Keep the current delta movement: vanilla travel applies friction and gravity to it.
            travelVanilla(Vec3.ZERO);
            FollowModule.afterTravel(this, jumping, true);
            return;
        }
        travelVanilla(movement);
        if (isUnderWater() && blackboard.isFollowing()
                && blackboard.shouldLogTrace("SPEED", serverLevel().getServer().getTickCount())) {
            double distanceToTarget = distanceTo(blackboard.followTarget);
            CompanionDebugEvents.log("TRACE", "SPEED: dist=" + distanceToTarget
                    + " hSpeed=" + Math.sqrt(getDeltaMovement().horizontalDistanceSqr()) + " vy=" + getDeltaMovement().y
                    + " zza=" + zza + " sprint=" + isSprinting() + " pose=" + getPose());
        }
        FollowModule.afterTravel(this, jumping, false);
    }
}
