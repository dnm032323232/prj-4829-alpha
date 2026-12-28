package com.povrax.aicompanion.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/** Shared clipped, bottom-anchored log rendering for the debug and console screens. */
public final class CompanionLogView {
    private static final int LINE_HEIGHT = 10;
    private static final int TEXT_PADDING = 4;
    private static final int SCROLLBAR_WIDTH = 2;

    private CompanionLogView() {
    }

    public static int visibleLines(int top, int bottom) {
        return Math.max(1, (bottom - top - 4) / LINE_HEIGHT);
    }

    /** Scroll one line per wheel notch; positive Y reveals older lines. */
    public static int scroll(int offset, double scrollY, int lineCount, int visible) {
        int direction = scrollY > 0.0 ? 1 : scrollY < 0.0 ? -1 : 0;
        return clamp(offset + direction, lineCount, visible);
    }

    /** Draw only the visible log rows and return the clamped bottom-relative offset. */
    public static int render(GuiGraphics graphics, Font font, List<String> lines,
                             int left, int top, int right, int bottom, int offset) {
        int visible = visibleLines(top, bottom);
        offset = clamp(offset, lines.size(), visible);
        int first = Math.max(0, lines.size() - visible - offset);
        int last = Math.min(lines.size(), first + visible);
        boolean scrollable = lines.size() > visible;
        int textLeft = left + TEXT_PADDING;
        int textRight = right - (scrollable ? 7 : 3);
        graphics.enableScissor(left, top, right, bottom);
        try {
            for (int i = first; i < last; i++) {
                String text = font.plainSubstrByWidth(lines.get(i),
                        Math.max(0, textRight - textLeft));
                graphics.drawString(font, text, textLeft, top + TEXT_PADDING + (i - first) * LINE_HEIGHT,
                        0xFF80FF80, false);
            }
        } finally {
            graphics.disableScissor();
        }
        if (scrollable) {
            drawScrollbar(graphics, right - 3, top + 2, bottom - 2, lines.size(), visible, offset);
        }
        return offset;
    }

    private static int clamp(int offset, int lineCount, int visible) {
        return Math.max(0, Math.min(offset, Math.max(0, lineCount - visible)));
    }

    private static void drawScrollbar(GuiGraphics graphics, int x, int top, int bottom,
                                      int lineCount, int visible, int offset) {
        int trackHeight = bottom - top;
        if (trackHeight <= 0) {
            return;
        }
        graphics.fill(x, top, x + SCROLLBAR_WIDTH, bottom, 0x60202020);
        int thumbHeight = Math.min(trackHeight, Math.max(8, trackHeight * visible / lineCount));
        int maxOffset = lineCount - visible;
        int thumbY = top + (trackHeight - thumbHeight) * offset / maxOffset;
        graphics.fill(x, thumbY, x + SCROLLBAR_WIDTH, thumbY + thumbHeight, 0xFF80C0FF);
    }
}
