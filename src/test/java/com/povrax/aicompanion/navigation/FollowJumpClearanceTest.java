package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import org.junit.Test;

import java.util.Set;
import java.util.function.Predicate;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowJumpClearanceTest {
    @Test
    public void risingStepIgnoresOriginCeilingWhenTargetHasTwoBlocksClear() {
        BlockPos origin = new BlockPos(0, 64, 0);
        BlockPos target = origin.offset(1, 1, 0);
        Set<BlockPos> collisions = Set.of(origin.above(2));
        Predicate<BlockPos> collision = collisions::contains;
        boolean rising = FollowJumpClearance.isRisingStep(64.0, target, false);
        assertTrue(rising);
        assertFalse(FollowJumpClearance.isCeilingGuardActive(rising, true, target, collision));
    }

    @Test
    public void risingStepRemainsBlockedByEitherTargetClearanceBlock() {
        BlockPos target = new BlockPos(1, 65, 0);
        assertTrue(FollowJumpClearance.isCeilingGuardActive(true, false, target,
                pos -> pos.equals(target.above())));
        assertTrue(FollowJumpClearance.isCeilingGuardActive(true, false, target,
                pos -> pos.equals(target.above(2))));
        assertFalse(FollowJumpClearance.isCeilingGuardActive(true, true, target, pos -> false));
    }

    @Test
    public void flatStepRetainsOriginCeilingGuardAndCollisionJumpUsesTargetPolicy() {
        BlockPos origin = new BlockPos(0, 64, 0);
        BlockPos next = origin.offset(1, 0, 0);
        assertFalse(FollowJumpClearance.isRisingStep(64.0, next, false));
        assertTrue(FollowJumpClearance.isCeilingGuardActive(false, true, next, pos -> false));
        assertTrue(FollowJumpClearance.isRisingStep(64.0, next, true));
        assertEquals(next, FollowJumpClearance.targetStep(origin, next,
                next.getBottomCenter().subtract(origin.getBottomCenter()), true));
    }
}
