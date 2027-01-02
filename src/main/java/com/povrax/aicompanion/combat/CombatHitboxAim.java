package com.povrax.aicompanion.combat;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Chooses a visible point on a target hitbox without relying on its eye position. */
public final class CombatHitboxAim {
    private static final double EPSILON = 1.0E-7;

    private CombatHitboxAim() {
    }

    public static Vec3 aimPoint(CompanionPlayer self, LivingEntity target) {
        if (self == null || target == null) return self == null ? Vec3.ZERO : self.getEyePosition();
        AABB box = hitbox(target);
        Vec3 eye = self.getEyePosition();
        return selectAimPoint(eye, box, point -> visible(self, eye, point));
    }

    static Vec3 selectAimPoint(Vec3 eye, AABB box, Predicate<Vec3> visibility) {
        Vec3 best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Vec3 candidate : aimCandidates(box)) {
            Vec3 point = rayBox(eye, candidate, box);
            if (point == null || !visibility.test(point)) continue;
            double distance = eye.distanceToSqr(point);
            if (distance < bestDistance) {
                best = point;
                bestDistance = distance;
            }
        }
        return best == null ? box.getCenter() : best;
    }

    public static AABB hitbox(LivingEntity target) {
        return target.isSwimming() || target.hasPose(Pose.SWIMMING)
                ? swimmingHitbox(target.position()) : target.getBoundingBox();
    }

    public static AABB swimmingHitbox(Vec3 position) {
        return EntityDimensions.scalable(0.6F, 0.6F).makeBoundingBox(position);
    }

    /** Lower, middle, upper and exposed corner candidates cover blocked lower bodies. */
    static List<Vec3> aimCandidates(AABB box) {
        List<Vec3> result = new ArrayList<>();
        double x = (box.minX + box.maxX) * 0.5, z = (box.minZ + box.maxZ) * 0.5;
        double height = box.maxY - box.minY;
        double lower = box.minY + height * 0.25, middle = box.minY + height * 0.5;
        double upper = box.minY + height * 0.75, top = box.maxY - 0.05;
        result.add(new Vec3(x, lower, z));
        result.add(new Vec3(x, middle, z));
        result.add(new Vec3(x, upper, z));
        result.add(new Vec3(x, top, z));
        for (double y : new double[]{lower, upper}) {
            for (double cornerX : new double[]{box.minX + 0.05, box.maxX - 0.05}) {
                for (double cornerZ : new double[]{box.minZ + 0.05, box.maxZ - 0.05}) {
                    result.add(new Vec3(cornerX, y, cornerZ));
                }
            }
        }
        return result;
    }

    private static boolean visible(CompanionPlayer self, Vec3 eye, Vec3 point) {
        HitResult hit = self.level().clip(new ClipContext(eye, point, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, self));
        return hit.getType() == HitResult.Type.MISS
                || eye.distanceToSqr(hit.getLocation()) >= eye.distanceToSqr(point) - EPSILON;
    }

    /** Slab intersection returns the first point where the aim ray enters the AABB. */
    static Vec3 rayBox(Vec3 from, Vec3 to, AABB box) {
        if (from == null || to == null || box == null) return null;
        double[] starts = {from.x, from.y, from.z};
        double[] deltas = {to.x - from.x, to.y - from.y, to.z - from.z};
        double[] minima = {box.minX, box.minY, box.minZ};
        double[] maxima = {box.maxX, box.maxY, box.maxZ};
        double near = 0.0, far = 1.0;
        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(deltas[axis]) < EPSILON) {
                if (starts[axis] < minima[axis] || starts[axis] > maxima[axis]) return null;
                continue;
            }
            double first = (minima[axis] - starts[axis]) / deltas[axis];
            double second = (maxima[axis] - starts[axis]) / deltas[axis];
            if (first > second) {
                double swap = first;
                first = second;
                second = swap;
            }
            near = Math.max(near, first);
            far = Math.min(far, second);
            if (near > far) return null;
        }
        return new Vec3(from.x + deltas[0] * near, from.y + deltas[1] * near, from.z + deltas[2] * near);
    }
}
