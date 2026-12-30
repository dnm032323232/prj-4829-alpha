package com.povrax.aicompanion.navigation.parkour;

import net.minecraft.core.BlockPos;

/** Pure gap, height, runway and malus rules for dry parkour edges. */
public final class ParkourJumpPolicy {
    public static final float STANDARD_MALUS = 3.5F;
    public static final float HARD_MALUS = 5.5F;
    public static final double MAX_RISE = 1.25;
    public static final double MAX_DROP = 3.0;
    private static final double EPSILON = 1.0E-6;

    private ParkourJumpPolicy() {
    }

    /** Structural permission; the simulator remains the final safety authority. */
    public record Rule(boolean allowed, int minRunUpTicks, int maxRunUpTicks,
                       boolean zeroRunUpAllowed, boolean needsBackstep, float malus) {
        public static Rule reject() {
            return new Rule(false, 0, 0, false, false, 0.0F);
        }
    }

    public static Rule evaluate(int gap, double dy, boolean diagonal, boolean shoulderClear,
                                int runwayTicks, boolean backstepAvailable, boolean wideLanding,
                                boolean simulatorSafe) {
        if (!Double.isFinite(dy) || dy < -MAX_DROP || dy > MAX_RISE) return Rule.reject();
        if (gap == 0 && !diagonal) {
            return dy >= 1.5 ? Rule.reject() : new Rule(true, 0, 0, true, false, 0.0F);
        }
        if (diagonal) {
            boolean ascent = integer(dy, 1);
            if (!integer(dy, -2) && !integer(dy, -1) && !integer(dy, 0) && !ascent
                    || !shoulderClear || !simulatorSafe || ascent && gap >= 3) return Rule.reject();
            return new Rule(true, 0, 3, true, false, malus(gap, dy, true));
        }
        if (gap < 1 || gap > 4) return Rule.reject();
        if (gap == 1) return gapOne(dy, runwayTicks, backstepAvailable);
        if (gap == 2) return gapTwo(dy, runwayTicks, backstepAvailable, wideLanding, simulatorSafe);
        if (gap == 3) return gapThree(dy, runwayTicks, backstepAvailable, wideLanding);
        return gapFour(dy, runwayTicks, wideLanding, simulatorSafe);
    }

    private static Rule gapOne(double dy, int runway, boolean backstep) {
        if (integer(dy, 1)) {
            if (!hasRunway(runway, backstep, 1)) return Rule.reject();
            return new Rule(true, 1, 2, false, runway < 1 && backstep, HARD_MALUS);
        }
        if (!integer(dy, 0) && !negativeStep(dy)) return Rule.reject();
        return new Rule(true, 0, 0, true, false, malus(1, dy, false));
    }

    private static Rule gapTwo(double dy, int runway, boolean backstep, boolean wide, boolean safe) {
        if (integer(dy, 1)) {
            if (!hasRunway(runway, backstep, 2) || runway == 0 && !wide) return Rule.reject();
            return new Rule(true, 2, 3, false, runway < 2 && backstep, HARD_MALUS);
        }
        if (!integer(dy, 0) && !negativeStep(dy)) return Rule.reject();
        int available = Math.min(3, Math.max(0, runway) + (backstep ? 1 : 0));
        if (!safe && available < 1) return Rule.reject();
        return new Rule(true, 1, 2, safe, runway == 0 && backstep, malus(2, dy, false));
    }

    private static Rule gapThree(double dy, int runway, boolean backstep, boolean wide) {
        if (dy > 0.0) return Rule.reject();
        if (integer(dy, 0)) {
            if (!hasRunway(runway, backstep, 3) || runway == 0 && !wide) return Rule.reject();
            return new Rule(true, 3, 3, false, runway < 3 && backstep, HARD_MALUS);
        }
        if (!negativeStep(dy) || !hasRunway(runway, backstep, 2)) return Rule.reject();
        return new Rule(true, 2, 3, false, runway < 2 && backstep, HARD_MALUS);
    }

    private static Rule gapFour(double dy, int runway, boolean wide, boolean safe) {
        if (!negativeStep(dy) || runway < 3 || !wide || !safe) return Rule.reject();
        return new Rule(true, 3, 3, false, false, HARD_MALUS);
    }

    /** Diagonal offsets are restricted to the supported jump families. */
    public static Rule evaluateDiagonal(int dx, int dz, double dy, boolean shoulderClear,
                                        boolean simulatorSafe) {
        if (!isDiagonal(dx, dz) || !shoulderClear || !simulatorSafe
                || integer(dy, 1) && !supportsDiagonalAscent(dx, dz)) return Rule.reject();
        return evaluate(diagonalGap(dx, dz), dy, true, true, 0, false, true, true);
    }

    private static boolean supportsDiagonalAscent(int dx, int dz) {
        int x = Math.abs(dx), z = Math.abs(dz);
        return x == 1 && z == 1 || x == 2 && z == 1 || x == 1 && z == 2 || x == 2 && z == 2;
    }

    public static boolean walksOff(int gap, double dy) {
        return gap == 0 && integer(dy, -1);
    }

    /** Diagonal pillars cannot buy a backstep when no actual runway exists. */
    public static boolean allowsBackstep(boolean diagonal, int runwayTicks, boolean narrowLanding) {
        return !diagonal || runwayTicks > 0 || !narrowLanding;
    }

    /** A backstep can supply one additional solid run-up tick, never more. */
    public static boolean hasRunway(int actualTicks, boolean backstepAvailable, int requiredTicks) {
        return Math.max(0, actualTicks) + (backstepAvailable ? 1 : 0) >= requiredTicks;
    }

    public static boolean allowsRunUp(Rule rule, int ticks) {
        if (rule == null || !rule.allowed || ticks < 0) return false;
        if (ticks == 0) return rule.zeroRunUpAllowed();
        return ticks >= rule.minRunUpTicks() && ticks <= rule.maxRunUpTicks();
    }

    public static float malus(int gap, double dy, boolean diagonal) {
        if (!diagonal && gap <= 0) return 0.0F;
        return !diagonal && (gap >= 3 || dy > 0.0) || diagonal && (gap >= 3 || dy > 0.0)
                ? HARD_MALUS : STANDARD_MALUS;
    }

    /** Cardinal gap = center spacing - 1; unsupported orthogonal offsets return -1. */
    public static int gapFor(BlockPos from, BlockPos to) {
        int dx = to.getX() - from.getX(), dz = to.getZ() - from.getZ();
        if (isDiagonal(dx, dz)) return diagonalGap(dx, dz);
        if (dx != 0 && dz != 0) return -1;
        return Math.max(0, Math.max(Math.abs(dx), Math.abs(dz)) - 1);
    }

    public static int diagonalGap(int dx, int dz) {
        double distance = Math.hypot(dx, dz);
        return distance >= 3.5 ? 3 : distance >= 2.5 ? 2 : 1;
    }

    public static boolean isDiagonal(int dx, int dz) {
        int x = Math.abs(dx), z = Math.abs(dz);
        return x == 1 && z == 1 || x == 2 && z == 1 || x == 1 && z == 2
                || x == 2 && z == 2 || x == 3 && z == 2 || x == 2 && z == 3;
    }

    public static boolean isParkourDistance(BlockPos from, BlockPos to) {
        int dx = to.getX() - from.getX(), dz = to.getZ() - from.getZ();
        return isDiagonal(dx, dz) || centerDistance(from, to) >= 1.8;
    }

    public static double centerDistance(BlockPos from, BlockPos to) {
        return Math.hypot(to.getX() - from.getX(), to.getZ() - from.getZ());
    }

    private static boolean negativeStep(double dy) {
        return integer(dy, -1) || integer(dy, -2) || integer(dy, -3);
    }

    private static boolean integer(double value, int expected) {
        return Math.abs(value - expected) <= EPSILON;
    }
}
