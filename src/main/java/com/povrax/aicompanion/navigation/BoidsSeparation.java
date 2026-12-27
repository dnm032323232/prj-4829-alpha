package com.povrax.aicompanion.navigation;

import net.minecraft.world.phys.Vec3;

import java.util.Collection;

/** Horizontal Boids separation; neighbours farther than 0.8 blocks have no effect. */
public final class BoidsSeparation {
    public static final double SEPARATION_RADIUS = 0.8;

    private BoidsSeparation() {
    }

    public static Vec3 separation(Vec3 self, Collection<Vec3> neighbours) {
        Vec3 away = Vec3.ZERO;
        double radiusSqr = SEPARATION_RADIUS * SEPARATION_RADIUS;
        for (Vec3 other : neighbours) {
            if (other == null) {
                continue;
            }
            double dx = self.x - other.x;
            double dz = self.z - other.z;
            double distanceSqr = dx * dx + dz * dz;
            if (distanceSqr < 1.0E-8 || distanceSqr >= radiusSqr) {
                continue;
            }
            double inverse = 1.0 / distanceSqr;
            away = away.add(dx * inverse, 0.0, dz * inverse);
        }
        return away.horizontalDistanceSqr() < 1.0E-8 ? Vec3.ZERO : away.normalize();
    }
}
