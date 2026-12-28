package com.povrax.aicompanion.client;

/** Pure client-side F9 transitions; no Minecraft or screen objects are retained. */
final class DebugOverlayState {
    enum Overlay { HIDDEN, DEBUG, CONSOLE }

    record State(Overlay overlay, boolean focused) {
        State {
            if (overlay == null) {
                overlay = Overlay.HIDDEN;
            }
        }
    }

    private DebugOverlayState() {
    }

    static State single(State state) {
        return switch (state.overlay()) {
            case HIDDEN -> new State(Overlay.DEBUG, true);
            case DEBUG -> state.focused()
                    ? new State(Overlay.CONSOLE, true) : new State(Overlay.DEBUG, true);
            case CONSOLE -> state.focused()
                    ? new State(Overlay.HIDDEN, false) : new State(Overlay.CONSOLE, true);
        };
    }

    static State doublePress(State initial) {
        if (initial.overlay() == Overlay.HIDDEN) {
            return new State(Overlay.DEBUG, true);
        }
        return new State(initial.overlay(), !initial.focused());
    }
}
