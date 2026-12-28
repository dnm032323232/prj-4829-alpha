package com.povrax.aicompanion.core;

/** Tracks landing transitions and serializes the companion's explicit fall-damage call. */
final class CompanionFallController {
    private boolean wasOnGround;
    private boolean suppressVanillaFallDamage;

    float beforeTravel(CompanionPlayer player) {
        suppressVanillaFallDamage = true;
        return player.fallDistance;
    }

    void afterTravel(CompanionPlayer player, float fallDistance) {
        try {
            if (shouldCauseFallDamage(fallDistance, player.onGround(), wasOnGround)) {
                player.causeFallDamageVanilla(fallDistance);
            }
        } finally {
            wasOnGround = player.onGround();
            suppressVanillaFallDamage = false;
        }
    }

    boolean allowVanillaFallDamage() {
        return !suppressVanillaFallDamage;
    }

    static boolean shouldCauseFallDamage(float fallDistance, boolean onGround, boolean wasOnGround) {
        return fallDistance > 3.0F && onGround && !wasOnGround;
    }
}
