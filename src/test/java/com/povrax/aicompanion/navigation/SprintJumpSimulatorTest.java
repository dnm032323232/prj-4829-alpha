package com.povrax.aicompanion.navigation;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SprintJumpSimulatorTest {
    private final SprintJumpSimulator simulator = new SprintJumpSimulator();

    @Test
    public void exactPhysicsConstantsAndMarginsArePreserved() {
        assertEquals(0.6 * 0.91, SprintJumpSimulator.GROUND_FRICTION, 0.0);
        assertEquals(0.91, SprintJumpSimulator.AIR_FRICTION, 0.0);
        assertEquals(0.026 * 0.98, SprintJumpSimulator.AIR_ACCEL, 0.0);
        assertEquals(0.20, SprintJumpSimulator.JUMP_BOOST, 0.0);
        assertEquals(0.42, SprintJumpSimulator.JUMP_VY, 0.0);
        assertEquals(0.08, SprintJumpSimulator.GRAVITY, 0.0);
        assertEquals(0.98, SprintJumpSimulator.VERTICAL_DRAG, 0.0);
        assertEquals(3.0, SprintJumpSimulator.SAFE_FALL_BLOCKS, 0.0);
        assertEquals(40, SprintJumpSimulator.MAX_SIM_TICKS);
        assertEquals(3, SprintJumpSimulator.SPEED_MARGINS.length);
        assertEquals(0.85, SprintJumpSimulator.SPEED_MARGINS[0], 0.0);
        assertEquals(1.0, SprintJumpSimulator.SPEED_MARGINS[1], 0.0);
        assertEquals(1.15, SprintJumpSimulator.SPEED_MARGINS[2], 0.0);
    }

    @Test
    public void jumpSearchUsesOneJumpAndSafeRunUp() {
        SprintJumpSimulator.State initial = new SprintJumpSimulator.State(
                new Vec3(0.0, 0.0, 0.0), Vec3.ZERO, true);
        SprintJumpSimulator.Result result = simulator.simulateJump(initial,
                new Vec3(1.0, 0.0, 0.0), 1.0, 0.3, flatWorld());
        assertTrue(result.safe());
        assertTrue(result.jumped());
        assertFalse(result.bonked());
        assertTrue(result.runTicks() == 1 || result.runTicks() == 2);
        assertTrue(result.ticks() <= SprintJumpSimulator.MAX_SIM_TICKS);
        assertTrue(result.fallBlocks() <= SprintJumpSimulator.SAFE_FALL_BLOCKS);
    }

    @Test
    public void bonkIsUnsafeEvenWhenOtherMarginsExist() {
        SprintJumpSimulator.World wall = new SprintJumpSimulator.World() {
            @Override
            public boolean blocked(Vec3 feet) {
                return feet.x >= 1.0;
            }

            @Override
            public boolean grounded(Vec3 feet) {
                return feet.y <= 0.0;
            }
        };
        SprintJumpSimulator.State initial = new SprintJumpSimulator.State(
                new Vec3(0.0, 0.0, 0.0), Vec3.ZERO, true);
        SprintJumpSimulator.Result result = simulator.simulateJump(initial,
                new Vec3(1.0, 0.0, 0.0), 3.0, 0.3, wall);
        assertFalse(result.safe());
        assertTrue(result.bonked());
    }

    @Test
    public void airBrakeUsesNegativeThrottleAndStopsWithoutReversing() {
        SprintJumpSimulator.State initial = new SprintJumpSimulator.State(
                new Vec3(0.0, 0.0, 0.0), new Vec3(0.4, 0.0, 0.0), true);
        SprintJumpSimulator.Result result = simulator.simulateAirBrake(initial, flatWorld());
        assertTrue(result.safe());
        assertFalse(result.jumped());
        assertEquals(0.0, result.state().velocity().x, 0.000001);
        assertTrue(result.ticks() <= 4);
    }

    private static SprintJumpSimulator.World flatWorld() {
        return new SprintJumpSimulator.World() {
            @Override
            public boolean blocked(Vec3 feet) {
                return feet.y < -0.5;
            }

            @Override
            public boolean grounded(Vec3 feet) {
                return feet.y <= 0.0;
            }
        };
    }
}
