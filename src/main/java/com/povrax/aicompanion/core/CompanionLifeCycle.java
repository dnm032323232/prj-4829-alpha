package com.povrax.aicompanion.core;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/**
 * Companion-only damage and death bookkeeping. ServerPlayer does not use LivingEntity.tickDeath;
 * this helper owns the independent companion's fixed, explicit removal window.
 * All methods are called on the server thread.
 */
public final class CompanionLifeCycle {

    public static final int DEATH_TICKS = 20;

    private final CompanionPlayer player;
    private int deathServerTick = -1;

    public CompanionLifeCycle(CompanionPlayer player) {
        this.player = player;
    }

    /** Start one death sequence. Returns false when a sequence is already running. */
    public boolean beginDeath() {
        if (isDying()) {
            return false;
        }
        MinecraftServer server = player.getServer();
        deathServerTick = server == null ? 0 : server.getTickCount();
        player.getBlackboard().alive = false;
        stop();
        return true;
    }

    /** Reassert the vanilla damage marker after the complete damage pipeline. */
    public void afterHurt(boolean hurt) {
        if (hurt && !isDying()) {
            player.markCompanionHurt();
        }
    }

    /** Keep the server-side velocity produced by vanilla knockback and mark it for tracking. */
    public void afterKnockback() {
        if (!isDying()) {
            player.markCompanionHurt();
            player.setDeltaMovement(player.getDeltaMovement());
        }
    }

    /** Remove after twenty complete server ticks, including when death occurs mid-tick. */
    public void tick() {
        if (!isDying() || player.isRemoved()) {
            return;
        }
        stop();
        MinecraftServer server = player.getServer();
        if (server != null && server.getTickCount() - deathServerTick < DEATH_TICKS) {
            return;
        }
        ServerLevel level = player.serverLevel();
        if (level != null) {
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        } else {
            player.remove(Entity.RemovalReason.DISCARDED);
        }
    }

    public boolean isDying() {
        return deathServerTick >= 0;
    }

    public boolean isLocked() {
        return isDying();
    }

    /** Stop input-driven AI and movement without teleporting the entity. */
    public void stop() {
        player.stopCompanionMotion();
    }
}
