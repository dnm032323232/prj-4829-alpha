package com.povrax.aicompanion.navigation.aquatic;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AquaticContextTest {
    @Test
    public void constantsUseTwentyTickMovementModel() {
        assertEquals(20.0 / 2.20, AquaticContext.SWIM_ONE_BLOCK_COST, 0.0);
        assertEquals(20.0 / 5.612, AquaticContext.SPRINT_SWIM_COST, 0.0);
        assertEquals(1.5F, AquaticContext.WALL_ADJACENT_PENALTY, 0.0F);
        assertEquals(2.0F, AquaticContext.SHORE_EXIT_COST, 0.0F);
        assertEquals(0.09, AquaticContext.NON_SPRINT_HORIZONTAL_SPEED, 0.0);
        assertEquals(0.06, AquaticContext.NEAR_HORIZONTAL_SPEED, 0.0);
        assertEquals(0.18, AquaticContext.SPRINT_SWIM_MAX_SPEED, 0.0);
        assertEquals(0.16, AquaticContext.VERTICAL_SWIM_SPEED, 0.0);
        assertEquals(AquaticContext.SWIM_ONE_BLOCK_COST, AquaticContext.movementCost(false), 0.0);
        assertEquals(AquaticContext.SPRINT_SWIM_COST, AquaticContext.movementCost(true), 0.0);
    }

    @Test
    public void swimBoxIsCenteredSixTenthsCube() {
        AABB box = AquaticContext.swimBox(new BlockPos(2, 64, -3));
        assertEquals(0.6, box.maxX - box.minX, 0.000001);
        assertEquals(0.6, box.maxY - box.minY, 0.000001);
        assertEquals(0.6, box.maxZ - box.minZ, 0.000001);
        assertEquals(2.2, box.minX, 0.000001);
        assertEquals(2.8, box.maxX, 0.000001);
        assertEquals(64.2, box.minY, 0.000001);
        assertEquals(64.8, box.maxY, 0.000001);
    }

    @Test
    public void swimmableRequiresWaterClearanceFitAndSafety() {
        BlockPos pos = new BlockPos(0, 64, 0);
        FakeAccess access = new FakeAccess(pos);
        assertTrue(AquaticContext.isSwimmable(access, pos));
        access.clear.remove(pos);
        assertFalse(AquaticContext.isSwimmable(access, pos));
        access.clear.add(pos);
        access.fitted.remove(pos);
        assertFalse(AquaticContext.isSwimmable(access, pos));
        access.fitted.add(pos);
        access.bubbles.add(pos);
        assertFalse(AquaticContext.isSwimmable(access, pos));
        access.bubbles.remove(pos);
        access.hazards.add(pos);
        assertFalse(AquaticContext.isSwimmable(access, pos));
    }

    @Test
    public void openSurfaceNeedsWaterBelowAndTwoClearAirBlocks() {
        BlockPos surface = new BlockPos(0, 64, 0), below = surface.below();
        FakeAccess access = new FakeAccess(surface, below);
        access.clear.add(surface.above());
        access.clear.add(surface.above(2));
        assertTrue(AquaticContext.isOpenWaterSurface(access, surface));
        access.water.remove(below);
        assertFalse(AquaticContext.isOpenWaterSurface(access, surface));
        access.water.add(below);
        access.clear.remove(surface.above(2));
        assertFalse(AquaticContext.isOpenWaterSurface(access, surface));
    }

    @Test
    public void openSurfaceRejectsSolidStateEvenWhenFakeClearanceIsSet() {
        BlockPos surface = new BlockPos(0, 64, 0), below = surface.below();
        FakeAccess access = new FakeAccess(surface, below);
        access.clear.add(surface.above()); access.clear.add(surface.above(2)); access.nonAir.add(surface.above());
        assertFalse(AquaticContext.isOpenWaterSurface(access, surface));
    }

    @Test
    public void shoreExitAcceptsOpenAndOneBlockTunnelDestinations() {
        BlockPos water = new BlockPos(0, 64, 0), same = water.east(), raised = same.above();
        FakeAccess access = new FakeAccess(water);
        access.addShore(same);
        access.addShore(raised);
        assertTrue(AquaticContext.isSupportedShoreExit(access, water, same));
        assertTrue(AquaticContext.isSupportedShoreExit(access, water, raised));
        assertFalse(AquaticContext.isSupportedShoreExit(access, water, raised.above()));
        access.solid.remove(same.below());
        assertFalse(AquaticContext.isSupportedShoreExit(access, same));
        access.solid.add(same.below());
        access.clear.remove(same.above());
        assertTrue(AquaticContext.isSupportedShoreExit(access, same));
        assertTrue(AquaticContext.isSupportedDryTunnel(access, same));
        access.clear.add(same.above());
        assertTrue(AquaticContext.isSupportedShoreExit(access, same));
        assertFalse(AquaticContext.isSupportedDryTunnel(access, same));
    }

    @Test
    public void targetClassificationUsesFeetAndBelowWater() {
        BlockPos feet = new BlockPos(0, 64, 0);
        assertTrue(AquaticContext.hasShoreWater(feet, pos -> pos.equals(feet.below())));
        assertTrue(AquaticContext.isTargetOnDryLand(false, false, false));
        assertFalse(AquaticContext.isTargetOnDryLand(false, false, true));
        assertTrue(AquaticContext.isTargetInWater(false, false, true));
        assertTrue(AquaticContext.isTargetUnderwater(false, false, true));
        assertFalse(AquaticContext.isTargetUnderwater(true, false, true));
        assertTrue(AquaticContext.isTargetUnderwater(false, true, false));
    }

    private static final class FakeAccess implements AquaticContext.Access {
        private final Set<BlockPos> water = new HashSet<>(), clear = new HashSet<>(), fitted = new HashSet<>();
        private final Set<BlockPos> bubbles = new HashSet<>(), hazards = new HashSet<>(), solid = new HashSet<>(), nonAir = new HashSet<>();

        private FakeAccess(BlockPos... nodes) {
            for (BlockPos pos : nodes) {
                water.add(pos);
                clear.add(pos);
                fitted.add(pos);
            }
        }

        private void addShore(BlockPos pos) {
            clear.add(pos);
            clear.add(pos.above());
            solid.add(pos.below());
        }

        @Override public BlockState stateAt(BlockPos pos) { return nonAir.contains(pos) ? Blocks.STONE.defaultBlockState() : null; }
        @Override public boolean isLoaded(BlockPos pos) { return true; }
        @Override public boolean waterAt(BlockPos pos) { return water.contains(pos); }
        @Override public boolean clearAt(BlockPos pos) { return clear.contains(pos); }
        @Override public boolean fitsSwimBox(BlockPos pos) { return fitted.contains(pos); }
        @Override public boolean downwardBubbleAt(BlockPos pos) { return bubbles.contains(pos); }
        @Override public boolean magmaHazardAt(BlockPos pos) { return hazards.contains(pos); }
        @Override public boolean solidAt(BlockPos pos) { return solid.contains(pos); }
    }
}
