package com.povrax.aicompanion.navigation;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class BoidsSeparationTest {

    @Test
    public void separationUsesOnlyNeighboursInsidePointEightBlocks() {
        Vec3 self = new Vec3(0, 0, 0);
        Vec3 near = new Vec3(0.4, 0, 0);
        Vec3 boundary = new Vec3(BoidsSeparation.SEPARATION_RADIUS, 0, 0);
        Vec3 direction = BoidsSeparation.separation(self, List.of(near, boundary));
        assertTrue(direction.x < -0.99);
        assertEquals(0.0, direction.z, 0.001);
        assertEquals(Vec3.ZERO, BoidsSeparation.separation(self, List.of(boundary)));
    }
}
