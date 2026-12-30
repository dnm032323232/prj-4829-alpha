package com.povrax.aicompanion.navigation.parkour;

import net.minecraft.core.BlockPos;
import org.junit.Test;

import static org.junit.Assert.*;

public class ParkourJumpPolicyTest {
    @Test
    public void groundingDistanceAndDiagonalClassification() {
        assertTrue(ParkourGraphEdges.canEvaluate(true, false));
        assertFalse(ParkourGraphEdges.canEvaluate(false, false));
        assertFalse(ParkourGraphEdges.canEvaluate(true, true));
        BlockPos from = new BlockPos(0, 64, 0);
        assertEquals(0, ParkourJumpPolicy.gapFor(from, from.east()));
        assertEquals(1, ParkourJumpPolicy.gapFor(from, new BlockPos(2, 64, 0)));
        assertEquals(2, ParkourJumpPolicy.gapFor(from, new BlockPos(3, 64, 0)));
        assertEquals(3, ParkourJumpPolicy.gapFor(from, new BlockPos(4, 64, 0)));
        assertEquals(4, ParkourJumpPolicy.gapFor(from, new BlockPos(5, 64, 0)));
        assertEquals(1, ParkourJumpPolicy.gapFor(from, new BlockPos(1, 64, 1)));
        assertTrue(ParkourJumpPolicy.isDiagonal(1, 1));
        assertTrue(ParkourJumpPolicy.isDiagonal(2, 1));
        assertTrue(ParkourJumpPolicy.isDiagonal(1, 2));
        assertTrue(ParkourJumpPolicy.isDiagonal(2, 2));
        assertTrue(ParkourJumpPolicy.isDiagonal(-3, 2));
        assertTrue(ParkourJumpPolicy.isDiagonal(2, -3));
        assertFalse(ParkourJumpPolicy.isDiagonal(3, 3));
        assertTrue(ParkourJumpPolicy.isParkourDistance(from, new BlockPos(2, 64, 0)));
        assertTrue(ParkourJumpPolicy.isParkourDistance(from, new BlockPos(1, 64, 1)));
        assertFalse(ParkourJumpPolicy.isParkourDistance(from, from.east()));
    }

    @Test
    public void everyApprovedDiagonalFamilySupportsEverySign() {
        int[][] families = {{1, 1}, {2, 1}, {1, 2}, {2, 2}, {3, 2}, {2, 3}};
        for (int[] family : families) {
            for (int signX : new int[]{-1, 1}) {
                for (int signZ : new int[]{-1, 1}) {
                    assertTrue(ParkourJumpPolicy.isDiagonal(signX * family[0], signZ * family[1]));
                }
            }
        }
    }

    @Test
    public void gapZeroUsesWalkStepAndRejectsExcessRise() {
        ParkourJumpPolicy.Rule rule = ParkourJumpPolicy.evaluate(0, 1.25, false, true, 0, false, true, true);
        assertTrue(rule.allowed());
        assertEquals(0.0F, rule.malus(), 0.0F);
        assertTrue(ParkourJumpPolicy.allowsRunUp(rule, 0));
        assertFalse(ParkourJumpPolicy.allowsRunUp(rule, 1));
        assertTrue(ParkourJumpPolicy.walksOff(0, -1));
        assertFalse(ParkourJumpPolicy.walksOff(0, 0));
        assertTrue(ParkourJumpPolicy.evaluate(0, -1, false, true, 0, false, true, true).allowed());
        assertFalse(ParkourJumpPolicy.evaluate(0, 1.250001, false, true, 0, false, true, true).allowed());
        assertFalse(ParkourJumpPolicy.evaluate(0, 1.5, false, true, 0, false, true, true).allowed());
        assertFalse(ParkourJumpPolicy.evaluate(0, -3.01, false, true, 0, false, true, true).allowed());
    }

    @Test
    public void gapOneRequiresRunupOnlyForAscendingJump() {
        ParkourJumpPolicy.Rule flat = ParkourJumpPolicy.evaluate(1, 0, false, true, 0, false, true, false);
        assertTrue(flat.allowed());
        assertTrue(ParkourJumpPolicy.allowsRunUp(flat, 0));
        assertFalse(ParkourJumpPolicy.allowsRunUp(flat, 1));
        ParkourJumpPolicy.Rule up = ParkourJumpPolicy.evaluate(1, 1, false, true, 1, false, true, true);
        assertTrue(up.allowed());
        assertEquals(ParkourJumpPolicy.HARD_MALUS, up.malus(), 0.0F);
        assertTrue(ParkourJumpPolicy.allowsRunUp(up, 1));
        assertTrue(ParkourJumpPolicy.allowsRunUp(up, 2));
        assertFalse(ParkourJumpPolicy.allowsRunUp(up, 0));
        assertFalse(ParkourJumpPolicy.evaluate(1, 1, false, true, 0, false, true, true).allowed());
        for (int dy = -1; dy >= -3; dy--) {
            assertTrue(ParkourJumpPolicy.evaluate(1, dy, false, true, 0, false, true, true).allowed());
        }
        assertFalse(ParkourJumpPolicy.evaluate(1, -4, false, true, 0, false, true, true).allowed());
        assertFalse(ParkourJumpPolicy.evaluate(1, 0.5, false, true, 1, false, true, true).allowed());
    }

    @Test
    public void gapTwoEnforcesZeroRunupAndAscendingRunway() {
        ParkourJumpPolicy.Rule flat = ParkourJumpPolicy.evaluate(2, 0, false, true, 1, false, true, false);
        assertTrue(flat.allowed());
        assertFalse(ParkourJumpPolicy.allowsRunUp(flat, 0));
        assertTrue(ParkourJumpPolicy.allowsRunUp(flat, 1));
        ParkourJumpPolicy.Rule zero = ParkourJumpPolicy.evaluate(2, 0, false, true, 0, false, true, true);
        assertTrue(zero.allowed());
        assertTrue(ParkourJumpPolicy.allowsRunUp(zero, 0));
        assertFalse(ParkourJumpPolicy.evaluate(2, 0, false, true, 0, false, true, false).allowed());
        ParkourJumpPolicy.Rule up = ParkourJumpPolicy.evaluate(2, 1, false, true, 2, false, true, true);
        assertTrue(up.allowed());
        assertTrue(ParkourJumpPolicy.allowsRunUp(up, 2));
        assertTrue(ParkourJumpPolicy.allowsRunUp(up, 3));
        assertFalse(ParkourJumpPolicy.allowsRunUp(up, 1));
        ParkourJumpPolicy.Rule backstep = ParkourJumpPolicy.evaluate(2, 1, false, true, 1, true, true, true);
        assertTrue(backstep.allowed());
        assertTrue(backstep.needsBackstep());
        assertFalse(ParkourJumpPolicy.evaluate(2, 1, false, true, 0, true, true, true).allowed());
        assertFalse(ParkourJumpPolicy.evaluate(2, 1, false, true, 0, false, false, true).allowed());
        for (int dy = -1; dy >= -3; dy--) {
            assertTrue(ParkourJumpPolicy.evaluate(2, dy, false, true, 1, false, true, true).allowed());
        }
    }

    @Test
    public void gapThreeAndFourEnforceFullRunwayAndLandingShape() {
        ParkourJumpPolicy.Rule flat = ParkourJumpPolicy.evaluate(3, 0, false, true, 3, false, true, true);
        assertTrue(flat.allowed());
        assertTrue(ParkourJumpPolicy.allowsRunUp(flat, 3));
        assertFalse(ParkourJumpPolicy.allowsRunUp(flat, 2));
        assertFalse(ParkourJumpPolicy.evaluate(3, 0, false, true, 2, false, true, true).allowed());
        assertTrue(ParkourJumpPolicy.evaluate(3, 0, false, true, 2, true, true, true).needsBackstep());
        assertFalse(ParkourJumpPolicy.evaluate(3, 1, false, true, 3, false, true, true).allowed());
        assertTrue(ParkourJumpPolicy.evaluate(3, -1, false, true, 2, false, true, true).allowed());
        assertFalse(ParkourJumpPolicy.evaluate(3, -3, false, true, 1, false, true, true).allowed());
        ParkourJumpPolicy.Rule four = ParkourJumpPolicy.evaluate(4, -1, false, true, 3, false, true, true);
        assertTrue(four.allowed());
        assertTrue(ParkourJumpPolicy.allowsRunUp(four, 3));
        assertFalse(ParkourJumpPolicy.evaluate(4, 0, false, true, 3, false, true, true).allowed());
        assertFalse(ParkourJumpPolicy.evaluate(4, -1, false, true, 2, false, true, true).allowed());
        assertFalse(ParkourJumpPolicy.evaluate(4, -1, false, true, 3, false, false, true).allowed());
        assertFalse(ParkourJumpPolicy.evaluate(4, -1, false, true, 3, false, true, false).allowed());
        assertFalse(ParkourJumpPolicy.evaluate(5, -1, false, true, 3, false, true, true).allowed());
    }

    @Test
    public void diagonalsRequireShouldersSimulationAndCorrectMalus() {
        ParkourJumpPolicy.Rule shortDiagonal = ParkourJumpPolicy.evaluateDiagonal(2, 2, 0, true, true);
        assertTrue(shortDiagonal.allowed());
        assertEquals(ParkourJumpPolicy.STANDARD_MALUS, shortDiagonal.malus(), 0.0F);
        assertTrue(ParkourJumpPolicy.allowsRunUp(shortDiagonal, 0));
        assertTrue(ParkourJumpPolicy.allowsRunUp(shortDiagonal, 3));
        assertFalse(ParkourJumpPolicy.allowsRunUp(shortDiagonal, 4));
        assertEquals(ParkourJumpPolicy.HARD_MALUS,
                ParkourJumpPolicy.evaluateDiagonal(3, 2, -1, true, true).malus(), 0.0F);
        ParkourJumpPolicy.Rule ascending = ParkourJumpPolicy.evaluateDiagonal(2, 2, 1, true, true);
        assertTrue(ascending.allowed());
        assertEquals(ParkourJumpPolicy.HARD_MALUS, ascending.malus(), 0.0F);
        assertTrue(ParkourJumpPolicy.evaluateDiagonal(-1, 1, 1, true, true).allowed());
        assertTrue(ParkourJumpPolicy.evaluateDiagonal(2, -1, 1, true, true).allowed());
        assertTrue(ParkourJumpPolicy.evaluateDiagonal(-1, 2, 1, true, true).allowed());
        assertFalse(ParkourJumpPolicy.evaluateDiagonal(3, 2, 1, true, true).allowed());
        assertFalse(ParkourJumpPolicy.evaluateDiagonal(2, -3, 1, true, true).allowed());
        assertFalse(ParkourJumpPolicy.evaluate(0, 1, true, true, 0, false, true, true).allowed());
        assertFalse(ParkourJumpPolicy.evaluate(3, 1, true, true, 0, false, true, true).allowed());
        assertFalse(ParkourJumpPolicy.evaluateDiagonal(2, 2, 1, false, true).allowed());
        assertFalse(ParkourJumpPolicy.evaluateDiagonal(2, 2, -3, true, true).allowed());
        assertFalse(ParkourJumpPolicy.evaluateDiagonal(2, 2, 0, false, true).allowed());
        assertFalse(ParkourJumpPolicy.evaluateDiagonal(2, 2, 0, true, false).allowed());
        assertTrue(ParkourJumpPolicy.evaluateDiagonal(1, 1, 0, true, true).allowed());
        assertFalse(ParkourJumpPolicy.evaluateDiagonal(3, 3, 0, true, true).allowed());
        assertEquals(0.0F, ParkourJumpPolicy.malus(0, 0, false), 0.0F);
        assertEquals(ParkourJumpPolicy.HARD_MALUS, ParkourJumpPolicy.malus(1, 1, false), 0.0F);
    }

    @Test
    public void runwayCanSupplyOnlyOneBackstepTick() {
        assertFalse(ParkourJumpPolicy.allowsBackstep(true, 0, true));
        assertTrue(ParkourJumpPolicy.allowsBackstep(true, 0, false));
        assertTrue(ParkourJumpPolicy.allowsBackstep(true, 1, true));
        assertTrue(ParkourJumpPolicy.allowsBackstep(false, 0, true));
        assertFalse(ParkourJumpPolicy.hasRunway(2, false, 3));
        assertTrue(ParkourJumpPolicy.hasRunway(2, true, 3));
        assertFalse(ParkourJumpPolicy.hasRunway(0, true, 2));
        assertTrue(ParkourJumpPolicy.hasRunway(1, true, 2));
    }
}
