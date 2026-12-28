package com.povrax.aicompanion.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Client-only F9 overlay/focus state machine; visibility survives Screen removal. */
public final class DebugKeyHandler {
    private static final long DOUBLE_PRESS_MS = 400;
    private static final long DUPLICATE_EVENT_MS = 120;
    private static Overlay overlay = Overlay.HIDDEN;
    private static boolean focused;
    private static boolean doubleCandidate;
    private static long lastPressAt;
    private static long lastHandledAt;

    private enum Overlay { HIDDEN, DEBUG, CONSOLE }

    private DebugKeyHandler() {
    }

    public static boolean isDebugVisible() {
        return overlay == Overlay.DEBUG;
    }

    public static boolean isConsoleVisible() {
        return overlay == Overlay.CONSOLE;
    }

    public static boolean isFocused() {
        return focused;
    }

    /** One physical F9 gesture changes focus; a double gesture never closes the overlay. */
    public static void toggle(Minecraft minecraft) {
        long now = System.currentTimeMillis();
        if (now - lastHandledAt < DUPLICATE_EVENT_MS) {
            return;
        }
        lastHandledAt = now;
        boolean doublePress = lastPressAt > 0 && now - lastPressAt <= DOUBLE_PRESS_MS;
        if (!doublePress) {
            doubleCandidate = false;
        }
        if (doublePress && doubleCandidate && overlay == Overlay.DEBUG && focused) {
            overlay = Overlay.CONSOLE;
            lastPressAt = 0;
            doubleCandidate = false;
            open(minecraft);
            return;
        }
        if (doublePress) {
            lastPressAt = 0;
            doubleCandidate = false;
            return;
        }
        lastPressAt = now;
        if (overlay == Overlay.HIDDEN) {
            if (minecraft.screen != null) {
                return;
            }
            overlay = Overlay.DEBUG;
            doubleCandidate = true;
            open(minecraft);
        } else if (focused) {
            focused = false;
            doubleCandidate = false;
            if (isOverlayScreen(minecraft.screen)) {
                minecraft.setScreen(null);
            }
        } else if (minecraft.screen == null) {
            doubleCandidate = false;
            open(minecraft);
        }
    }

    /** Fully hide the active overlay and release its Screen, if present. */
    public static void close(Minecraft minecraft) {
        overlay = Overlay.HIDDEN;
        focused = false;
        doubleCandidate = false;
        lastPressAt = 0;
        lastHandledAt = 0;
        if (isOverlayScreen(minecraft.screen)) {
            minecraft.setScreen(null);
        }
    }

    /** Screen.onClose is a full close only while this overlay owns mouse focus. */
    public static void screenClosed(Minecraft minecraft) {
        if (focused) {
            close(minecraft);
        }
    }

    private static void open(Minecraft minecraft) {
        focused = true;
        Screen screen = overlay == Overlay.CONSOLE ? new CompanionConsoleScreen() : new CompanionDebugScreen();
        minecraft.setScreen(screen);
    }

    private static boolean isOverlayScreen(Screen screen) {
        return screen instanceof CompanionDebugScreen || screen instanceof CompanionConsoleScreen;
    }
}
