package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionDebugEvents;
import net.minecraft.core.BlockPos;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class DebugLoggerTest {
    private final List<String> lines = new ArrayList<>();
    private Consumer<String> listener;
    private boolean previousLogState;

    @Before public void setUp() {
        DebugLogger.reset();
        lines.clear();
        listener = lines::add;
        previousLogState = CompanionDebugEvents.systemLogEnabled;
        CompanionDebugEvents.systemLogEnabled = true;
        CompanionDebugEvents.registerLogListener(listener);
    }

    @After public void tearDown() {
        CompanionDebugEvents.unregisterLogListener(listener);
        CompanionDebugEvents.systemLogEnabled = previousLogState;
        DebugLogger.reset();
    }

    @Test public void perfFormatContainsEveryMeasurement() {
        String line = DebugLogger.format(1.23456, 2.0, 3.0, 4.0, 5.0, 6);
        assertTrue(line.startsWith("totalMs=1.235 | terrainMs=2.000"));
        assertTrue(line.contains("astarMs=3.000"));
        assertTrue(line.contains("vanillaMs=4.000"));
        assertTrue(line.contains("aquaticMs=5.000"));
        assertTrue(line.endsWith("companions=6"));
    }

    @Test public void heartbeatUsesTwentyTickBoundaryAndCompanionCount() {
        DebugLogger.begin(20, "one");
        DebugLogger.record(1_000_000L);
        DebugLogger.begin(20, "two");
        DebugLogger.record(1_000_000L);
        DebugLogger.begin(21, "three");
        assertEquals(1, lines.size());
        assertTrue(lines.get(0).contains("PERF | totalMs=2.000"));
        assertTrue(lines.get(0).contains("companions=2"));
    }

    @Test public void slowTickEmitsImmediatelyButExactThresholdDoesNot() {
        DebugLogger.begin(1, "one");
        DebugLogger.record(8_000_000L);
        assertTrue(lines.isEmpty());
        DebugLogger.begin(2, "two");
        DebugLogger.record(8_000_001L);
        assertEquals(1, lines.size());
        assertTrue(lines.get(0).contains("PERF | totalMs=8.000"));
    }

    @Test public void aNewTickFlushesThePreviousHeartbeatOnlyOnce() {
        DebugLogger.begin(20, "one");
        DebugLogger.record(1_000_000L);
        DebugLogger.begin(21, "two");
        DebugLogger.begin(22, "three");
        assertEquals(1, lines.size());
    }

    @Test public void routeDiagFormatContainsCompactFields() {
        BlockPos pos = new BlockPos(1, 64, 2), goal = new BlockPos(4, 65, 2), block = new BlockPos(2, 64, 2);
        assertEquals("pos=" + pos + " | goal=" + goal + " | block=" + block + " | reason=empty-route",
                DebugLogger.formatRouteDiag(pos, goal, block, "empty-route"));
    }

    @Test public void routeDiagEmitsCompactLine() {
        BlockPos pos = BlockPos.ZERO, goal = pos.east(), block = pos.south();
        DebugLogger.routeDiag(pos, goal, block, "stalled");
        assertEquals(1, lines.size());
        assertTrue(lines.get(0).startsWith("ROUTE_DIAG | pos="));
        assertTrue(lines.get(0).endsWith(" | reason=stalled"));
    }
}
