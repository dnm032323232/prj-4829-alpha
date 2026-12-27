package com.povrax.aicompanion.spawn;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;

/** Builds an independent profile and best-effort copies a real player's texture properties. */
final class CompanionSkin {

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
