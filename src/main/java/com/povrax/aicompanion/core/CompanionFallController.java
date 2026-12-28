package com.povrax.aicompanion.core;

/** Drives the server-player fall-damage path that a real connection would drive from move packets. */
final class CompanionFallController {
    private double startX;
    private double startY;
    private double startZ;

    void beforeTravel(CompanionPlayer player) {
        startX = player.getX();
        startY = player.getY();
        startZ = player.getZ();
    }

    void afterTravel(CompanionPlayer player) {
        if (!shouldCheckFallDamage(player.level().isClientSide, player.isRemoved())) {
            return;
        }
        player.doCheckFallDamage(
                player.getX() - startX,
                player.getY() - startY,
                player.getZ() - startZ,
                player.onGround());
    }

    static boolean shouldCheckFallDamage(boolean clientSide, boolean removed) {
        return !clientSide && !removed;
    }
}
