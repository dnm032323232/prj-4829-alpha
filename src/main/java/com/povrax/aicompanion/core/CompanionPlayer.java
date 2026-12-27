package com.povrax.aicompanion.core;

import com.mojang.authlib.GameProfile;
import com.povrax.aicompanion.navigation.FollowModule;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** A real {@link ServerPlayer} whose AI pipeline is driven by the independent companion ticker. */
public class CompanionPlayer extends ServerPlayer {

    private static final byte ALL_SKIN_LAYERS = 0x7F;

    private final CompanionBlackboard blackboard = new CompanionBlackboard();
    private final CompanionLifeCycle lifeCycle = new CompanionLifeCycle(this);
    private final List<CompanionModule> modules = new ArrayList<>();
    private UUID ownerUuid;

    // 1.21.1 Mojang signature: ServerPlayer(MinecraftServer, ServerLevel, GameProfile, ClientInformation).
    public CompanionPlayer(MinecraftServer server, ServerLevel level, GameProfile profile, ClientInformation clientInfo) {
        super(server, level, profile, clientInfo);
        // Cape, hat, jacket, sleeves and legs are all enabled for the independent profile.
        this.getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION, ALL_SKIN_LAYERS);
        registerDefaultModules();
    }

    private void registerDefaultModules() {
        addModule(new FollowModule());
    }

    public void addModule(CompanionModule module) {
        modules.add(module);
        modules.sort(Comparator.comparingInt(CompanionModule::priority));
    }

    public CompanionBlackboard getBlackboard() {
        return blackboard;
    }

    public void setOwner(UUID owner) {
        this.ownerUuid = owner;
    }

    public UUID getOwner() {
        return ownerUuid;
    }

    /** Run AI once; a dying companion can never act or attack. */
    public void companionTick() {
        if (!blackboard.alive || lifeCycle.isLocked() || !isAlive() || isRemoved() || hasDisconnected()) {
            return;
        }
        for (CompanionModule module : modules) {
            module.tick(blackboard, this);
        }
    }

    /** Called by {@code CompanionSpawner.serverTick}, exactly once per server tick. */
    public void tickCompanionDeath() {
        lifeCycle.tick();
    }

    public boolean isDying() {
        return lifeCycle.isDying();
    }

    /** Protected vanilla hooks are exposed only to the companion lifecycle helper. */
    public void markCompanionHurt() {
        markHurt();
    }

    public void stopCompanionMotion() {
        zza = 0.0F;
        xxa = 0.0F;
        jumping = false;
        setSprinting(false);
        setDeltaMovement(Vec3.ZERO);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (lifeCycle.isLocked()) {
            return false;
        }
        boolean hurt = super.hurt(source, amount);
        lifeCycle.afterHurt(hurt);
        return hurt;
    }

    @Override
    public void knockback(double strength, double x, double z) {
        if (lifeCycle.isLocked()) {
            return;
        }
        // Vanilla applies resistance, ground rules and deltaMovement; reassert the server state.
        super.knockback(strength, x, z);
        lifeCycle.afterKnockback();
    }

    @Override
    public void die(DamageSource source) {
        if (lifeCycle.beginDeath()) {
            // ServerPlayer.die() in 1.21.1 broadcasts entity event (byte) 3.
            super.die(source);
        }
    }

    @Override
    public void aiStep() {
        if (lifeCycle.isLocked()) {
            lifeCycle.stop();
        } else {
            super.aiStep();
        }
    }

    @Override
    public void travel(Vec3 movement) {
        if (lifeCycle.isLocked()) {
            lifeCycle.stop();
        } else {
            super.travel(movement);
        }
    }
}
