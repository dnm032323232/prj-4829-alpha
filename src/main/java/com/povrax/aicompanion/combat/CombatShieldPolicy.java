package com.povrax.aicompanion.combat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** Five-tick shield warmup, proximity windup proxy and counter-strike lowering policy. */
public final class CombatShieldPolicy {
    public static final int WARMUP_TICKS = 5, WINDUP_PROXY_TICKS = 6, MIN_HOLD_TICKS = 10;
    public static final double PROXIMITY_RANGE = 4.2, PRE_RAISE_COOLDOWN = 0.85, COUNTER_COOLDOWN = 0.90;
    public static final double ALIGNMENT_COSINE = 0.0;

    private UUID attacker;
    private int warmupTicks;
    private boolean active;
    private UUID sessionAttacker;
    private int sessionHoldTicks;
    private boolean sessionActive;

    public static boolean inProximity(double distance) {
        return Double.isFinite(distance) && distance <= PROXIMITY_RANGE;
    }

    public static boolean shouldPreRaise(float ownStrength, double distance, boolean enemySwinging,
                                         boolean enemyReadyWithinSix) {
        return inProximity(distance) && (ownStrength + 1.0E-6 < PRE_RAISE_COOLDOWN || enemySwinging || enemyReadyWithinSix);
    }

    /** Generic mob signal: swinging/animation or movement directed toward the companion. */
    public static boolean isEnemyWindup(LivingEntity attacker, Vec3 selfPos) {
        if (attacker == null || selfPos == null) return false;
        Vec3 towardSelf = selfPos.subtract(attacker.position());
        return attacker.swinging || attacker.getAttackAnim(0.0F) > 0.0F
                || attacker.getDeltaMovement().dot(towardSelf) > 0.0;
    }

    /** Inclusive 90-degree view-vector test; zero-length vectors never align. */
    public static boolean isAligned(Vec3 view, Vec3 toAttacker) {
        if (view == null || toAttacker == null) return false;
        double lengths = view.length() * toAttacker.length();
        return Double.isFinite(lengths) && lengths > 1.0E-6
                && view.dot(toAttacker) / lengths >= ALIGNMENT_COSINE;
    }

    public static float aimYaw(Vec3 delta) {
        return delta == null ? Float.NaN : (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
    }

    public static float aimPitch(Vec3 delta) {
        if (delta == null) return Float.NaN;
        return (float) -Math.toDegrees(Math.atan2(delta.y, Math.max(1.0E-6, Math.hypot(delta.x, delta.z))));
    }

    public static boolean warmupReady(int ticks) {
        return ticks >= WARMUP_TICKS;
    }

    /** The shield is lowered only by an actual counter-strike at or above 0.90 cooldown. */
    public static boolean shouldLower(float ownStrength, boolean counterStrike) {
        return counterStrike && ownStrength + 1.0E-6 >= COUNTER_COOLDOWN;
    }

    /** Returns true while a raise is requested; active remains true until the counter-strike rule fires. */
    public boolean tick(UUID id, boolean preRaise, boolean aligned, float ownStrength, boolean counterStrike) {
        if (id == null) { reset(); return false; }
        if (!id.equals(attacker)) { attacker = id; warmupTicks = 0; active = false; }
        if (shouldLower(ownStrength, counterStrike)) { active = false; warmupTicks = 0; return false; }
        if (!preRaise || !aligned) { warmupTicks = 0; active = false; return false; }
        if (active) return true;
        warmupTicks = Math.min(WARMUP_TICKS, warmupTicks + 1);
        if (!warmupReady(warmupTicks)) return false;
        active = true;
        return true;
    }

    /** A single shield use session with a ten-tick latch and threat follow-through. */
    public boolean tickSession(UUID id, boolean preRaise, boolean aligned, float ownStrength,
                               boolean counterStrike, boolean incoming, boolean hurt,
                               boolean blocked, boolean cancelled) {
        if (cancelled || id == null) { resetSession(); return false; }
        if (!id.equals(sessionAttacker)) {
            resetSession();
            sessionAttacker = id;
        }
        if (sessionActive) {
            boolean requested = preRaise && aligned;
            boolean threat = incoming || hurt;
            boolean readyCounter = counterStrike && ownStrength + 1.0E-6 >= COUNTER_COOLDOWN;
            if (sessionHoldTicks >= MIN_HOLD_TICKS
                    && (blocked || readyCounter || !requested && !threat)) {
                resetSession();
                return false;
            }
            sessionHoldTicks++;
            return true;
        }
        if (!preRaise || !aligned || blocked || counterStrike && ownStrength + 1.0E-6 >= COUNTER_COOLDOWN) {
            warmupTicks = 0;
            return false;
        }
        warmupTicks = Math.min(WARMUP_TICKS, warmupTicks + 1);
        if (warmupTicks < WARMUP_TICKS) return false;
        sessionActive = true;
        active = true;
        sessionHoldTicks = 1;
        return true;
    }

    public boolean isSessionActive() { return sessionActive; }
    public int sessionHoldTicks() { return sessionHoldTicks; }

    private void resetSession() {
        sessionAttacker = null;
        sessionHoldTicks = 0;
        sessionActive = false;
        warmupTicks = 0;
        active = false;
    }

    public boolean isActive() { return active; }
    public int warmupTicks() { return warmupTicks; }
    public void reset() { attacker = null; warmupTicks = 0; active = false; resetSession(); }
}
