package com.povrax.aicompanion.navigation;

import net.minecraft.world.phys.Vec3;

/** Original tick-by-tick sprint-jump model; collision queries are supplied by the caller. */
public final class SprintJumpSimulator {
    public static final double GROUND_FRICTION = 0.6 * 0.91;
    public static final double AIR_FRICTION = 0.91;
    public static final double AIR_ACCEL = 0.026 * 0.98;
    public static final double JUMP_BOOST = 0.20;
    public static final double JUMP_VY = 0.42;
    public static final double GRAVITY = 0.08;
    public static final double VERTICAL_DRAG = 0.98;
    public static final double SAFE_FALL_BLOCKS = 3.0;
    public static final int MAX_SIM_TICKS = 40;
    public static final double[] SPEED_MARGINS = {0.85, 1.0, 1.15};

    private SprintJumpSimulator() {
    }

    /** Feet position, velocity and grounded state at a simulation boundary. */
    public record State(Vec3 position, Vec3 velocity, boolean onGround) {
    }

    /** World queries use feet positions; blocked also checks the head in the simulator. */
    public interface World {
        boolean blocked(Vec3 feet);
        boolean grounded(Vec3 feet);
    }

    public record Result(boolean safe, boolean bonked, boolean jumped, int ticks, int runTicks,
                         double speedMargin, double fallBlocks, State state) {
    }

    /** Tries every supplied speed margin and both one/two-tick run-ups. */
    public Result simulateJump(State initial, Vec3 direction, double distance, double speed,
                               World world) {
        Result best = null;
        for (double margin : SPEED_MARGINS) {
            for (int runTicks = 1; runTicks <= 2; runTicks++) {
                Result candidate = run(initial, direction, distance, speed, margin, runTicks,
                        1.0, true, false, world);
                if (isBetter(candidate, best)) {
                    best = candidate;
                }
            }
        }
        return best == null ? invalid(initial) : best;
    }

    /** Alias for callers that want the default jump search. */
    public Result simulate(State initial, Vec3 direction, double distance, double speed,
                           World world) {
        return simulateJump(initial, direction, distance, speed, world);
    }

    /** Air braking always uses throttle=-1 and opposes the current horizontal motion. */
    public Result simulateAirBrake(State initial, World world) {
        Vec3 direction = horizontal(initial.velocity());
        if (direction.horizontalDistanceSqr() < 1.0E-8) {
            return invalid(initial);
        }
        double speed = Math.sqrt(initial.velocity().horizontalDistanceSqr());
        return run(initial, direction, 0.0, speed, 1.0, 0, -1.0, false, true, world);
    }

    private Result run(State initial, Vec3 requestedDirection, double distance, double speed,
                       double margin, int runTicks, double throttle, boolean jump,
                       boolean braking, World world) {
        Vec3 direction = horizontal(requestedDirection);
        if (direction.horizontalDistanceSqr() < 1.0E-8 || world == null) {
            return invalid(initial);
        }
        direction = direction.normalize();
        Vec3 position = initial.position();
        Vec3 velocity = new Vec3(direction.x * speed * margin, initial.velocity().y,
                direction.z * speed * margin);
        boolean onGround = initial.onGround();
        boolean jumped = false;
        boolean bonked = false;
        double fallBlocks = 0.0;
        int tick = 0;
        while (tick < MAX_SIM_TICKS) {
            if (jump && !jumped && tick >= runTicks) {
                onGround = false;
                jumped = true;
                velocity = velocity.add(direction.scale(JUMP_BOOST));
                velocity = new Vec3(velocity.x, JUMP_VY, velocity.z);
            }
            if (onGround) {
                velocity = accelerateHorizontal(velocity, direction, GROUND_FRICTION, throttle);
                velocity = new Vec3(velocity.x, 0.0, velocity.z);
            } else {
                velocity = accelerateHorizontal(velocity, direction, AIR_FRICTION, throttle);
                velocity = new Vec3(velocity.x, (velocity.y - GRAVITY) * VERTICAL_DRAG,
                        velocity.z);
            }
            Vec3 next = position.add(velocity);
            if (world.blocked(next) || world.blocked(next.add(0.0, 1.8, 0.0))) {
                bonked = true;
                position = next;
                tick++;
                break;
            }
            if (!onGround && next.y < position.y) {
                fallBlocks += position.y - next.y;
            }
            position = next;
            tick++;
            if (!onGround && velocity.y <= 0.0 && world.grounded(position)) {
                onGround = true;
                velocity = new Vec3(velocity.x, 0.0, velocity.z);
            }
            if (jumped && onGround) {
                break;
            }
            if (braking && onGround && horizontalSpeed(velocity) <= 0.001) {
                break;
            }
            if (!braking && horizontalDistance(position, initial.position()) >= distance && onGround) {
                break;
            }
        }
        boolean reached = braking || horizontalDistance(position, initial.position()) >= distance;
        boolean safe = !bonked && fallBlocks <= SAFE_FALL_BLOCKS && reached
                && (!jumped || onGround) && (!braking || horizontalSpeed(velocity)
                < horizontalSpeed(initial.velocity()));
        State state = new State(position, velocity, onGround);
        return new Result(safe, bonked, jumped, tick, runTicks, margin, fallBlocks, state);
    }

    private static boolean isBetter(Result candidate, Result best) {
        if (best == null) {
            return true;
        }
        if (candidate.safe() != best.safe()) {
            return candidate.safe();
        }
        if (candidate.safe()) {
            if (candidate.ticks() != best.ticks()) {
                return candidate.ticks() < best.ticks();
            }
            return Math.abs(candidate.speedMargin() - 1.0)
                    < Math.abs(best.speedMargin() - 1.0);
        }
        if (candidate.bonked() != best.bonked()) {
            return !candidate.bonked();
        }
        return candidate.fallBlocks() < best.fallBlocks();
    }

    private static Result invalid(State initial) {
        return new Result(false, false, false, 0, 0, 1.0, 0.0, initial);
    }

    private static Vec3 accelerateHorizontal(Vec3 velocity, Vec3 direction,
                                              double friction, double throttle) {
        Vec3 horizontal = new Vec3(velocity.x, 0.0, velocity.z).scale(friction)
                .add(direction.scale(AIR_ACCEL * throttle));
        if (throttle < 0.0 && velocity.x * horizontal.x + velocity.z * horizontal.z <= 0.0) {
            return new Vec3(0.0, velocity.y, 0.0);
        }
        return new Vec3(horizontal.x, velocity.y, horizontal.z);
    }

    private static Vec3 horizontal(Vec3 value) {
        return new Vec3(value.x, 0.0, value.z);
    }

    private static double horizontalSpeed(Vec3 value) {
        return Math.sqrt(value.horizontalDistanceSqr());
    }

    private static double horizontalDistance(Vec3 a, Vec3 b) {
        return Math.sqrt((a.x - b.x) * (a.x - b.x) + (a.z - b.z) * (a.z - b.z));
    }
}
