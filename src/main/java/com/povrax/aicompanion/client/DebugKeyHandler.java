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

    /** Single F9 cycles DEBUG focus; CONSOLE retains the same focus toggle. */
    private static void single(Minecraft minecraft) {
        if (overlay == Overlay.HIDDEN) {
            if (minecraft.screen == null) {
                transition(minecraft, Overlay.DEBUG, true);
            }
        } else if (focused) {
            transition(minecraft, overlay, false);
        } else if (minecraft.screen == null) {
            transition(minecraft, overlay, true);
        }
    }

    /** The first press already acted; the second press completes the requested gesture. */
    private static void completeDouble(Minecraft minecraft) {
        if (minecraft.screen != null && !isOverlayScreen(minecraft.screen)) {
            return;
        }
        if (initialOverlay == Overlay.CONSOLE) {
            transition(minecraft, Overlay.CONSOLE, !initialFocused);
        } else {
            transition(minecraft, Overlay.CONSOLE, true);
        }
    }

    /** Change visibility/focus without letting Screen removal close the live HUD. */
    private static void transition(Minecraft minecraft, Overlay target, boolean focus) {
        overlay = target;
        focused = focus;
        boolean correctScreen = target == Overlay.CONSOLE
                ? minecraft.screen instanceof CompanionConsoleScreen
                : target == Overlay.DEBUG && minecraft.screen instanceof CompanionDebugScreen;
        if (focus) {
            if (!correctScreen) {
                Screen screen = target == Overlay.CONSOLE
                        ? new CompanionConsoleScreen() : new CompanionDebugScreen();
                minecraft.setScreen(screen);
            }
        } else if (isOverlayScreen(minecraft.screen)) {
            minecraft.setScreen(null);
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

    private static boolean isOverlayScreen(Screen screen) {
        return screen instanceof CompanionDebugScreen || screen instanceof CompanionConsoleScreen;
    }
}
