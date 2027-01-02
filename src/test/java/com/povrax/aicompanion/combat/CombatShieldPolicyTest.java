package com.povrax.aicompanion.combat;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CombatShieldPolicyTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void fiveTickWarmupAndCounterStrikeLoweringAreDistinct() {
        CombatShieldPolicy policy = new CombatShieldPolicy();
        UUID attacker = new UUID(1, 2);
        for (int tick = 1; tick < CombatShieldPolicy.WARMUP_TICKS; tick++) {
            assertFalse(policy.tick(attacker, true, true, 0.5F, false));
            assertEquals(tick, policy.warmupTicks());
        }
        assertTrue(policy.tick(attacker, true, true, 0.5F, false));
        assertTrue(policy.isActive());
        assertTrue(policy.tick(attacker, true, true, 0.89F, true));
        assertFalse(policy.tick(attacker, true, true, 0.90F, true));
        assertFalse(policy.isActive());
    }

    @Test
    public void proximityWindupAndViewAlignmentBoundariesAreInclusive() {
        assertTrue(CombatShieldPolicy.inProximity(4.2));
        assertFalse(CombatShieldPolicy.inProximity(4.2001));
        assertFalse(CombatShieldPolicy.inProximity(Double.NaN));
        assertTrue(CombatShieldPolicy.shouldPreRaise(0.849F, 4.2, false, false));
        assertFalse(CombatShieldPolicy.shouldPreRaise(0.85F, 4.2, false, false));
        assertTrue(CombatShieldPolicy.shouldPreRaise(0.95F, 4.2, true, false));
        assertTrue(CombatShieldPolicy.shouldPreRaise(0.95F, 4.2, false, true));
        assertFalse(CombatShieldPolicy.shouldPreRaise(0.5F, 4.21, false, false));
        assertTrue(CombatShieldPolicy.isAligned(new Vec3(1, 0, 0), new Vec3(0, 0, 1)));
        assertFalse(CombatShieldPolicy.isAligned(new Vec3(1, 0, 0), new Vec3(-1, 0, 0)));
        assertFalse(CombatShieldPolicy.isAligned(Vec3.ZERO, Vec3.ZERO));
        assertEquals(6, CombatShieldPolicy.WINDUP_PROXY_TICKS);
    }

    @Test
    public void sessionLatchSurvivesAimLossAndIncomingFollowUp() {
        CombatShieldPolicy policy = new CombatShieldPolicy();
        UUID attacker = new UUID(3, 4);
        for (int tick = 1; tick < CombatShieldPolicy.WARMUP_TICKS; tick++) {
            assertFalse(policy.tickSession(attacker, true, true, 0.5F, false, true, false, false, false));
        }
        assertTrue(policy.tickSession(attacker, true, true, 0.5F, false, true, false, false, false));
        for (int tick = 1; tick < CombatShieldPolicy.MIN_HOLD_TICKS; tick++) {
            assertTrue(policy.tickSession(attacker, false, false, 0.5F, false, true, false, false, false));
        }
        assertEquals(10, policy.sessionHoldTicks());
        assertTrue(policy.tickSession(attacker, false, false, 0.5F, false, false, true, false, false));
        assertFalse(policy.tickSession(attacker, false, false, 0.5F, false, false, false, true, false));
        assertFalse(policy.isSessionActive());
    }

    @Test
    public void cancellationImmediatelyEndsTheShieldSession() {
        CombatShieldPolicy policy = new CombatShieldPolicy();
        UUID attacker = new UUID(5, 6);
        for (int tick = 0; tick < CombatShieldPolicy.WARMUP_TICKS; tick++) {
            policy.tickSession(attacker, true, true, 0.5F, false, false, false, false, false);
        }
        assertTrue(policy.isSessionActive());
        assertFalse(policy.tickSession(attacker, true, true, 0.5F, false, false, false, false, true));
        assertFalse(policy.isSessionActive());
        assertEquals(0, policy.sessionHoldTicks());
    }
}
