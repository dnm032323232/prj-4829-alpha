package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class FollowMagmaEscapeTest {
    @Test
    public void shiftIsReleasedOnlyAfterSafeWaterWithoutMagmaOrDownwardBubble() {
        assertTrue(FollowMagmaEscape.shouldHoldShift(true, true));
        assertTrue(FollowMagmaEscape.shouldHoldShift(true, false));
        assertTrue(FollowMagmaEscape.shouldHoldShift(false, false));
        assertFalse(FollowMagmaEscape.shouldHoldShift(false, true));
        assertFalse(FollowMagmaEscape.isSafeEscapeWater(true, true, true, false));
        assertFalse(FollowMagmaEscape.isSafeEscapeWater(true, true, false, true));
        assertFalse(FollowMagmaEscape.isSafeEscapeWater(false, true, false, false));
        assertFalse(FollowMagmaEscape.isSafeEscapeWater(true, false, false, false));
        assertTrue(FollowMagmaEscape.isSafeEscapeWater(true, true, false, false));
    }

    @Test
    public void escapeDestinationUsesNearestSafeOfFourHorizontalWaterCandidates() {
        BlockPos magma = new BlockPos(0, 64, 0);
        BlockPos above = magma.above();
        Set<BlockPos> expected = Set.of(above.north(), above.south(), above.east(), above.west());
        Set<BlockPos> visited = new HashSet<>();
        BlockPos selected = FollowMagmaEscape.escapeDestination(new Vec3(0.5, 65.5, 0.8), magma, pos -> {
            visited.add(pos);
            return pos.equals(above.north()) || pos.equals(above.east());
        });

        assertEquals(expected, visited);
        assertEquals(above.east(), selected);
        assertNull(FollowMagmaEscape.escapeDestination(new Vec3(0.5, 65.5, 0.5), magma, pos -> false));
    }
}
