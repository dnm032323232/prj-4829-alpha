package com.povrax.aicompanion.core;

import com.mojang.authlib.GameProfile;
import com.povrax.aicompanion.navigation.FollowModule;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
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
    public void stopCompanionMotion() {
        zza = 0.0F;
        xxa = 0.0F;
        jumping = false;
        setSprinting(false);
        setDeltaMovement(Vec3.ZERO);
    }
    private void recordKnockback() {
        blackboard.recordKnockback(getDeltaMovement());
        knockbackRestorePending = true;
        zza = 0.0F;
        xxa = 0.0F;
        yya = 0.0F;
        jumping = false;
        setSprinting(false);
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
        if (lifeCycle.isLocked()) return false;
        int previousInvulnerableTime = this.invulnerableTime;
        boolean projectileHit = source.getDirectEntity() instanceof ThrowableItemProjectile;
        boolean hurt = super.hurt(source, amount);
        Entity attacker = source.getEntity();
        if (!lifeCycle.isLocked() && attacker != null
                && (hurt || projectileHit && previousInvulnerableTime == 0)) {
            knockback(0.4D, attacker.getX() - getX(), attacker.getZ() - getZ());
            blackboard.recordKnockback(getDeltaMovement());
        } else if (hurt) {
            recordKnockback();
        }
        lifeCycle.afterHurt(hurt);
        return hurt;
    }
    @Override
    public void knockback(double strength, double x, double z) {
        if (lifeCycle.isLocked()) return;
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
        if (isInWater()) setJumping(true);
        if (blackboard.isKnockbackActive()) {
            zza = 0.0F;
            xxa = 0.0F;
        }
        super.aiStep();
    }
    @Override
    public boolean isControlledByLocalInstance() { return true; }
    @Override
    public void travel(Vec3 movement) {
        if (lifeCycle.isLocked()) {
            lifeCycle.stop();
            return;
        }
        if (blackboard.isKnockbackActive()) {
            zza = 0.0F;
            xxa = 0.0F;
            // Keep the current delta movement: vanilla travel applies friction and gravity to it.
            super.travel(Vec3.ZERO);
            if (horizontalCollision) setSprinting(false);
            return;
        }
        super.travel(movement);
        if (horizontalCollision && !jumping) setSprinting(false);
    }
}
