package com.povrax.aicompanion.command;

import com.mojang.brigadier.arguments.DoubleArgumentType;

/** Command value limits for follow range and follow distance. */
public final class FollowCommandParser {
    public static final double MIN_VALUE = 0.0;
    public static final double MAX_FOLLOW_RANGE = 128.0;
    public static final double MAX_FOLLOW_DISTANCE = 64.0;

    private FollowCommandParser() {
    }

    public static double maximum(boolean range) {
        return range ? MAX_FOLLOW_RANGE : MAX_FOLLOW_DISTANCE;
    }

    public static DoubleArgumentType value(boolean range) {
        return DoubleArgumentType.doubleArg(MIN_VALUE, maximum(range));
    }
}
