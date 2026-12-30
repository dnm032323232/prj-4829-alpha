package com.povrax.aicompanion.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class CompanionBlackboardTest {

    @Test
    public void knockbackCountdownReleasesAiAndClearsSnapshot() {
        CompanionBlackboard board = new CompanionBlackboard();
        Vec3 impulse = new Vec3(0.4, 0.3, -0.2);
        board.recordKnockback(impulse);
        assertSame(impulse, board.knockbackVelocity);
        assertEquals(CompanionBlackboard.KNOCKBACK_DURATION, board.knockbackTicks);
        for (int tick = 0; tick < CompanionBlackboard.KNOCKBACK_DURATION; tick++) {
            assertTrue(board.isKnockbackActive());
            board.tickKnockback();
        }
        assertFalse(board.isKnockbackActive());
        assertEquals(Vec3.ZERO, board.knockbackVelocity);
    }

    @Test
    public void traceRateLimitIsPerCompanionAndChannelAndResetClearsIt() {
        CompanionBlackboard first = new CompanionBlackboard();
        CompanionBlackboard second = new CompanionBlackboard();
        assertTrue(first.shouldLogTrace("SHORE", 10));
        assertFalse(first.shouldLogTrace("SHORE", 14));
        assertTrue(first.shouldLogTrace("SHORE", 15));
        assertTrue(first.shouldLogTrace("SPEED", 14));
        assertFalse(first.shouldLogTrace("SPEED", 18));
        assertTrue(second.shouldLogTrace("SHORE", 14));
        first.reset();
        assertTrue(first.shouldLogTrace("SHORE", 15));
    }

    @Test
    public void resetClearsKnockbackWithoutResettingFollowConfiguration() {
        CompanionBlackboard board = new CompanionBlackboard();
        board.recordKnockback(new Vec3(1.0, 0.2, 0.0));
        assertEquals(3.0, board.followDistance, 0.0);
        assertEquals(32.0, board.followRange, 0.0);
        board.followDistance = 4.0;
        board.followRange = 12.0;
        board.airLocked = true;
        board.airLockedYaw = 90.0F;
        board.aiSurfaceSwimming = true;
        board.aiSurfacePoseLockTicks = 10;
        board.aiSurfacePoseInitialized = true;
        board.aiShoreExitActive = true;
        board.aiControlledAscent = true;
        board.aiAscentDirection = new Vec3(0.2, 1.0, -0.1);
        board.aiAscentTarget = new BlockPos(1, 65, -1);
        board.reset();
        assertEquals(0, board.knockbackTicks);
        assertEquals(Vec3.ZERO, board.knockbackVelocity);
        assertFalse(board.airLocked);
        assertEquals(0.0F, board.airLockedYaw, 0.0F);
        assertFalse(board.aiSurfaceSwimming);
        assertEquals(0, board.aiSurfacePoseLockTicks);
        assertFalse(board.aiSurfacePoseInitialized);
        assertFalse(board.aiShoreExitActive);
        assertFalse(board.aiControlledAscent);
        assertEquals(Vec3.ZERO, board.aiAscentDirection);
        assertNull(board.aiAscentTarget);
        assertEquals(4.0, board.followDistance, 0.0);
        assertEquals(12.0, board.followRange, 0.0);
    }
}
