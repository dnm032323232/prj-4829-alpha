package com.povrax.aicompanion.core;

import net.minecraft.core.BlockPos;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class CompanionSystemLogTest {
    private List<String> lines;
    private Consumer<String> listener;

    @Before
    public void setUp() {
        CompanionDebugEvents.systemLogEnabled = false;
        CompanionDebugEvents.setTickSupplier(() -> 0L);
    }

    @After
    public void tearDown() {
        if (listener != null) CompanionDebugEvents.unregisterLogListener(listener);
        CompanionDebugEvents.systemLogEnabled = false;
        CompanionDebugEvents.setTickSupplier(() -> 0L);
    }

    private void capture() {
        lines = new ArrayList<>();
        listener = lines::add;
        CompanionDebugEvents.registerLogListener(listener);
    }

    @Test
    public void callSiteAndTraceFormatUseTickAndApplicationFrame() {
        capture();
        CompanionDebugEvents.setTickSupplier(() -> 42L);
        CompanionDebugEvents.systemLogEnabled = true;
        CompanionDebugEvents.trace("DECISION", "details");
        assertEquals(1, lines.size());
        assertEquals("[T=42] [com.povrax.aicompanion.core.CompanionSystemLogTest#callSiteAndTraceFormatUseTickAndApplicationFrame] DECISION | details", lines.get(0));
    }

    @Test
    public void exceptionChainKeepsEveryCauseAndFrame() {
        IllegalArgumentException cause = new IllegalArgumentException("cause");
        IllegalStateException error = new IllegalStateException("outer", cause);
        error.setStackTrace(new StackTraceElement[]{new StackTraceElement("example.Outer", "run", "Outer.java", 10)});
        cause.setStackTrace(new StackTraceElement[]{new StackTraceElement("example.Cause", "fail", "Cause.java", 20)});
        List<String> formatted = CompanionDebugEvents.exceptionLines(error);
        assertEquals("java.lang.IllegalStateException: outer", formatted.get(0));
        assertTrue(formatted.contains("\tat example.Outer.run(Outer.java:10)"));
        assertTrue(formatted.contains("Caused by: java.lang.IllegalArgumentException: cause"));
        assertTrue(formatted.contains("\tat example.Cause.fail(Cause.java:20)"));
    }

    @Test
    public void blackboardDiffReportsOnlyChangedFieldsInOrder() {
        CompanionBlackboard board = new CompanionBlackboard();
        CompanionBlackboard.Snapshot before = board.snapshot();
        board.aiSwimming = true;
        board.aiSurfacePoseLockTicks = 3;
        board.aiAscentTarget = BlockPos.ZERO;
        List<String> changes = board.diff(before, board.snapshot(), "TestModule");
        assertEquals(3, changes.size());
        assertEquals("[BLACKBOARD_DIFF] module=TestModule aiSwimming: false -> true", changes.get(0));
        assertTrue(changes.get(1).contains("aiSurfacePoseLockTicks: 0 -> 3"));
        assertTrue(changes.get(2).contains("aiAscentTarget:"));
    }

    @Test
    public void moduleCrashRethrowsOriginalAndEmitsDiffAndStack() {
        capture();
        CompanionDebugEvents.systemLogEnabled = true;
        CompanionDebugEvents.setTickSupplier(() -> 7L);
        CompanionBlackboard board = new CompanionBlackboard();
        RuntimeException failure = new IllegalStateException("boom");
        CompanionModule module = new CompanionModule() {
            @Override
            public void tick(CompanionBlackboard current, CompanionPlayer self) {
                current.aiSwimming = true;
                throw failure;
            }
        };
        try {
            CompanionSystemLog.moduleTick(module, board, null);
            fail("Expected the module failure");
        } catch (RuntimeException caught) {
            assertSame(failure, caught);
        }
        assertTrue(lines.stream().anyMatch(line -> line.contains("[BLACKBOARD_DIFF] module=")
                && line.contains("aiSwimming: false -> true")));
        assertTrue(lines.stream().anyMatch(line -> line.contains("CRASH | java.lang.IllegalStateException: boom")));
        assertTrue(lines.stream().anyMatch(line -> line.contains("\tat ")));
    }
}
