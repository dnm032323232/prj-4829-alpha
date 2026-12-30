package com.povrax.aicompanion.navigation.parkour;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.*;

public class SprintJumpSimulatorTest {
    @Test
    public void constantsApexAndRunupSpeedBoundaries() {
        assertEquals(-0.08, SprintJumpSimulator.GRAVITY, 0.0);
        assertEquals(0.98, SprintJumpSimulator.VERTICAL_AIR_DRAG, 0.0);
        assertEquals(0.91, SprintJumpSimulator.HORIZONTAL_AIR_DRAG, 0.0);
        assertEquals(0.546, SprintJumpSimulator.GROUND_FRICTION, 0.0);
        assertEquals(0.42, SprintJumpSimulator.JUMP_VELOCITY, 0.0);
        assertEquals(0.20, SprintJumpSimulator.SPRINT_BOOST, 0.0);
        BlockPos from = new BlockPos(0, 64, 0);
        AABB apex = SprintJumpSimulator.apexBox(from, 64.0);
        assertEquals(65.25, apex.minY, 0.0001);
        assertEquals(67.05, apex.maxY, 0.0001);
        assertEquals(new Vec3(0.5, 64.0, 0.5),
                SprintJumpSimulator.takeOffEdge(from, 64.0, new Vec3(1.0, 0.0, 0.0)));
        assertEquals(0.30, SprintJumpSimulator.initialHorizontalSpeed(0), 0.0001);
        assertEquals(0.4546, SprintJumpSimulator.initialHorizontalSpeed(1), 0.0001);
        assertEquals(0.5390116, SprintJumpSimulator.initialHorizontalSpeed(2), 0.0001);
        assertEquals(0.5851003336, SprintJumpSimulator.initialHorizontalSpeed(3), 0.0001);
        assertTrue(Double.isNaN(SprintJumpSimulator.initialHorizontalSpeed(-1)));
        assertTrue(Double.isNaN(SprintJumpSimulator.initialHorizontalSpeed(4)));
    }

    @Test
    public void gapOneFlatDescendingAndAscendingJump() {
        World flat = new World(2, 0);
        ParkourJumpPolicy.Rule flatRule = ParkourJumpPolicy.evaluate(1, 0, false, true, 0, false, true, true);
        SprintJumpSimulator.SimulationResult result = SprintJumpSimulator.simulate(
                flat, flat.from, flat.to, 64.0, 64.0, flatRule);
        assertTrue(result.safe());
        assertEquals(0, result.runUpTicks());
        assertEquals(new Vec3(2.5, 64.0, 0.5), result.landingCenter());
        assertEquals(-90.0F, result.yaw(), 0.001F);
        for (int dy = -1; dy >= -3; dy--) {
            World descending = new World(2, dy);
            ParkourJumpPolicy.Rule rule = ParkourJumpPolicy.evaluate(1, dy, false, true, 0, false, true, true);
            assertTrue(SprintJumpSimulator.simulate(descending, descending.from, descending.to,
                    64.0, 64.0 + dy, rule).safe());
        }
        World ascending = new World(2, 1);
        ascending.runway(1, 1, 0);
        ParkourJumpPolicy.Rule up = ParkourJumpPolicy.evaluate(1, 1, false, true, 1, false, true, true);
        SprintJumpSimulator.SimulationResult jump = SprintJumpSimulator.simulate(ascending,
                ascending.from, ascending.to, 64.0, 65.0, up);
        assertTrue(jump.safe());
        assertEquals(1, jump.runUpTicks());
    }

    @Test
    public void gapTwoAndThreeSelectBoundedSafeRunup() {
        World two = new World(3, 0);
        two.runway(1, 1, 0);
        ParkourJumpPolicy.Rule twoRule = ParkourJumpPolicy.evaluate(2, 0, false, true, 1, false, true, true);
        SprintJumpSimulator.SimulationResult twoResult = SprintJumpSimulator.simulate(two,
                two.from, two.to, 64.0, 64.0, twoRule);
        assertTrue(twoResult.safe());
        assertEquals(1, twoResult.runUpTicks());
        World up = new World(3, 1);
        up.runway(2, 1, 0);
        ParkourJumpPolicy.Rule upRule = ParkourJumpPolicy.evaluate(2, 1, false, true, 2, false, true, true);
        assertTrue(SprintJumpSimulator.simulate(up, up.from, up.to, 64.0, 65.0, upRule).safe());
        World three = new World(4, 0);
        three.runway(3, 1, 0);
        ParkourJumpPolicy.Rule threeRule = ParkourJumpPolicy.evaluate(3, 0, false, true, 3, false, true, true);
        SprintJumpSimulator.SimulationResult threeResult = SprintJumpSimulator.simulate(three,
                three.from, three.to, 64.0, 64.0, threeRule);
        assertTrue(threeResult.safe());
        assertEquals(3, threeResult.runUpTicks());
        for (int dy = -1; dy >= -3; dy--) {
            World descending = new World(4, dy);
            descending.runway(2, 1, 0);
            ParkourJumpPolicy.Rule rule = ParkourJumpPolicy.evaluate(3, dy, false, true, 2, false, true, true);
            assertTrue(SprintJumpSimulator.simulate(descending, descending.from, descending.to,
                    64.0, 64.0 + dy, rule).safe());
        }
    }

    @Test
    public void gapFourRequiresThreeTickWideSafeLanding() {
        World world = new World(5, -1);
        world.runway(3, 1, 0);
        world.platform(world.to.east());
        ParkourJumpPolicy.Rule rule = ParkourJumpPolicy.evaluate(4, -1, false, true, 3, false, true, true);
        SprintJumpSimulator.SimulationResult result = SprintJumpSimulator.simulate(world,
                world.from, world.to, 64.0, 63.0, rule);
        assertTrue(result.safe());
        assertEquals(3, result.runUpTicks());
        assertFalse(result.narrowLanding());
        World noRunway = new World(5, -1);
        assertFalse(SprintJumpSimulator.simulate(noRunway, noRunway.from, noRunway.to,
                64.0, 63.0, rule).safe());
    }

    @Test
    public void runwayObstaclesHazardsAndNarrowPillarsAreRejected() {
        World noRunway = new World(4, 0);
        assertEquals(0, SprintJumpSimulator.runwayTicks(noRunway, noRunway.from, noRunway.to, 64.0));
        assertFalse(SprintJumpSimulator.simulate(noRunway, noRunway.from, noRunway.to,
                64.0, 64.0, null).safe());
        World blocked = new World(2, 0);
        blocked.obstacles.add(new BlockPos(1, 64, 0));
        ParkourJumpPolicy.Rule rule = ParkourJumpPolicy.evaluate(1, 0, false, true, 0, false, true, true);
        assertFalse(SprintJumpSimulator.simulate(blocked, blocked.from, blocked.to,
                64.0, 64.0, rule).safe());
        World hazard = new World(2, 0);
        hazard.hazards.add(hazard.to);
        assertFalse(SprintJumpSimulator.simulate(hazard, hazard.from, hazard.to,
                64.0, 64.0, rule).safe());
        World pillar = new World(2, 0);
        assertTrue(SprintJumpSimulator.narrowLanding(pillar, pillar.from, pillar.to, 64.0));
        pillar.platform(pillar.to.east());
        assertFalse(SprintJumpSimulator.narrowLanding(pillar, pillar.from, pillar.to, 64.0));
    }

    @Test
    public void diagonalZeroRunwayPillarCannotUseBackstep() {
        World world = new World(new BlockPos(0, 64, 0), new BlockPos(2, 65, 1));
        world.platform(new BlockPos(-1, 64, -1));
        assertEquals(0, SprintJumpSimulator.runwayTicks(world, world.from, world.to, 64.0));
        assertTrue(SprintJumpSimulator.backstepAvailable(world, world.from, world.to, 64.0));
        ParkourJumpPolicy.Rule oneTick = new ParkourJumpPolicy.Rule(true, 1, 1, false, false,
                ParkourJumpPolicy.STANDARD_MALUS);
        SprintJumpSimulator.SimulationResult result = SprintJumpSimulator.simulate(world, world.from, world.to,
                64.0, 65.0, oneTick);
        assertFalse(result.safe());
        assertFalse(result.needsBackstep());
    }

    private static final class World implements SprintJumpSimulator.Collision {
        final BlockPos from;
        final BlockPos to;
        final Set<BlockPos> solid = new HashSet<>();
        final Set<BlockPos> obstacles = new HashSet<>();
        final Set<BlockPos> hazards = new HashSet<>();

        World(int distance, int dy) {
            this(new BlockPos(0, 64, 0), new BlockPos(distance, 64 + dy, 0));
        }

        World(BlockPos from, BlockPos to) {
            this.from = from;
            this.to = to;
            platform(from);
            platform(to);
        }

        void platform(BlockPos node) {
            solid.add(node.below());
        }

        void runway(int count, int dx, int dz) {
            for (int i = 1; i <= count; i++) platform(from.offset(-dx * i, 0, -dz * i));
        }

        @Override public boolean clear(BlockPos pos) {
            return !solid.contains(pos) && !obstacles.contains(pos);
        }

        @Override public boolean solid(BlockPos pos) {
            return solid.contains(pos);
        }

        @Override public double topY(BlockPos pos) {
            return solid.contains(pos) ? pos.getY() + 1.0 : Double.NaN;
        }

        @Override public boolean collides(AABB box) {
            for (BlockPos pos : obstacles) if (box.intersects(new AABB(pos))) return true;
            return false;
        }

        @Override public boolean water(BlockPos pos) {
            return false;
        }

        @Override public boolean hazard(BlockPos pos) {
            return hazards.contains(pos);
        }
    }
}
