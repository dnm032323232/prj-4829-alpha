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
    public void unknownSupportColumnIsConservativeEdge() {
        assertTrue(HazardEvaluator.isNearDropEdge(64.0, Double.NaN));
        assertTrue(HazardEvaluator.isNearDropEdge(Double.NaN, 64.0));
    }
}
