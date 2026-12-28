package com.povrax.aicompanion.navigation;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowLadderControllerTest {
    @Test
    public void ladderFallbackRequiresTargetMoreThanOneAndHalfBlocksHigher() {
        assertFalse(FollowLadderController.isHigherTarget(64.0, 65.5));
        assertFalse(FollowLadderController.isHigherTarget(64.0, 64.0));
        assertTrue(FollowLadderController.isHigherTarget(64.0, 65.5001));
        assertTrue(FollowLadderController.isHigherTarget(64.0, 70.0));
    }

    @Test
    public void ladderTimeoutRequiresThirtyTicksWithoutProgress() {
        FollowLadderProgress progress = new FollowLadderProgress();
        Vec3 position = new Vec3(0.0, 64.0, 0.0);
        assertFalse(progress.timedOut(position, 0));
        for (int tick = 1; tick < FollowLadderProgress.TIMEOUT_TICKS; tick++) {
            assertFalse(progress.timedOut(position, tick));
        }
        assertTrue(progress.timedOut(position, FollowLadderProgress.TIMEOUT_TICKS));
    }

    @Test
    public void ladderProgressAndPhaseResetRestartTheTimeoutWindow() {
        FollowLadderProgress progress = new FollowLadderProgress();
        Vec3 position = new Vec3(0.0, 64.0, 0.0);
        assertFalse(progress.timedOut(position, 0));
        assertFalse(progress.timedOut(position.add(0.3, 0.0, 0.0), 10));
        assertFalse(progress.timedOut(position.add(0.3, 0.0, 0.0), 39));
        assertTrue(progress.timedOut(position.add(0.3, 0.0, 0.0), 40));
        progress.reset();
        assertFalse(progress.timedOut(position, 100));
    }
}
