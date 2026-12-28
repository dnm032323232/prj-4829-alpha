package com.povrax.aicompanion.client;

import com.povrax.aicompanion.client.DebugOverlayState.Overlay;
import com.povrax.aicompanion.client.DebugOverlayState.State;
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

    /** Apply a single cycle, or complete a double from the gesture's initial state. */
    public static void toggle(Minecraft minecraft) {
        long now = System.currentTimeMillis();
        if (now - lastHandledAt < DUPLICATE_EVENT_MS) {
            return;
        }
        lastHandledAt = now;
        if (pending && now - pendingAt <= DOUBLE_PRESS_MS) {
            pending = false;
            State initial = new State(initialOverlay, initialFocused);
            transition(minecraft, DebugOverlayState.doublePress(initial));
            return;
        }
        initialOverlay = overlay;
        initialFocused = focused;
        pending = true;
        pendingAt = now;
        State initial = new State(initialOverlay, initialFocused);
        transition(minecraft, DebugOverlayState.single(initial));
    }

    /** Change visibility/focus without letting Screen removal close the live HUD. */
    private static void transition(Minecraft minecraft, State state) {
        if (state.overlay() == Overlay.HIDDEN) {
            hide(minecraft);
            return;
        }
        overlay = state.overlay();
        focused = state.focused();
        if (focused) {
            open(minecraft);
        } else if (isOverlayScreen(minecraft.screen)) {
            minecraft.setScreen(null);
        }
    }

    private static void hide(Minecraft minecraft) {
        overlay = Overlay.HIDDEN;
        focused = false;
        if (isOverlayScreen(minecraft.screen)) {
            minecraft.setScreen(null);
        }
    }

    /** Fully hide the active overlay and release its Screen, if present. */
    public static void close(Minecraft minecraft) {
        hide(minecraft);
        pending = false;
        lastHandledAt = 0;
    }

    /** Keep a live HUD after its focused Screen is removed. */
    public static void screenClosed(Minecraft minecraft) {
        if (focused && minecraft.screen == null) {
            focused = false;
        }
    }

    private static void open(Minecraft minecraft) {
        Screen current = minecraft.screen;
        boolean correctScreen = overlay == Overlay.CONSOLE
                ? current instanceof CompanionConsoleScreen
                : current instanceof CompanionDebugScreen;
        if (!correctScreen) {
            Screen screen = overlay == Overlay.CONSOLE
                    ? new CompanionConsoleScreen() : new CompanionDebugScreen();
            minecraft.setScreen(screen);
        }
    }

    private static boolean isOverlayScreen(Screen screen) {
        return screen instanceof CompanionDebugScreen || screen instanceof CompanionConsoleScreen;
    }
}
