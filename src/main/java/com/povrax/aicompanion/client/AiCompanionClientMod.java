package com.povrax.aicompanion.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.InputConstants;
import net.minecraft.client.options.KeyMapping;
import org.lwjgl.glfw.GLFW;

/** Client-only entry point for the companion debug key and UI. */
public final class AiCompanionClientMod implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        KeyMapping debugKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.aicompanion.debug", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F9,
                "key.categories.aicompanion"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (debugKey.consumeClick()) {
                DebugKeyHandler.toggle(client);
            }
        });
    }
}
