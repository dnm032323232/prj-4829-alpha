package com.povrax.aicompanion.navigation;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class HazardEvaluatorTest {
    @Test
    public void dropEdgeRequiresMoreThanTwoBlocks() {
        assertFalse(HazardEvaluator.isNearDropEdge(64.0, 64.0, 63.0, 62.0));
        assertFalse(HazardEvaluator.isNearDropEdge(64.0, 64.0, 64.0, 64.0));
        assertTrue(HazardEvaluator.isNearDropEdge(64.0, 64.0, 63.0, 61.99));
        assertTrue(HazardEvaluator.isNearDropEdge(64.0, 64.0, 64.0, 61.0));
    }

    @Test
    public void shorelineGuardIncludesWaterAndStrictThreeBlockDrops() {
        assertTrue(HazardEvaluator.isNearWaterOrDrop(64.0, true, 64.0));
        assertFalse(HazardEvaluator.isNearWaterOrDrop(64.0, false, 64.0, 63.0));
        assertFalse(HazardEvaluator.isNearWaterOrDrop(64.0, false, 64.0, 61.0));
        assertFalse(HazardEvaluator.isNearWaterOrDrop(64.0, false, 64.0, 61.01));
        assertTrue(HazardEvaluator.isNearWaterOrDrop(64.0, false, 64.0, 60.99));
        assertTrue(HazardEvaluator.isNearWaterOrDrop(64.0, false, Double.NaN));
    }

    @Test
    public void downhillSlopeDetectsLowerNodesAndSteepDescent() {
        assertTrue(HazardEvaluator.isDownhillSlope(64.0, 63, 64.0, 64.0, 64.0));
        assertTrue(HazardEvaluator.isDownhillSlope(64.0, 64, 64.0, 64.0, 62.49));
        assertTrue(HazardEvaluator.isDownhillSlope(64.0, 64, 64.0, 63.2, 62.4));
        assertFalse(HazardEvaluator.isDownhillSlope(64.0, 64, 64.0, 65.0, 63.4));
        assertFalse(HazardEvaluator.isDownhillSlope(64.0, 64, 64.0, 64.0, 62.5));
        assertFalse(HazardEvaluator.isDownhillSlope(64.0, 64, 64.0, 65.0, 66.0));
        assertFalse(HazardEvaluator.isDownhillSlope(64.0, 64, Double.NaN, 62.0));
    }

    @Test
    public void unknownSupportColumnIsConservativeEdge() {
        assertTrue(HazardEvaluator.isNearDropEdge(64.0, Double.NaN));
        assertTrue(HazardEvaluator.isNearDropEdge(Double.NaN, 64.0));
    }
}
