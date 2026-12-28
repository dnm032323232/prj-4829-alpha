package com.povrax.aicompanion.core;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;

import java.util.function.Supplier;

/** Applies the companion-only projectile hit gate without changing vanilla non-projectile cooldowns. */
final class CompanionDamageController {
    static final int PROJECTILE_IFRAME_TICKS = 20;
    private final CompanionPlayer player;
    private boolean suppressProjectileEffects;

    CompanionDamageController(CompanionPlayer player) {
        this.player = player;
    }

    boolean hurt(DamageSource source, float amount, Supplier<Boolean> vanillaHurt) {
        boolean projectile = source.getDirectEntity() instanceof ThrowableItemProjectile;
        int previousInvulnerableTime = player.invulnerableTime;
        if (projectile && rejectProjectile(previousInvulnerableTime)) {
            return false;
        }
        suppressProjectileEffects = projectile;
        try {
            boolean hurt = vanillaHurt.get();
            if (projectile) {
                finishProjectile(source, previousInvulnerableTime, hurt);
            } else {
                finishOther(source, hurt);
            }
            return hurt;
        } finally {
            suppressProjectileEffects = false;
        }
    }

    boolean allowEffects() {
        return !suppressProjectileEffects;
    }

    static boolean rejectProjectile(int previousInvulnerableTime) {
        return previousInvulnerableTime != 0;
    }

    static boolean isRealProjectileHit(int previousInvulnerableTime, boolean hurt) {
        return previousInvulnerableTime == 0 && hurt;
    }

    private void finishProjectile(DamageSource source, int previousInvulnerableTime, boolean hurt) {
        if (!isRealProjectileHit(previousInvulnerableTime, hurt)) {
            return;
        }
        player.invulnerableTime = PROJECTILE_IFRAME_TICKS;
        if (player.isDying()) {
            return;
        }
        suppressProjectileEffects = false;
        player.markCompanionHurt();
        Entity attacker = source.getEntity() == null ? source.getDirectEntity() : source.getEntity();
        if (attacker == null) {
            player.recordKnockback();
        } else {
            player.knockback(0.4D, attacker.getX() - player.getX(), attacker.getZ() - player.getZ());
        }
    }

    private void finishOther(DamageSource source, boolean hurt) {
        Entity attacker = source.getEntity();
        if (!player.isDying() && attacker != null && hurt) {
            player.knockback(0.4D, attacker.getX() - player.getX(), attacker.getZ() - player.getZ());
            player.getBlackboard().recordKnockback(player.getDeltaMovement());
        } else if (hurt) {
            player.recordKnockback();
        }
        player.afterHurt(hurt);
    }
}
