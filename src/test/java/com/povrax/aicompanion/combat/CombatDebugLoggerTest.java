package com.povrax.aicompanion.combat;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.BeforeClass;
import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertTrue;

public class CombatDebugLoggerTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void dedicatedFileContainsXrayAndDecisionFields() throws Exception {
        Path directory = Files.createTempDirectory("combat-log-test");
        Path log = directory.resolve("combat.log");
        String previous = System.getProperty("aicompanion.combat.log");
        System.setProperty("aicompanion.combat.log", log.toString());
        CombatDebugLogger.reset();
        try {
            CombatDebugLogger.tick(null, null, null, "ENGAGE_APPROACH", "test-reason");
            String text = Files.readString(log);
            assertTrue(text.contains("[COMBAT_XRAY]"));
            assertTrue(text.contains("[COMBAT_DECISION]"));
            assertTrue(text.contains("target=none"));
            assertTrue(text.contains("branch=ENGAGE_APPROACH"));
            assertTrue(text.contains("zza=NaN"));
            assertTrue(text.contains("reason=test-reason"));
        } finally {
            CombatDebugLogger.reset();
            if (previous == null) System.clearProperty("aicompanion.combat.log");
            else System.setProperty("aicompanion.combat.log", previous);
        }
    }
}
