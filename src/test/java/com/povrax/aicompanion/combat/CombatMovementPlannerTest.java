package com.povrax.aicompanion.combat;

import com.povrax.aicompanion.navigation.terrain.TerrainContext;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CombatMovementPlannerTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void sectorSelectionAvoidsThreatsAndBreaksFullSurround() {
        double[] threat = new double[8];
        int[] openness = new int[8];
        Arrays.fill(openness, 0);
        openness[2] = 3;
        threat[0] = 10;
        assertEquals(2, CombatMovementPlanner.selectSector(threat, openness));
        Arrays.fill(openness, 0);
        Arrays.fill(threat, 5);
        threat[3] = 1;
        assertEquals(3, CombatMovementPlanner.selectSector(threat, openness));
    }

    @Test
    public void radialAnglesAndLowHealthBoundaryAreStable() {
        assertEquals(0, CombatMovementPlanner.sector(new Vec3(1, 0, 0)));
        assertEquals(2, CombatMovementPlanner.sector(new Vec3(0, 0, 1)));
        assertEquals(4, CombatMovementPlanner.sector(new Vec3(-1, 0, 0)));
        assertEquals(6, CombatMovementPlanner.sector(new Vec3(0, 0, -1)));
        assertTrue(CombatMovementPlanner.lowHealth(7.0F));
        assertFalse(CombatMovementPlanner.lowHealth(7.01F));
        assertFalse(CombatMovementPlanner.lowHealth(0));
    }

    @Test
    public void complexCombatTargetsRequireThreeDimensionalRouting() {
        assertFalse(CombatMovementPlanner.needs3D(4.5, 0.0, false, false, true, false));
        assertTrue(CombatMovementPlanner.needs3D(4.51, 0.0, false, false, true, false));
        assertTrue(CombatMovementPlanner.needs3D(2.0, 1.0, false, false, true, false));
        assertTrue(CombatMovementPlanner.needs3D(2.0, 0.0, true, false, true, false));
        assertTrue(CombatMovementPlanner.needs3D(2.0, 0.0, false, false, true, true));
    }

    @Test
    public void terrainProbeRejectsPitsAndLowDeadEnds() {
        BlockPos pos = new BlockPos(0, 64, 0);
        BlockPos support = new BlockPos(0, 63, 0);
        BlockPos nowhere = new BlockPos(100, 100, 100);
        assertTrue(CombatMovementPlanner.safePosition(new FakeAccess(support, nowhere), pos));
        assertFalse(CombatMovementPlanner.safePosition(new FakeAccess(nowhere, nowhere), pos));
        assertFalse(CombatMovementPlanner.safePosition(new FakeAccess(support, new BlockPos(0, 66, 0)), pos));
    }

    private static final class FakeAccess implements TerrainContext.Access {
        private final BlockPos support;
        private final BlockPos ceiling;

        private FakeAccess(BlockPos support, BlockPos ceiling) {
            this.support = support;
            this.ceiling = ceiling;
        }

        @Override public boolean isLoaded(BlockPos pos) { return true; }
        @Override public BlockState stateAt(BlockPos pos) {
            return pos.equals(support) || pos.equals(ceiling) ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
        }
        @Override public boolean clearAt(BlockPos pos) { return stateAt(pos).isAir(); }
        @Override public double supportHeight(BlockPos pos) { return stateAt(pos).isAir() ? 0 : 1; }
        @Override public boolean noCollision(AABB box) { return true; }
    }
}
