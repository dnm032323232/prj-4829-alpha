package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class PurePursuitSteeringTest {

    @Test
    public void blockedCenterWhiskerSelectsClearSide() {
        PurePursuitSteering steering = new PurePursuitSteering();
        List<BlockPos> path = List.of(new BlockPos(0, 2, 0), new BlockPos(0, 2, 5));
        Vec3 direction = steering.steer(new Vec3(0.5, 2, 0.5), path,
                (origin, whisker, distance) -> whisker.z > 0.5);
        assertTrue(direction.x < -0.99);
        assertEquals(0.0, direction.z, 0.001);
    }

    @Test
    public void fifteenTicksWithoutProgressStartsRecovery() {
        PurePursuitSteering steering = new PurePursuitSteering();
        List<BlockPos> path = List.of(new BlockPos(0, 2, 0), new BlockPos(0, 2, 5));
        Vec3 position = new Vec3(0.5, 2, 0.5);
        Vec3 direction = Vec3.ZERO;
        for (int tick = 0; tick <= PurePursuitSteering.STUCK_THRESHOLD_TICKS; tick++) {
            direction = steering.steer(position, path, (origin, whisker, distance) -> false);
        }
        assertTrue(steering.recoveryTicks() > 0);
        assertTrue(Math.abs(direction.x) > 0.99);
    }
}
