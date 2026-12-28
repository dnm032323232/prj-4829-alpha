package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import org.junit.Test;

import java.util.Set;

import static org.junit.Assert.assertEquals;

public class AStarMovementCostsTest {
    @Test
    public void exactTwentyTpsTableIsPreserved() {
        assertEquals(20.0 / 4.317, AStarMovementCosts.WALK_ONE_BLOCK, 0.0);
        assertEquals(20.0 / 5.612, AStarMovementCosts.SPRINT_ONE_BLOCK, 0.0);
        assertEquals(20.0 / 2.20, AStarMovementCosts.WALK_IN_WATER, 0.0);
        assertEquals(20.0 / 2.86, AStarMovementCosts.SWIM_SPRINT, 0.0);
        assertEquals(20.0 / 2.35, AStarMovementCosts.LADDER_UP, 0.0);
        assertEquals(20.0 / 3.00, AStarMovementCosts.LADDER_DOWN, 0.0);
        assertEquals(20.0 / 1.30, AStarMovementCosts.SNEAK_ONE_BLOCK, 0.0);
        assertEquals(AStarMovementCosts.WALK_ONE_BLOCK * 0.8,
                AStarMovementCosts.WALK_OFF_EDGE, 0.0);
        assertEquals(2.0, AStarMovementCosts.JUMP_PENALTY, 0.0);
    }

    @Test
    public void distanceToTicksMatchesTheSuppliedDecayingIntegral() {
        assertEquals(0.0, AStarMovementCosts.distanceToTicks(0.0), 0.0);
        assertEquals(3.071002418107766, AStarMovementCosts.distanceToTicks(0.25), 1.0E-12);
        assertEquals(6.234399666206506, AStarMovementCosts.distanceToTicks(1.25), 1.0E-12);
        assertEquals(3.1633972480987396, AStarMovementCosts.JUMP_ONE_BLOCK, 1.0E-12);
    }

    @Test
    public void movementKindsSelectTheirExactCosts() {
        BlockPos from = new BlockPos(0, 2, 0);
        BlockPos flat = new BlockPos(1, 2, 0);
        assertEquals(AStarMovementCosts.WALK_ONE_BLOCK,
                AStarMovementCosts.cost(from, flat), 0.0);
        assertEquals(AStarMovementCosts.SPRINT_ONE_BLOCK,
                AStarMovementCosts.cost(null, from, flat, true), 0.0);

        BlockPos up = new BlockPos(1, 3, 0);
        assertEquals(AStarMovementCosts.WALK_ONE_BLOCK + AStarMovementCosts.JUMP_ONE_BLOCK
                        + AStarMovementCosts.JUMP_PENALTY,
                AStarMovementCosts.cost(from, up), 0.0);
        BlockPos down = new BlockPos(1, 1, 0);
        assertEquals(AStarMovementCosts.WALK_OFF_EDGE + AStarMovementCosts.distanceToTicks(1.0),
                AStarMovementCosts.cost(from, down), 0.0);
    }

    @Test
    public void snapshotSelectsWaterClimbableAndMagmaCosts() {
        BlockPos from = new BlockPos(0, 2, 0);
        BlockPos flat = new BlockPos(1, 2, 0);
        AStarMovementCosts.Snapshot water = new AStarMovementCosts.Snapshot(
                Set.of(from, flat), Set.of(), Set.of(), Set.of(from, flat));
        assertEquals(AStarMovementCosts.WALK_IN_WATER,
                AStarMovementCosts.cost(water, from, flat), 0.0);
        assertEquals(AStarMovementCosts.SWIM_SPRINT,
                AStarMovementCosts.cost(water, from, flat, true), 0.0);

        BlockPos up = new BlockPos(0, 3, 0);
        AStarMovementCosts.Snapshot ladder = new AStarMovementCosts.Snapshot(
                Set.of(from, up), Set.of(), Set.of(), Set.of(), Set.of(from), Set.of());
        assertEquals(AStarMovementCosts.LADDER_UP,
                AStarMovementCosts.cost(ladder, from, up), 0.0);

        AStarMovementCosts.Snapshot magma = new AStarMovementCosts.Snapshot(
                Set.of(from, flat), Set.of(), Set.of(), Set.of(), Set.of(), Set.of(from));
        assertEquals(AStarMovementCosts.SNEAK_ONE_BLOCK,
                AStarMovementCosts.cost(magma, from, flat), 0.0);
    }
}
