package com.povrax.aicompanion.client;

import com.povrax.aicompanion.core.CompanionDebugEvents;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.List;
import java.util.function.Consumer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CompanionDebugLogTest {
    @Before
    public void setUp() {
        CompanionDebugScreen.setSystemLogEnabled(false);
        CompanionDebugLog.clear();
    }

    @After
    public void tearDown() {
        CompanionDebugScreen.setSystemLogEnabled(false);
        CompanionDebugLog.clear();
    }

    @Test
    public void retentionKeepsTheNewest2500Lines() {
        assertEquals(2500, CompanionDebugLog.MAX_LINES);
        for (int i = 0; i < 2600; i++) CompanionDebugLog.add("line-" + i);
        List<String> snapshot = CompanionDebugLog.snapshot();
        assertEquals(2500, snapshot.size());
        assertEquals("line-100", snapshot.get(0));
        assertEquals("line-2599", snapshot.get(2499));
    }

    @Test
    public void screenToggleSynchronizesFlagsAndTraceGate() {
        Consumer<String> listener = CompanionDebugLog::add;
        CompanionDebugEvents.registerLogListener(listener);
        try {
            CompanionDebugScreen.setSystemLogEnabled(true);
            assertTrue(CompanionDebugEvents.systemLogEnabled);
            assertTrue(CompanionDebugLog.systemLogEnabled);
            assertTrue(CompanionDebugScreen.systemLogEnabled);
            CompanionDebugEvents.trace("TOGGLE", "on");
            assertEquals(1, CompanionDebugLog.snapshot().size());
            CompanionDebugScreen.setSystemLogEnabled(false);
            assertFalse(CompanionDebugEvents.systemLogEnabled);
            assertFalse(CompanionDebugLog.systemLogEnabled);
            assertFalse(CompanionDebugScreen.systemLogEnabled);
            CompanionDebugEvents.trace("TOGGLE", "off");
            assertEquals(1, CompanionDebugLog.snapshot().size());
        } finally {
            CompanionDebugEvents.unregisterLogListener(listener);
        }
    }
}
