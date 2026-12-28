package com.povrax.aicompanion.client;

import com.povrax.aicompanion.client.DebugOverlayState.Overlay;
import com.povrax.aicompanion.client.DebugOverlayState.State;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class DebugOverlayStateTest {
    @Test
    public void singleF9CyclesHiddenDebugConsoleAndHidden() {
        State hidden = new State(Overlay.HIDDEN, false);
        State debug = DebugOverlayState.single(hidden);
        State console = DebugOverlayState.single(debug);
        assertEquals(new State(Overlay.DEBUG, true), debug);
        assertEquals(new State(Overlay.CONSOLE, true), console);
        assertEquals(new State(Overlay.HIDDEN, false), DebugOverlayState.single(console));
    }

    @Test
    public void doubleF9TogglesFocusWithoutChangingTheInitialOverlay() {
        State debug = new State(Overlay.DEBUG, true);
        State console = new State(Overlay.CONSOLE, true);
        assertEquals(new State(Overlay.DEBUG, false), DebugOverlayState.doublePress(debug));
        assertEquals(new State(Overlay.DEBUG, true),
                DebugOverlayState.doublePress(new State(Overlay.DEBUG, false)));
        assertEquals(new State(Overlay.CONSOLE, false), DebugOverlayState.doublePress(console));
    }

    @Test
    public void hiddenDoubleHasNoConsoleMode() {
        assertEquals(new State(Overlay.DEBUG, true),
                DebugOverlayState.doublePress(new State(Overlay.HIDDEN, false)));
    }
}
