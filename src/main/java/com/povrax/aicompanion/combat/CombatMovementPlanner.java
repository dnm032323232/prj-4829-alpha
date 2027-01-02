package com.povrax.aicompanion.combat;

import com.povrax.aicompanion.core.CompanionPlayer;
import com.povrax.aicompanion.navigation.terrain.TerrainContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Read-only terrain-aware sector selection for combat movement. */
public final class CombatMovementPlanner {
    public static final int SECTORS = 8;
    public static final double SCAN_RADIUS = 16.0;
    public static final float LOW_HEALTH = 7.0F;
    public static final double KITE_DISTANCE = 2.4, SPRINT_JUMP_MIN_DISTANCE = 3.0, SPRINT_JUMP_MAX_DISTANCE = 5.5;

    /** Full 3D distance keeps vertical movement inside the universal reach calculation. */
    public static double distance3D(Vec3 from, Vec3 to) {
        if (from == null || to == null) return Double.NaN;
        double dx = to.x - from.x, dy = to.y - from.y, dz = to.z - from.z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public static boolean shouldKite(double distance, boolean cooldownReady) {
        return Double.isFinite(distance) && distance <= KITE_DISTANCE && !cooldownReady;
    }

    public static boolean shouldSprintJump(double distance, boolean grounded) {
        return grounded && Double.isFinite(distance) && distance >= SPRINT_JUMP_MIN_DISTANCE && distance <= SPRINT_JUMP_MAX_DISTANCE;
    }

    public static boolean jumpingAirborne(boolean onGround, double verticalVelocity) {
        return !onGround && Double.isFinite(verticalVelocity) && verticalVelocity >= 0.0;
    }

    /** Select the safest open sector; if all are unsafe, choose the lowest threat density. */
    public static int selectSector(double[] threat, int[] openness) {
        if (threat.length != SECTORS || openness.length != SECTORS) {
            throw new IllegalArgumentException("Exactly eight sectors are required");
        }
        int best = 0;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < SECTORS; i++) {
            double score = openness[i] * 20.0 - threat[i] * 10.0 - (openness[i] == 0 ? 1000.0 : 0.0);
            if (score > bestScore) {
                best = i;
                bestScore = score;
            }
        }
        return best;
    }

    public static int sector(Vec3 delta) {
        double angle = Math.atan2(delta.z, delta.x);
        if (angle < 0) angle += Math.PI * 2;
        return (int) ((angle + Math.PI / SECTORS) / (Math.PI * 2 / SECTORS)) % SECTORS;
    }

    public static Vec3 direction(int sector) {
        double angle = sector * Math.PI * 2 / SECTORS;
        return new Vec3(Math.cos(angle), 0, Math.sin(angle));
    }

    public static boolean lowHealth(float health) {
        return health > 0 && health <= LOW_HEALTH;
    }

    /** Complex targets use the same terrain/aquatic router as ordinary following. */
    public static boolean needs3D(CompanionPlayer self, LivingEntity target) {
        if (self == null || target == null) return false;
        boolean gap = gapBetween(self, target);
        return needs3D(self.distanceTo(target), target.getY() - self.getY(),
                self.isInWater() || target.isInWater(), self.horizontalCollision,
                self.hasLineOfSight(target), gap);
    }

    public static boolean needs3D(double distance, double dy, boolean water, boolean collision,
                                  boolean lineOfSight, boolean gap) {
        return distance > 4.5 || dy >= 1.0 || water || collision || !lineOfSight || gap;
    }

    private static boolean gapBetween(CompanionPlayer self, LivingEntity target) {
        if (!self.onGround() || !target.onGround()) return false;
        double dx = target.getX() - self.getX(), dz = target.getZ() - self.getZ();
        int steps = (int) Math.ceil(Math.hypot(dx, dz));
        for (int i = 1; i < steps; i++) {
            double t = i / (double) steps;
            BlockPos pos = BlockPos.containing(self.getX() + dx * t, self.getY(), self.getZ() + dz * t);
            BlockPos below = pos.below();
            if (self.level().getBlockState(below).getCollisionShape(self.level(), below).isEmpty()) return true;
        }
        return false;
    }

    /** A safe probe needs support and two body-clear columns, rejecting pits and low dead-ends. */
    public static boolean safePosition(TerrainContext.Access access, BlockPos pos) {
        return TerrainContext.bodyClear(access, pos) && TerrainContext.canWalkOn(access, pos.below())
                && TerrainContext.bodyClear(access, pos.above());
    }

    /** Scan all radial sectors and return a unit escape direction, or ZERO when none is safe. */
    public Vec3 chooseEscape(CompanionPlayer self, List<? extends LivingEntity> threats) {
        TerrainContext terrain = new TerrainContext(self);
        double[] threat = new double[SECTORS];
        int[] openness = new int[SECTORS];
        for (LivingEntity mob : threats) {
            if (mob == null || !mob.isAlive() || self.distanceTo(mob) > SCAN_RADIUS) continue;
            int sector = sector(mob.position().subtract(self.position()));
            threat[sector] += Math.max(0.1, SCAN_RADIUS - self.distanceTo(mob));
        }
        for (int i = 0; i < SECTORS; i++) openness[i] = openness(self, terrain.access(), i);
        int best = selectSector(threat, openness);
        return openness[best] == 0 ? Vec3.ZERO : direction(best);
    }

    private static int openness(CompanionPlayer self, TerrainContext.Access access, int sector) {
        int result = 0;
        Vec3 direction = direction(sector);
        for (int distance = 1; distance <= 3; distance++) {
            BlockPos pos = BlockPos.containing(self.position().add(direction.scale(distance)));
            if (!safePosition(access, pos)) break;
            result++;
        }
        return result;
    }
}
