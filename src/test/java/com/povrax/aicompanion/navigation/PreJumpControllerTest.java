package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PreJumpControllerTest {
    @Test
    public void flatThreeBlockJumpUsesStrictStartCenterThreshold() {
        BlockPos from = new BlockPos(0, 2, 0);
        BlockPos to = new BlockPos(3, 2, 0);
        PreJumpController.JumpDecision near = PreJumpController.decide(
                new Vec3(0.5, 2.0, 0.5), from, to);
        assertFalse(near.sprint());
        assertTrue(near.jump());

        PreJumpController.JumpDecision boundary = PreJumpController.decide(
                new Vec3(1.2, 2.0, 0.5), from, to);
        assertTrue(boundary.sprint());
        assertTrue(boundary.jump());
    }

    @Test
    public void ascentIsImmediateAndOtherTransitionsSprint() {
        BlockPos from = new BlockPos(0, 2, 0);
        PreJumpController.JumpDecision ascent = PreJumpController.decide(
                new Vec3(0.5, 2.0, 0.5), from, new BlockPos(2, 3, 0));
        assertFalse(ascent.sprint());
        assertTrue(ascent.jump());

        PreJumpController.JumpDecision step = PreJumpController.decide(
                new Vec3(0.5, 2.0, 0.5), from, new BlockPos(1, 3, 0));
        assertTrue(step.sprint());
        assertTrue(step.jump());
    }
}
