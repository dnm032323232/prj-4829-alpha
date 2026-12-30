package com.povrax.aicompanion.navigation.parkour;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** A validated graph edge and the execution parameters produced by the simulator. */
public record ParkourEdge(BlockPos from, BlockPos to, int gap, double dy, boolean diagonal,
                          double takeOffTopY, double landingTopY, ParkourJumpPolicy.Rule rule,
                          SprintJumpSimulator.SimulationResult simulation) {
    public ParkourEdge {
        from = from.immutable();
        to = to.immutable();
    }

    public float malus() {
        return rule.malus();
    }

    public int runUpTicks() {
        return simulation.runUpTicks();
    }

    public boolean needsBackstep() {
        return simulation.needsBackstep();
    }

    public boolean narrowLanding() {
        return simulation.narrowLanding();
    }

    public float yaw() {
        return simulation.yaw();
    }

    public Vec3 landingCenter() {
        return simulation.landingCenter();
    }

    public Vec3 takeOffCenter() {
        return new Vec3(from.getX() + 0.5, takeOffTopY, from.getZ() + 0.5);
    }

    public double horizontalDistance() {
        return ParkourJumpPolicy.centerDistance(from, to);
    }

    /** Horizontal unit vector from take-off toward the landing center. */
    public Vec3 direction() {
        Vec3 delta = landingCenter().subtract(from.getBottomCenter());
        Vec3 horizontal = new Vec3(delta.x, 0.0, delta.z);
        return horizontal.horizontalDistanceSqr() <= 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : horizontal.normalize();
    }
}
