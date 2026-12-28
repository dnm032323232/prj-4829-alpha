package com.povrax.aicompanion.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** Translucent console curtain with a persistent unfocused HUD representation. */
public final class CompanionConsoleScreen extends Screen {
    private static final int MIN_H = 80;
    private static final int EDGE = 6;
    private static int consoleH = 180;
    private static int scrollOffset;
    private boolean resizing;

    public CompanionConsoleScreen() {
        super(Component.literal("Half-Life Debug Console"));
    }

    public static void renderHud(GuiGraphics graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        if (DebugKeyHandler.isConsoleVisible() && !(minecraft.screen instanceof CompanionConsoleScreen)) {
            int width = minecraft.getWindow().getGuiScaledWidth();
            int height = minecraft.getWindow().getGuiScaledHeight();
            renderConsole(graphics, width, height);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // The top curtain is translucent; do not draw the vanilla menu background.
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        renderConsole(graphics, width, height);
    }

    private static void renderConsole(GuiGraphics graphics, int width, int height) {
        var font = Minecraft.getInstance().font;
        int currentHeight = currentHeight(height);
        graphics.fill(0, 0, width, currentHeight, 0xB0101018);
        graphics.fill(0, 0, width, 22, 0xD0303038);
        graphics.drawString(font, "Half-Life Debug Console", 8, 7, 0xFFFFFFFF, false);
        drawButton(graphics, copyRect(width), "Copy Log");
        drawButton(graphics, clearRect(width), "Clear Log");
        drawClose(graphics, width);
        int logTop = 28, logBottom = Math.max(logTop + 10, currentHeight - 12);
        graphics.fill(0, logTop, width, logBottom, 0xB0081018);
        List<String> lines = CompanionDebugLog.snapshot();
        int visible = CompanionLogView.visibleLines(logTop, logBottom);
        scrollOffset = clamp(scrollOffset, 0, Math.max(0, lines.size() - visible));
        int first = Math.max(0, lines.size() - visible - scrollOffset);
        int last = Math.min(lines.size(), first + visible);
        boolean scrollable = lines.size() > visible;
        int textLeft = 4, textRight = width - (scrollable ? 7 : 3);
        graphics.enableScissor(0, logTop, width, logBottom);
        try {
            for (int i = first; i < last; i++) {
                String text = font.plainSubstrByWidth(lines.get(i), Math.max(0, textRight - textLeft));
                graphics.drawString(font, text, textLeft, logTop + 4 + (i - first) * 10, 0xFF80FF80, false);
            }
        } finally {
            graphics.disableScissor();
        }
        if (scrollable) {
            int trackTop = logTop + 2, trackBottom = logBottom - 2, trackHeight = trackBottom - trackTop;
            graphics.fill(width - 3, trackTop, width - 1, trackBottom, 0x60202020);
            int thumbHeight = Math.min(trackHeight, Math.max(8, trackHeight * visible / lines.size()));
            int maxOffset = lines.size() - visible;
            int thumbY = trackTop + (trackHeight - thumbHeight) * (maxOffset - scrollOffset) / maxOffset;
            graphics.fill(width - 3, thumbY, width - 1, thumbY + thumbHeight, 0xFF80C0FF);
        }
        graphics.fill(0, currentHeight - 4, width, currentHeight, 0xFF80C0FF);
    }

    private static void drawButton(GuiGraphics graphics, int[] rect, String label) {
        graphics.fill(rect[0], rect[1], rect[0] + rect[2], rect[1] + rect[3], 0xF0505060);
        graphics.drawString(Minecraft.getInstance().font, label, rect[0] + 4, rect[1] + 4,
                0xFFFFFFFF, false);
    }

    private static void drawClose(GuiGraphics graphics, int width) {
        int[] rect = closeRect(width);
        graphics.fill(rect[0], rect[1], rect[0] + rect[2], rect[1] + rect[3], 0xF0804040);
        graphics.drawString(Minecraft.getInstance().font, "X", rect[0] + 5, rect[1] + 4,
                0xFFFFFFFF, false);
    }

    private static int[] copyRect(int width) {
        return new int[]{width - 246, 3, 76, 16};
    }

    private static int[] clearRect(int width) {
        return new int[]{width - 164, 3, 76, 16};
    }

    private static int[] closeRect(int width) {
        return new int[]{width - 22, 3, 16, 16};
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (inside(closeRect(width), mouseX, mouseY)) {
                DebugKeyHandler.close(minecraft);
                return true;
            }
            if (inside(copyRect(width), mouseX, mouseY)) {
                CompanionDebugLog.copy();
                return true;
            }
            if (inside(clearRect(width), mouseX, mouseY)) {
                CompanionDebugLog.clear();
                return true;
            }
            if (mouseY >= currentHeight() - EDGE && mouseY <= currentHeight()) {
                resizing = true;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (resizing) {
            consoleH = clamp(consoleH + (int) Math.round(deltaY), MIN_H, Math.max(MIN_H, height));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (resizing) {
            resizing = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int logTop = 28;
        int logBottom = Math.max(logTop + 10, currentHeight() - 12);
        if (mouseX >= 0 && mouseX <= width && mouseY >= logTop && mouseY <= logBottom) {
            int visible = CompanionLogView.visibleLines(logTop, logBottom);
            scrollOffset = CompanionLogView.scroll(scrollOffset, scrollY,
                    CompanionDebugLog.snapshot().size(), visible);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_F9) {
            DebugKeyHandler.toggle(minecraft);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            DebugKeyHandler.close(minecraft);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        DebugKeyHandler.screenClosed(minecraft);
    }

    private int currentHeight() {
        return currentHeight(height);
    }

    private static int currentHeight(int height) {
        return clamp(consoleH, MIN_H, Math.max(MIN_H, height));
    }

    private static boolean inside(int[] rect, double mouseX, double mouseY) {
        return mouseX >= rect[0] && mouseX <= rect[0] + rect[2]
                && mouseY >= rect[1] && mouseY <= rect[1] + rect[3];
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
