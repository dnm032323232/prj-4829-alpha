package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;


import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowAirEscapeTest {
    @Test
    public void caveCandidatesCoverNegativeFourToPositiveTwoVerticalRange() {
        BlockPos eye = new BlockPos(0, 64, 0);
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxZ = Integer.MIN_VALUE;
        int count = 0;
        for (BlockPos pos : FollowAirEscape.candidates(eye)) {
            minX = Math.min(minX, pos.getX()); maxX = Math.max(maxX, pos.getX());
            minY = Math.min(minY, pos.getY()); maxY = Math.max(maxY, pos.getY());
            minZ = Math.min(minZ, pos.getZ()); maxZ = Math.max(maxZ, pos.getZ());
            count++;
        }
        assertEquals(-12, minX);
        assertEquals(12, maxX);
        assertEquals(60, minY);
        assertEquals(66, maxY);
        assertEquals(-12, minZ);
        assertEquals(12, maxZ);
        assertEquals(25 * 7 * 25, count);
    }

    @Test
    public void escapeInputKeepsDownwardSpeedButControlsUpwardAscent() {
        Vec3 self = new Vec3(0.5, 64.0, 0.5);
        FollowAirEscape.EscapeInput down = FollowAirEscape.input(self, new BlockPos(2, 60, 0));
        assertEquals(Pose.SWIMMING, down.pose());
        assertTrue(down.sprinting());
        assertEquals(1.0F, down.forward(), 0.0F);
        assertEquals(-3.5, down.direction().y, 0.0);
        assertEquals(-0.22, down.verticalSpeed(), 0.000001);

        FollowAirEscape.EscapeInput up = FollowAirEscape.input(self, new BlockPos(0, 67, 0));
        assertFalse(up.sprinting());
        assertEquals(0.0F, up.forward(), 0.0F);
        assertEquals(0.16, up.verticalSpeed(), 0.000001);

        FollowAirEscape.EscapeInput diagonalUp = FollowAirEscape.input(self, new BlockPos(2, 67, 0));
        assertFalse(diagonalUp.sprinting());
        assertEquals(1.0F, diagonalUp.forward(), 0.0F);
        assertEquals(0.16, diagonalUp.verticalSpeed(), 0.000001);
    }
}
