package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowThinRouteTest {
    private static final BlockPos NODE = new BlockPos(0, 64, 0);
    private static final ToDoubleFunction<BlockPos> FULL_BLOCK_TOP = pos -> pos.getY() + 1.0;

    @Test
    public void sideDropMustExceedOneAndHalfBlocks() {
        Set<BlockPos> ground = groundAroundNode();
        Predicate<BlockPos> collision = ground::contains;
        assertFalse(FollowThinRoute.hasThinSideGround(NODE, 64.0, collision, FULL_BLOCK_TOP));
        ground.remove(NODE.east().below());
        ground.add(NODE.east().below(2));
        assertFalse(FollowThinRoute.hasThinSideGround(NODE, 64.0, collision, FULL_BLOCK_TOP));
        ground.remove(NODE.east().below(2));
        ground.add(NODE.east().below(3));
        assertTrue(FollowThinRoute.hasThinSideGround(NODE, 64.0, collision, FULL_BLOCK_TOP));
    }

    @Test
    public void gapAndExactThresholdAreDistinguished() {
        Set<BlockPos> ground = groundAroundNode();
        ground.remove(NODE.east().below());
        assertTrue(FollowThinRoute.hasThinSideGround(NODE, 64.0, ground::contains, FULL_BLOCK_TOP));
        ground.add(NODE.east().below());
        ToDoubleFunction<BlockPos> lowSlab = pos -> pos.equals(NODE.east().below()) ? 62.5 : FULL_BLOCK_TOP.applyAsDouble(pos);
        assertFalse(FollowThinRoute.hasThinSideGround(NODE, 64.0, ground::contains, lowSlab));
    }

    @Test
    public void thinRouteMalusIsPositiveAndDoesNotAccumulate() {
        assertEquals(3.0F, FollowThinRoute.transitionMalus(0.0F, 0.0F), 0.0F);
        assertEquals(3.0F, FollowThinRoute.transitionMalus(3.0F, 0.0F), 0.0F);
        assertEquals(7.0F, FollowThinRoute.transitionMalus(4.0F, 4.0F), 0.0F);
    }

    private static Set<BlockPos> groundAroundNode() {
        Set<BlockPos> ground = new HashSet<>();
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            ground.add(NODE.relative(direction).below());
        }
        return ground;
    }
}
