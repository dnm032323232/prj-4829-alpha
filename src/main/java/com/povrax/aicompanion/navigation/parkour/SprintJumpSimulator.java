package com.povrax.aicompanion.navigation.parkour;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Deterministic 20 TPS sprint-jump simulation over a collision-only world view. */
public final class SprintJumpSimulator {
    public static final double GRAVITY = -0.08;
    public static final double VERTICAL_AIR_DRAG = 0.98;
    public static final double HORIZONTAL_AIR_DRAG = 0.91;
    public static final double GROUND_FRICTION = 0.546;
    public static final double JUMP_VELOCITY = 0.42;
    public static final double SPRINT_BOOST = 0.20;
    public static final double WIDTH = 0.6;
    public static final double HEIGHT = 1.8;
    public static final double APEX_RISE = 1.25;
    public static final int MAX_RUN_UP_TICKS = 3;
    public static final int MAX_AIR_TICKS = 20;
    private static final double GROUND_ACCELERATION = 0.20;
    private static final double WALK_SPEED = 0.10;
    private static final double SPRINT_SPEED = 0.10;

    /** Minimal world surface used by both the live adapter and focused unit tests. */
    public interface Collision {
        boolean clear(BlockPos pos);
        boolean solid(BlockPos pos);
        double topY(BlockPos pos);
        boolean collides(AABB box);
        boolean water(BlockPos pos);
        boolean hazard(BlockPos pos);
    }

    public record SimulationResult(boolean safe, int runUpTicks, boolean needsBackstep,
                                   boolean narrowLanding, float yaw, Vec3 landingCenter) {
    }

    private SprintJumpSimulator() {
    }

    public static SimulationResult simulate(Collision world, BlockPos from, BlockPos to,
                                            double takeOffTopY, double landingTopY) {
        return simulate(world, from, to, takeOffTopY, landingTopY, null);
    }

    /** Tests run-up choices bounded by solid runway, returning the shortest safe choice. */
    public static SimulationResult simulate(Collision world, BlockPos from, BlockPos to,
                                            double takeOffTopY, double landingTopY,
                                            ParkourJumpPolicy.Rule rule) {
        Vec3 landingCenter = landingCenter(to, landingTopY);
        float yaw = yaw(from, to);
        boolean narrow = narrowLanding(world, from, to, landingTopY);
        SimulationResult unsafe = new SimulationResult(false, 0, false, narrow, yaw, landingCenter);
        if (!Double.isFinite(takeOffTopY) || !Double.isFinite(landingTopY) || from.equals(to)
                || !world.clear(from) || !world.clear(from.above())
                || !world.clear(to) || !world.clear(to.above())) return unsafe;
        int runway = runwayTicks(world, from, to, takeOffTopY);
        boolean diagonal = ParkourJumpPolicy.isDiagonal(to.getX() - from.getX(), to.getZ() - from.getZ());
        boolean backstep = backstepAvailable(world, from, to, takeOffTopY)
                && ParkourJumpPolicy.allowsBackstep(diagonal, runway, narrow);
        int maximum = Math.min(MAX_RUN_UP_TICKS, Math.max(0, runway) + (backstep ? 1 : 0));
        for (int ticks = 0; ticks <= maximum; ticks++) {
            if (rule != null && !ParkourJumpPolicy.allowsRunUp(rule, ticks)) continue;
            SimulationResult result = attempt(world, from, to, takeOffTopY, landingTopY,
                    ticks, runway, backstep, narrow, yaw, landingCenter);
            if (result.safe()) return result;
        }
        return unsafe;
    }

    private static SimulationResult attempt(Collision world, BlockPos from, BlockPos to,
                                            double takeOffTopY, double landingTopY, int runUpTicks,
                                            int runway, boolean backstep, boolean narrow, float yaw,
                                            Vec3 landingCenter) {
        Vec3 direction = direction(from, to);
        Vec3 edge = takeOffEdge(from, takeOffTopY, direction);
        if (world.collides(box(edge)) || world.collides(apexBox(from, takeOffTopY))) return failure(
                runUpTicks, runway, backstep, narrow, yaw, landingCenter);
        for (int tick = 1; tick <= runUpTicks; tick++) {
            Vec3 runwayPosition = from.getBottomCenter().subtract(direction.scale(tick));
            runwayPosition = new Vec3(runwayPosition.x, takeOffTopY, runwayPosition.z);
            if (world.collides(box(runwayPosition))) return failure(
                    runUpTicks, runway, backstep, narrow, yaw, landingCenter);
        }
        Vec3 position = edge;
        Vec3 velocity = direction.scale(initialHorizontalSpeed(runUpTicks));
        double vertical = JUMP_VELOCITY;
        double highest = takeOffTopY;
        for (int tick = 1; tick <= MAX_AIR_TICKS; tick++) {
            Vec3 next = position.add(velocity.x, vertical, velocity.z);
            highest = Math.max(highest, next.y);
            if (vertical <= 0.0 && next.y <= landingTopY && highest >= landingTopY) {
                double fraction = position.y == next.y ? 1.0
                        : (position.y - landingTopY) / (position.y - next.y);
                fraction = Math.max(0.0, Math.min(1.0, fraction));
                Vec3 landed = position.add(next.subtract(position).scale(fraction));
                landed = new Vec3(landed.x, landingTopY, landed.z);
                if (overlapsTarget(landed, to) && !collidesPath(world, position, landed)
                        && !world.collides(box(landed)) && !world.hazard(to)
                        && !world.hazard(BlockPos.containing(landed.x, landingTopY, landed.z))) {
                    return new SimulationResult(true, runUpTicks, runUpTicks > runway && backstep,
                            narrow, yaw, landingCenter);
                }
                return failure(runUpTicks, runway, backstep, narrow, yaw, landingCenter);
            }
            if (collidesPath(world, position, next) || next.y < landingTopY - 1.0) return failure(
                    runUpTicks, runway, backstep, narrow, yaw, landingCenter);
            position = next;
            vertical = (vertical + GRAVITY) * VERTICAL_AIR_DRAG;
            velocity = velocity.scale(HORIZONTAL_AIR_DRAG);
        }
        return failure(runUpTicks, runway, backstep, narrow, yaw, landingCenter);
    }

    private static SimulationResult failure(int ticks, int runway, boolean backstep, boolean narrow,
                                            float yaw, Vec3 center) {
        return new SimulationResult(false, ticks, ticks > runway && backstep, narrow, yaw, center);
    }

    /** Ground friction is applied per run-up tick; sprint adds exactly +0.20 at take-off. */
    public static double initialHorizontalSpeed(int runUpTicks) {
        if (runUpTicks < 0 || runUpTicks > MAX_RUN_UP_TICKS) return Double.NaN;
        double speed = runUpTicks == 0 ? WALK_SPEED : SPRINT_SPEED;
        for (int tick = 0; tick < runUpTicks; tick++) {
            speed = speed * GROUND_FRICTION + GROUND_ACCELERATION;
        }
        return speed + SPRINT_BOOST;
    }

    public static int runwayTicks(Collision world, BlockPos from, BlockPos to, double takeOffTopY) {
        Vec3 direction = direction(from, to);
        Vec3 center = from.getBottomCenter();
        int count = 0;
        BlockPos previous = from;
        for (int tick = 1; tick <= MAX_RUN_UP_TICKS; tick++) {
            Vec3 sample = center.subtract(direction.scale(tick));
            BlockPos pos = BlockPos.containing(sample.x, from.getY(), sample.z);
            if (pos.equals(previous) || !isRunwayColumn(world, pos, takeOffTopY)) break;
            count++;
            previous = pos;
        }
        return count;
    }

    public static boolean backstepAvailable(Collision world, BlockPos from, BlockPos to,
                                            double takeOffTopY) {
        Vec3 direction = direction(from, to);
        Vec3 sample = from.getBottomCenter().subtract(direction.scale(1.5));
        BlockPos pos = BlockPos.containing(sample.x, from.getY(), sample.z);
        return !pos.equals(from) && isRunwayColumn(world, pos, takeOffTopY);
    }

    private static boolean isRunwayColumn(Collision world, BlockPos pos, double takeOffTopY) {
        if (!world.clear(pos) || !world.clear(pos.above()) || !world.solid(pos.below())) return false;
        return Math.abs(world.topY(pos.below()) - takeOffTopY) <= 0.25;
    }

    /** A drop beyond the far edge of the landing column marks a narrow pillar. */
    public static boolean narrowLanding(Collision world, BlockPos from, BlockPos to, double landingTopY) {
        int dx = Integer.signum(to.getX() - from.getX());
        int dz = Integer.signum(to.getZ() - from.getZ());
        if (dx == 0 && dz == 0) return false;
        BlockPos beyond = to.offset(dx, 0, dz);
        if (!world.solid(beyond.below())) return true;
        return landingTopY - world.topY(beyond.below()) > 1.5;
    }

    public static boolean shouldLand(Vec3 previous, Vec3 next, double vertical,
                                     BlockPos target, double landingTopY) {
        return vertical <= 0.0 && next.y <= landingTopY && previous.y >= next.y
                && previous.y >= landingTopY - 0.05 && overlapsTarget(next, target);
    }

    public static AABB box(Vec3 feetCenter) {
        return new AABB(feetCenter.x - WIDTH / 2.0, feetCenter.y, feetCenter.z - WIDTH / 2.0,
                feetCenter.x + WIDTH / 2.0, feetCenter.y + HEIGHT, feetCenter.z + WIDTH / 2.0);
    }

    public static AABB apexBox(BlockPos from, double takeOffTopY) {
        return box(new Vec3(from.getX() + 0.5, takeOffTopY + APEX_RISE, from.getZ() + 0.5));
    }

    public static Vec3 landingCenter(BlockPos to, double landingTopY) {
        return new Vec3(to.getX() + 0.5, landingTopY, to.getZ() + 0.5);
    }

    public static Vec3 direction(BlockPos from, BlockPos to) {
        Vec3 delta = landingCenter(to, to.getY()).subtract(from.getBottomCenter());
        Vec3 horizontal = new Vec3(delta.x, 0.0, delta.z);
        return horizontal.horizontalDistanceSqr() <= 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : horizontal.normalize();
    }

    public static float yaw(BlockPos from, BlockPos to) {
        Vec3 delta = landingCenter(to, to.getY()).subtract(from.getBottomCenter());
        return (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
    }

    /** The deterministic jump starts at the take-off node center and support height. */
    public static Vec3 takeOffEdge(BlockPos from, double topY, Vec3 direction) {
        return new Vec3(from.getX() + 0.5, topY, from.getZ() + 0.5);
    }

    private static boolean overlapsTarget(Vec3 feet, BlockPos target) {
        return feet.x + WIDTH / 2.0 > target.getX() && feet.x - WIDTH / 2.0 < target.getX() + 1.0
                && feet.z + WIDTH / 2.0 > target.getZ() && feet.z - WIDTH / 2.0 < target.getZ() + 1.0;
    }

    private static boolean collidesPath(Collision world, Vec3 from, Vec3 to) {
        double distance = from.distanceTo(to);
        int steps = Math.max(1, (int) Math.ceil(distance / 0.10));
        for (int step = 1; step <= steps; step++) {
            Vec3 sample = from.add(to.subtract(from).scale((double) step / steps));
            if (world.collides(box(sample))) return true;
        }
        return false;
    }
}
