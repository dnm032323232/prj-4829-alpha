package com.povrax.aicompanion.client;

import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Thread-safe client-only log buffer for the debug screen. */
public final class CompanionDebugLog {
    private static final int MAX_LINES = 200;
    private static final List<String> LINES = new CopyOnWriteArrayList<>();

    private CompanionDebugLog() {
    }

    public static void add(String message) {
        LINES.add(message);
        while (LINES.size() > MAX_LINES) {
            LINES.remove(0);
        }
    }

    public static List<String> snapshot() {
        return List.copyOf(LINES);
    }

    public static void copy() {
        Minecraft.getInstance().keyboardHandler.setClipboard(String.join("\n", LINES));
    }

    public static void clear() {
        LINES.clear();
    }
}
