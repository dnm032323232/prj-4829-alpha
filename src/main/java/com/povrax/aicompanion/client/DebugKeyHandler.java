package com.povrax.aicompanion.client;

import net.minecraft.client.Minecraft;

/** Toggles only the client debug screen; no server state is accessed here. */
public final class DebugKeyHandler {

    private DebugKeyHandler() {
    }

    public static void toggle(Minecraft minecraft) {
        if (minecraft.screen instanceof CompanionDebugScreen) {
            minecraft.setScreen(null);
        } else {
            minecraft.setScreen(new CompanionDebugScreen());
        }
    }

    public static void close(Minecraft minecraft) {
        if (minecraft.screen instanceof CompanionDebugScreen) {
            minecraft.setScreen(null);
        }
    }
}
