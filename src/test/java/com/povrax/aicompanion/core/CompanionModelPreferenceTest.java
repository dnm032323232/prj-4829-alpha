package com.povrax.aicompanion.core;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class CompanionModelPreferenceTest {
    @Test
    public void preferenceDoesNotRewriteSignedTextures() {
        GameProfile profile = new GameProfile(UUID.randomUUID(), "companion");
        Property textures = new Property("textures", "signed-value", "signed-signature");
        profile.getProperties().put("textures", textures);
        CompanionModelPreference.write(profile, true);
        Property stored = profile.getProperties().get("textures").iterator().next();
        assertSame(textures, stored);
        assertEquals("signed-value", stored.value());
        assertEquals("signed-signature", stored.signature());
        assertTrue(CompanionModelPreference.read(profile));
    }

    @Test
    public void textureMetadataIsReadWithoutMutation() {
        String json = "{\"textures\":{\"SKIN\":{\"metadata\":{\"model\":\"slim\"}}}}";
        String value = Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        Property texture = new Property("textures", value, "signature");
        assertEquals(Boolean.TRUE, CompanionModelPreference.fromTexture(texture));
        assertEquals(value, texture.value());
        assertEquals("signature", texture.signature());
    }
}
