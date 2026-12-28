package com.povrax.aicompanion.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** Loader-neutral, companion-only model preference carried by PlayerInfo profile properties. */
public final class CompanionModelPreference {
    public static final String PROFILE_PROPERTY = "aicompanion:slim";

    private CompanionModelPreference() {
    }

    /** Returns null for real players and profiles without this mod's preference. */
    public static Boolean read(GameProfile profile) {
        if (profile == null) {
            return null;
        }
        for (Property property : profile.getProperties().get(PROFILE_PROPERTY)) {
            return Boolean.valueOf(property.value());
        }
        return null;
    }

    public static boolean read(GameProfile profile, boolean fallback) {
        Boolean value = read(profile);
        return value == null ? fallback : value;
    }

    /** Writes only the unsigned companion preference, never the signed textures property. */
    public static void write(GameProfile profile, boolean slim) {
        profile.getProperties().removeAll(PROFILE_PROPERTY);
        profile.getProperties().put(PROFILE_PROPERTY,
                new Property(PROFILE_PROPERTY, Boolean.toString(slim)));
    }

    /** Reads model metadata without modifying the texture value or its signature. */
    public static Boolean fromTexture(Property texture) {
        if (texture == null) {
            return null;
        }
        try {
            String json = new String(Base64.getDecoder().decode(texture.value()), StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            JsonObject textures = root.getAsJsonObject("textures");
            JsonObject skin = textures == null ? null : textures.getAsJsonObject("SKIN");
            if (skin == null) {
                return null;
            }
            if (!skin.has("metadata") || !skin.get("metadata").isJsonObject()) {
                return false;
            }
            JsonObject metadata = skin.getAsJsonObject("metadata");
            if (!metadata.has("model")) {
                return false;
            }
            return "slim".equals(metadata.get("model").getAsString());
        } catch (RuntimeException exception) {
            return null;
        }
    }
}
