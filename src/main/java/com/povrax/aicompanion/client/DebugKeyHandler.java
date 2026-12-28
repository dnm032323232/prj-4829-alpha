package com.povrax.aicompanion.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Client-only F9 overlay/focus state machine; visibility survives Screen removal. */
public final class DebugKeyHandler {
    private static final long DOUBLE_PRESS_MS = 400;
    private static final long DUPLICATE_EVENT_MS = 120;
    private static Overlay overlay = Overlay.HIDDEN;
    private static boolean focused;
    private static boolean pending;
    private static long pendingAt;
    private static Overlay initialOverlay = Overlay.HIDDEN;
    private static boolean initialFocused;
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

    /** Apply one transition per physical gesture, including a double-F9 gesture. */
    public static void toggle(Minecraft minecraft) {
        long now = System.currentTimeMillis();
        if (now - lastHandledAt < DUPLICATE_EVENT_MS) {
            return;
        }
        lastHandledAt = now;
        if (pending && now - pendingAt <= DOUBLE_PRESS_MS) {
            pending = false;
            completeDouble(minecraft);
            return;
        }
        pending = true;
        pendingAt = now;
        initialOverlay = overlay;
        initialFocused = focused;
        single(minecraft);
    }

    private static void single(Minecraft minecraft) {
        if (overlay == Overlay.HIDDEN) {
            if (minecraft.screen == null) {
                overlay = Overlay.DEBUG;
                open(minecraft);
            }
        } else if (focused) {
            focused = false;
            if (isOverlayScreen(minecraft.screen)) {
                minecraft.setScreen(null);
            }
        } else if (minecraft.screen == null) {
            open(minecraft);
        }
    }

    /** The first press already acted; the second press completes the same initial transition. */
    private static void completeDouble(Minecraft minecraft) {
        if (initialOverlay == Overlay.HIDDEN) {
            if (minecraft.screen != null && !isOverlayScreen(minecraft.screen)) {
                return;
            }
            overlay = Overlay.CONSOLE;
            open(minecraft);
        } else if (initialFocused) {
            overlay = initialOverlay;
            focused = false;
            if (isOverlayScreen(minecraft.screen)) {
                minecraft.setScreen(null);
            }
        } else {
            if (minecraft.screen != null && !isOverlayScreen(minecraft.screen)) {
                return;
            }
            overlay = initialOverlay;
            open(minecraft);
        }
    }

    /** Fully hide the active overlay and release its Screen, if present. */
    public static void close(Minecraft minecraft) {
        overlay = Overlay.HIDDEN;
        focused = false;
        pending = false;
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
