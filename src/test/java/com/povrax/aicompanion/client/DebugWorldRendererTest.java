package com.povrax.aicompanion.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DebugWorldRendererTest {
    @Test
    public void arcPredicateCoversStepUpsAndOnlyQualifyingGaps() {
        BlockPos from = new BlockPos(0, 64, 0);
        assertTrue(DebugWorldRenderer.isArcSegment(from, from.above()));
        assertTrue(DebugWorldRenderer.isArcSegment(from, from.east().east()));
        assertTrue(DebugWorldRenderer.isArcSegment(from, from.offset(2, 0, 1)));
        assertFalse(DebugWorldRenderer.isArcSegment(from, from.east()));
        assertFalse(DebugWorldRenderer.isArcSegment(from, from.offset(1, 0, 1)));
        assertFalse(DebugWorldRenderer.isArcSegment(from, from.offset(1, -1, 0)));
    }

    @Test
    public void arcGeometryHasChordEndpointsAndUnitPeak() {
        Vec3 from = new Vec3(1.0, 64.0, 2.0), to = new Vec3(5.0, 66.0, 4.0);
        Vec3 chordMid = from.add(to.subtract(from).scale(0.5));
        assertVector(from, DebugWorldRenderer.arcPoint(from, to, 0.0));
        assertVector(to, DebugWorldRenderer.arcPoint(from, to, 1.0));
        assertVector(chordMid.add(new Vec3(0.0, 1.0, 0.0)), DebugWorldRenderer.arcPoint(from, to, 0.5));
    }

    @Test
    public void arcGeometryClampsOutsideParameters() {
        Vec3 from = Vec3.ZERO, to = new Vec3(2.0, 1.0, 0.0);
        assertVector(from, DebugWorldRenderer.arcPoint(from, to, -1.0));
        assertVector(to, DebugWorldRenderer.arcPoint(from, to, 2.0));
    }

    private static void assertVector(Vec3 expected, Vec3 actual) {
        assertEquals(expected.x, actual.x, 0.000001);
        assertEquals(expected.y, actual.y, 0.000001);
        assertEquals(expected.z, actual.z, 0.000001);
    }
}
