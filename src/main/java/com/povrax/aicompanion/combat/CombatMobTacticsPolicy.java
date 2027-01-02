package com.povrax.aicompanion.combat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.phys.Vec3;

/** Pure mob-specific combat thresholds shared by the combat loop and focused tests. */
public final class CombatMobTacticsPolicy {
    public static final double CREEPER_REACH = 2.85, CREEPER_BACKSTEP = 1.2, CREEPER_RETREAT = 4.5;
    public static final int BOW_DRAW_TICKS = 14;
    public static final double ENDERMAN_ANKLE_OFFSET = 0.35;
    public static final double HEAVY_STRIKE_RANGE = 2.9, HEAVY_KITE_RANGE = 4.2;
    public static final int SWEEP_MOB_COUNT = 4;
    public static final double FUNNEL_GAP_WIDTH = 1.0;

    private CombatMobTacticsPolicy() {
    }

    public static boolean creeperInReach(double distance) {
        return Double.isFinite(distance) && distance >= 0.0 && distance <= CREEPER_REACH;
    }

    public static double creeperBackstep(double distance) {
        return creeperInReach(distance) ? -CREEPER_BACKSTEP : 0.0;
    }

    public static boolean creeperRetreat(int swellDirection, float cooldown) {
        return swellDirection > 0 && cooldown + 1.0E-6F < 0.90F;
    }

    public static boolean bowPreRaise(int drawTicks) {
        return drawTicks >= BOW_DRAW_TICKS;
    }

    public static boolean bowSprintCrit(boolean drawn, float fallDistance, float cooldown, boolean falling) {
        return drawn && CombatPvpPolicy.fallingCrit(fallDistance, cooldown, falling);
    }

    public static double endermanAimY(double minimumY) {
        return Double.isFinite(minimumY) ? minimumY + ENDERMAN_ANKLE_OFFSET : Double.NaN;
    }

    public static boolean preferHeadroomCover(int headroomBlocks) {
        return headroomBlocks == 2;
    }

    public static boolean heavyStrike(double distance, boolean cooldownReady) {
        return cooldownReady && Double.isFinite(distance) && distance >= 0.0 && distance <= HEAVY_STRIKE_RANGE;
    }

    /** Start kiting inside the boundary; the destination is outside HEAVY_KITE_RANGE. */
    public static boolean heavyKite(double distance, boolean cooldownReady) {
        return !cooldownReady && Double.isFinite(distance) && distance >= 0.0 && distance <= HEAVY_KITE_RANGE;
    }

    public static boolean shieldChargingMob(boolean vexOrPhantomCharging) {
        return vexOrPhantomCharging;
    }

    public static boolean chargingMob(LivingEntity attacker, Vec3 selfPos) {
        if (attacker == null || selfPos == null) return false;
        boolean charging = attacker instanceof Vex vex ? vex.isCharging()
                : attacker instanceof Phantom && attacker.getDeltaMovement().dot(selfPos.subtract(attacker.position())) > 0.0;
        return shieldChargingMob(charging);
    }

    public static boolean preRaiseSignal(LivingEntity attacker, Vec3 selfPos) {
        if (attacker == null || selfPos == null) return false;
        if (CombatShieldPolicy.isEnemyWindup(attacker, selfPos)) return true;
        if (attacker.isUsingItem() && attacker.getUseItem().getItem() instanceof BowItem
                && bowPreRaise(attacker.getTicksUsingItem())) return true;
        return chargingMob(attacker, selfPos);
    }

    public static boolean witchDrinkingRush(boolean drinking) {
        return drinking;
    }

    public static boolean sweepingEdgeFunnel(int meleeMobCount) {
        return meleeMobCount >= SWEEP_MOB_COUNT;
    }

    public static boolean oneBlockFunnel(double gapWidth) {
        return Double.isFinite(gapWidth) && Math.abs(gapWidth - FUNNEL_GAP_WIDTH) < 0.0001;
    }
}
