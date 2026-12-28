package com.povrax.aicompanion.client;

import net.minecraft.client.Minecraft;

/** Client-only F9 state machine; no server state is accessed here. */
public final class DebugKeyHandler {
    private static final long DOUBLE_PRESS_MS = 400;
    private static long lastPressAt;

    private DebugKeyHandler() {
    }

    public static void toggle(Minecraft minecraft) {
        long now = System.currentTimeMillis();
        boolean doublePress = now - lastPressAt <= DOUBLE_PRESS_MS;
        if (minecraft.screen instanceof CompanionDebugScreen) {
            if (doublePress) {
                minecraft.setScreen(new CompanionConsoleScreen());
                lastPressAt = 0;
            } else {
                close(minecraft);
            }
            return;
        }
        if (minecraft.screen instanceof CompanionConsoleScreen) {
            close(minecraft);
            return;
        }
        if (minecraft.screen == null) {
            minecraft.setScreen(doublePress ? new CompanionConsoleScreen() : new CompanionDebugScreen());
            lastPressAt = doublePress ? 0 : now;
        }
    }

    public static void close(Minecraft minecraft) {
        if (minecraft.screen instanceof CompanionDebugScreen
                || minecraft.screen instanceof CompanionConsoleScreen) {
            minecraft.setScreen(null);
        }
        lastPressAt = 0;
    }
}
