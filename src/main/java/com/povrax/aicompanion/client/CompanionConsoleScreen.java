package com.povrax.aicompanion.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** Non-pausing, top-down translucent debug console with a draggable bottom edge. */
public final class CompanionConsoleScreen extends Screen {
    private static final int MIN_H = 80;
    private static final int EDGE = 6;
    private static int consoleH = 180;
    private boolean resizing;

    public CompanionConsoleScreen() {
        super(Component.literal("Half-Life Debug Console"));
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
        int height = currentHeight();
        graphics.fill(0, 0, width, height, 0xB0101018);
        graphics.fill(0, 0, width, 22, 0xD0303038);
        graphics.drawString(font, "Half-Life Debug Console", 8, 7, 0xFFFFFFFF, false);
        drawButton(graphics, copyRect(), "Copy Log");
        drawButton(graphics, clearRect(), "Clear Log");
        int logTop = 28;
        int logBottom = Math.max(logTop + 10, height - 12);
        graphics.fill(0, logTop, width, logBottom, 0xB0081018);
        List<String> lines = CompanionDebugLog.snapshot();
        int visible = Math.max(1, (logBottom - logTop) / 10);
        int first = Math.max(0, lines.size() - visible);
        for (int i = first; i < lines.size(); i++) {
            graphics.drawString(font, lines.get(i), 8, logTop + 4 + (i - first) * 10,
                    0xFF80FF80, false);
        }
        graphics.fill(0, height - 4, width, height, 0xFF80C0FF);
    }

    private void drawButton(GuiGraphics graphics, int[] rect, String label) {
        graphics.fill(rect[0], rect[1], rect[0] + rect[2], rect[1] + rect[3], 0xF0505060);
        graphics.drawString(font, label, rect[0] + 4, rect[1] + 4, 0xFFFFFFFF, false);
    }

    private int[] copyRect() {
        return new int[]{width - 164, 3, 76, 16};
    }

    private int[] clearRect() {
        return new int[]{width - 82, 3, 76, 16};
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (inside(copyRect(), mouseX, mouseY)) {
                CompanionDebugLog.copy();
                return true;
            }
            if (inside(clearRect(), mouseX, mouseY)) {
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
        DebugKeyHandler.close(minecraft);
    }

    private int currentHeight() {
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
