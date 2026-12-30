package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import org.junit.Test;

import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WaterSurfaceFinderTest {
    @Test
    public void surfaceRequiresWaterBelowAndTwoClearAirBlocks() {
        BlockPos water = new BlockPos(0, 64, 0);
        Set<BlockPos> waterPositions = Set.of(water, water.below());
        Set<BlockPos> clear = Set.of(water.above(), water.above(2));

        assertTrue(WaterSurfaceFinder.isOpenSurface(water, waterPositions::contains, clear::contains));
        assertFalse(WaterSurfaceFinder.isOpenSurface(water, Set.of(water)::contains, clear::contains));
        assertFalse(WaterSurfaceFinder.isOpenSurface(water, waterPositions::contains,
                pos -> !pos.equals(water.above())));
        assertFalse(WaterSurfaceFinder.isOpenSurface(water, waterPositions::contains,
                pos -> !pos.equals(water.above(2))));
        assertFalse(WaterSurfaceFinder.isOpenSurface(water,
                Set.of(water, water.below(), water.above(2))::contains, clear::contains));
    }

    @Test
    public void clearColumnRejectsAnyGapBeforeTheSurface() {
        BlockPos start = new BlockPos(0, 64, 0);
        BlockPos surface = start.above(2);
        assertTrue(WaterSurfaceFinder.isClearColumn(start, surface.getY(),
                Set.of(start, start.above(), surface)::contains));
        assertFalse(WaterSurfaceFinder.isClearColumn(start, surface.getY(),
                Set.of(start, surface)::contains));
        assertFalse(WaterSurfaceFinder.isClearColumn(start, start.getY() - 1, pos -> true));
    }

    @Test
    public void scanBandUsesSixDownEighteenUpAndBuildHeightClamps() {
        int[] band = WaterSurfaceFinder.scanBand(-64, 320, 64);
        assertEquals(58, band[0]);
        assertEquals(82, band[1]);
        band = WaterSurfaceFinder.scanBand(-64, 320, -64);
        assertEquals(-64, band[0]);
        assertEquals(-46, band[1]);
        band = WaterSurfaceFinder.scanBand(-64, 320, 319);
        assertEquals(313, band[0]);
        assertEquals(319, band[1]);
        assertEquals(6, WaterSurfaceFinder.SCAN_DOWN);
        assertEquals(18, WaterSurfaceFinder.SCAN_UP);
    }

    @Test
    public void waterAboveOrSealedCeilingIsNotAnOpenSurface() {
        BlockPos water = new BlockPos(0, 64, 0);
        Set<BlockPos> waterPositions = Set.of(water, water.below(), water.above());
        Set<BlockPos> clear = Set.of(water.above(), water.above(2));

        assertFalse(WaterSurfaceFinder.isOpenSurface(water, waterPositions::contains, clear::contains));
        assertFalse(WaterSurfaceFinder.isOpenSurface(water, Set.of(water, water.below())::contains,
                pos -> !pos.equals(water.above())));
    }
}
