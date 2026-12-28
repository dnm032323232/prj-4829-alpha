package com.povrax.aicompanion.client;

/** Shared bottom-anchored log scrolling calculations for the debug and console screens. */
public final class CompanionLogView {
    private static final int LINE_HEIGHT = 10;

    private CompanionLogView() {
    }

    public static int visibleLines(int top, int bottom) {
        return Math.max(1, (bottom - top - 4) / LINE_HEIGHT);
    }

    /** Scroll one line per wheel notch; positive Y reveals older lines. */
    public static int scroll(int offset, double scrollY, int lineCount, int visible) {
        int direction = scrollY > 0.0 ? 1 : scrollY < 0.0 ? -1 : 0;
        return clamp(offset + direction, lineCount, visible);
    }

    private static int clamp(int offset, int lineCount, int visible) {
        return Math.max(0, Math.min(offset, Math.max(0, lineCount - visible)));
    }
}
