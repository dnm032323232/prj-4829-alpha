package com.povrax.aicompanion.spawn;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Builds independent profiles and changes appearance without changing name or UUID. */
public final class CompanionSkin {
    private static final ExecutorService SKIN_EXECUTOR = Executors.newCachedThreadPool(runnable -> {
        Thread thread = new Thread(runnable, "companion-skin-lookup");
        thread.setDaemon(true);
        return thread;
    });

    private CompanionSkin() {
    }

    /** Random UUID profile; texture copying is best-effort and not a signature guarantee. */
    static GameProfile buildProfile(String name) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), name);
        GameProfile real = fetchRealProfile(name);
        if (real != null) {
            for (Property property : real.getProperties().get("textures")) {
                profile.getProperties().put("textures", property);
            }
        }
        return profile;
    }

    /** Copy an online player's textures immediately, or fetch the Mojang profile asynchronously. */
    public static boolean changeSkin(CompanionPlayer companion, String playerName) {
        MinecraftServer server = companion.getServer();
        if (server == null || companion.isRemoved()) {
            return false;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.getName().getString().equalsIgnoreCase(playerName)
                    && copyTextures(companion, player.getGameProfile())) {
                return true;
            }
        }
        SKIN_EXECUTOR.submit(() -> {
            GameProfile profile = fetchRealProfile(playerName);
            if (profile != null) {
                server.execute(() -> copyTextures(companion, profile));
            }
        });
        return true;
    }

    /** Change only the skin model metadata in the existing texture property. */
    public static boolean changeModel(CompanionPlayer companion, boolean slim) {
        Property property = texture(companion.getGameProfile());
        if (property == null || companion.isRemoved()) {
            return false;
        }
        try {
            String json = new String(Base64.getDecoder().decode(property.getValue()), StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            JsonObject textures = root.getAsJsonObject("textures");
            JsonObject skin = textures == null ? null : textures.getAsJsonObject("SKIN");
            if (skin == null) {
                return false;
            }
            if (slim) {
                JsonObject metadata = skin.has("metadata") && skin.get("metadata").isJsonObject()
                        ? skin.getAsJsonObject("metadata") : new JsonObject();
                metadata.addProperty("model", "slim");
                skin.add("metadata", metadata);
            } else {
                skin.remove("metadata");
            }
            String value = Base64.getEncoder().encodeToString(
                    root.toString().getBytes(StandardCharsets.UTF_8));
            setTexture(companion, new Property("textures", value, property.getSignature()));
            CompanionAppearance.refresh(companion);
            return true;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private static boolean copyTextures(CompanionPlayer companion, GameProfile source) {
        if (companion.isRemoved()) {
            return false;
        }
        Property property = texture(source);
        if (property == null) {
            return false;
        }
        setTexture(companion, property);
        CompanionAppearance.refresh(companion);
        return true;
    }

    private static Property texture(GameProfile profile) {
        for (Property property : profile.getProperties().get("textures")) {
            return property;
        }
        return null;
    }

    private static void setTexture(CompanionPlayer companion, Property property) {
        companion.getGameProfile().getProperties().removeAll("textures");
        companion.getGameProfile().getProperties().put("textures", property);
    }

    /** Async Mojang lookup (api.mojang.com + sessionserver). Returns null on any failure. */
    private static GameProfile fetchRealProfile(String name) {
        try {
            HttpClient client = HttpClient.newHttpClient();
            HttpRequest idRequest = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.mojang.com/users/profiles/minecraft/" + name))
                    .timeout(Duration.ofSeconds(10)).GET().build();
            HttpResponse<String> idResponse = client.send(idRequest, HttpResponse.BodyHandlers.ofString());
            if (idResponse.statusCode() != 200) {
                return null;
            }
            JsonObject idObject = JsonParser.parseString(idResponse.body()).getAsJsonObject();
            String dashed = dashUuid(idObject.get("id").getAsString());
            UUID uuid = UUID.fromString(dashed);
            HttpRequest profileRequest = HttpRequest.newBuilder()
                    .uri(URI.create("https://sessionserver.mojang.com/session/minecraft/profile/"
                            + dashed + "?unsigned=false"))
                    .timeout(Duration.ofSeconds(10)).GET().build();
            HttpResponse<String> profileResponse = client.send(
                    profileRequest, HttpResponse.BodyHandlers.ofString());
            if (profileResponse.statusCode() != 200) {
                return new GameProfile(uuid, name);
            }
            JsonObject profileObject = JsonParser.parseString(profileResponse.body()).getAsJsonObject();
            GameProfile result = new GameProfile(uuid, name);
            if (profileObject.has("properties")) {
                JsonArray properties = profileObject.getAsJsonArray("properties");
                for (int i = 0; i < properties.size(); i++) {
                    JsonObject property = properties.get(i).getAsJsonObject();
                    if ("textures".equals(property.get("name").getAsString())) {
                        result.getProperties().put("textures", new Property("textures",
                                property.get("value").getAsString(), property.get("signature").getAsString()));
                    }
                }
            }
            return result;
        } catch (Exception exception) {
            return null;
        }
    }

    private static String dashUuid(String compact) {
        return compact.substring(0, 8) + "-" + compact.substring(8, 12) + "-" + compact.substring(12, 16)
                + "-" + compact.substring(16, 20) + "-" + compact.substring(20, 32);
    }
}
