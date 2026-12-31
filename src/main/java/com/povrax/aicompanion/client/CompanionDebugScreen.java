package com.povrax.aicompanion.client;
import com.povrax.aicompanion.core.CompanionDebugEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import java.util.List;
/** Draggable debug window that can also render as a persistent client HUD. */
public final class CompanionDebugScreen extends Screen {
    private static final int MIN_W = 280;
    private static final int MIN_H = 190;
    private static final int TITLE_H = 22;
    private static final int EDGE = 6;
    public static boolean companion3d;
    public static boolean player3d;
    public static volatile boolean systemLogEnabled = false;
    static { CompanionDebugEvents.registerSystemLogState(() -> systemLogEnabled); }
    public static void setSystemLogEnabled(boolean enabled) { systemLogEnabled = enabled; CompanionDebugEvents.systemLogEnabled = enabled; CompanionDebugLog.systemLogEnabled = enabled; }
    private static int winX = 40;
    private static int winY = 40;
    private static int winW = 380;
    private static int winH = 280;
    private static int scrollOffset;
    private boolean dragging;
    private int resizeMask;
    public CompanionDebugScreen() { super(Component.literal("3D Companion DEBUG")); }
    /** Draw the unfocused window and the independent 3D label from HudRenderCallback. */
    public static void renderHud(GuiGraphics graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        if (DebugKeyHandler.isDebugVisible() && !(minecraft.screen instanceof CompanionDebugScreen)) {
            renderWindow(graphics);
        }
        if (companion3d || player3d) {
            graphics.drawString(minecraft.font, "3D DEBUG: ON", 8, 8, 0xFFFFFFFF, false);
        }
    }
    @Override
    public boolean isPauseScreen() { return false; }
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) { }
    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) { super.render(graphics, mouseX, mouseY, delta); renderWindow(graphics); }
    private static void renderWindow(GuiGraphics graphics) {
        var font = Minecraft.getInstance().font;
        graphics.fill(winX, winY, winX + winW, winY + winH, 0xF0101010);
        graphics.fill(winX, winY, winX + winW, winY + TITLE_H, 0xF0303030);
        graphics.drawString(font, "3D Companion DEBUG", winX + 8, winY + 7, 0xFFFFFFFF, false);
        drawClose(graphics);
        for (int i = 0; i < 5; i++) {
            drawButton(graphics, i);
        }
        int logTop = winY + 120, logBottom = winY + winH - 8;
        int logLeft = winX + 8, logRight = winX + winW - 8;
        graphics.fill(logLeft, logTop, logRight, logBottom, 0xF0081018);
        List<String> lines = CompanionDebugLog.snapshot();
        int visible = CompanionLogView.visibleLines(logTop, logBottom);
        scrollOffset = clamp(scrollOffset, 0, Math.max(0, lines.size() - visible));
        int first = Math.max(0, lines.size() - visible - scrollOffset);
        int last = Math.min(lines.size(), first + visible);
        boolean scrollable = lines.size() > visible;
        int textLeft = logLeft + 4, textRight = logRight - (scrollable ? 7 : 3);
        graphics.enableScissor(logLeft, logTop, logRight, logBottom);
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
            graphics.fill(logRight - 3, trackTop, logRight - 1, trackBottom, 0x60202020);
            int thumbHeight = Math.min(trackHeight, Math.max(8, trackHeight * visible / lines.size()));
            int maxOffset = lines.size() - visible;
            int thumbY = trackTop + (trackHeight - thumbHeight) * (maxOffset - scrollOffset) / maxOffset;
            graphics.fill(logRight - 3, thumbY, logRight - 1, thumbY + thumbHeight, 0xFF80C0FF);
        }
    }
    private static void drawClose(GuiGraphics graphics) {
        int[] rect = closeRect();
        graphics.fill(rect[0], rect[1], rect[0] + rect[2], rect[1] + rect[3], 0xF0804040);
        graphics.drawString(Minecraft.getInstance().font, "X", rect[0] + 5, rect[1] + 4,
                0xFFFFFFFF, false);
    }
    private static int[] closeRect() {
        return new int[]{winX + winW - 20, winY + 3, 16, 16};
    }
    private static void drawButton(GuiGraphics graphics, int index) {
        int[] rect = buttonRect(index);
        boolean active = index == 2 ? companion3d : index == 3 ? player3d : index == 4 && systemLogEnabled;
        int color = active ? 0xF0207040 : 0xF0505050;
        graphics.fill(rect[0], rect[1], rect[0] + rect[2], rect[1] + rect[3], color);
        String label = switch (index) {
            case 0 -> "Copy Log";
            case 1 -> "Clear Log";
            case 2 -> "3D Companion DEBUG: " + (companion3d ? "ON" : "OFF");
            case 3 -> "Player 3D DEBUG: " + (player3d ? "ON" : "OFF");
            default -> "System Log: " + (systemLogEnabled ? "ON" : "OFF");
        };
        graphics.drawString(Minecraft.getInstance().font, label, rect[0] + 4, rect[1] + 5,
                0xFFFFFFFF, false);
    }
    private static int[] buttonRect(int index) {
        int buttonW = (winW - 24) / 2;
        int column = index % 2;
        int row = index / 2;
        return new int[]{winX + 8 + column * (buttonW + 8), winY + 42 + row * 24,
                buttonW, 18};
    }
    private static void activate(int index) {
        switch (index) {
            case 0 -> CompanionDebugLog.copy();
            case 1 -> CompanionDebugLog.clear();
            case 2 -> {
                companion3d = !companion3d;
                CompanionDebugLog.add("3D Companion DEBUG: " + (companion3d ? "ON" : "OFF"));
            }
            case 3 -> {
                player3d = !player3d;
                CompanionDebugLog.add("Player 3D DEBUG: " + (player3d ? "ON" : "OFF"));
            }
            case 4 -> {
                setSystemLogEnabled(!systemLogEnabled);
                CompanionDebugLog.add("System Log: " + (systemLogEnabled ? "ON" : "OFF"));
            }
            default -> {
            }
        }
    }
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (inside(closeRect(), mouseX, mouseY)) {
                DebugKeyHandler.close(minecraft);
                return true;
            }
            for (int i = 0; i < 5; i++) {
                if (inside(buttonRect(i), mouseX, mouseY)) {
                    activate(i);
                    return true;
                }
            }
            if (mouseX >= winX && mouseX <= winX + winW && mouseY >= winY
                    && mouseY <= winY + TITLE_H) {
                dragging = true;
                return true;
            }
            resizeMask = resizeMask(mouseX, mouseY);
            if (resizeMask != 0) {
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (dragging) {
            winX = clamp(winX + (int) Math.round(deltaX), 0, Math.max(0, this.width - winW));
            winY = clamp(winY + (int) Math.round(deltaY), 0, Math.max(0, this.height - winH));
            return true;
        }
        if (resizeMask != 0) {
            resize(deltaX, deltaY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }
    private void resize(double deltaX, double deltaY) {
        if ((resizeMask & 1) != 0) {
            int newX = clamp(winX + (int) Math.round(deltaX), 0, winX + winW - MIN_W);
            winW += winX - newX;
            winX = newX;
        }
        if ((resizeMask & 2) != 0) {
            winW = clamp(winW + (int) Math.round(deltaX), MIN_W,
                    Math.max(MIN_W, this.width - winX));
        }
        if ((resizeMask & 4) != 0) {
            int newY = clamp(winY + (int) Math.round(deltaY), 0, winY + winH - MIN_H);
            winH += winY - newY;
            winY = newY;
        }
        if ((resizeMask & 8) != 0) {
            winH = clamp(winH + (int) Math.round(deltaY), MIN_H,
                    Math.max(MIN_H, this.height - winY));
        }
    }
    private int resizeMask(double mouseX, double mouseY) {
        if (mouseX < winX - EDGE || mouseX > winX + winW + EDGE
                || mouseY < winY - EDGE || mouseY > winY + winH + EDGE) {
            return 0;
        }
        int mask = 0;
        if (mouseX <= winX + EDGE) mask |= 1;
        if (mouseX >= winX + winW - EDGE) mask |= 2;
        if (mouseY <= winY + EDGE) mask |= 4;
        if (mouseY >= winY + winH - EDGE) mask |= 8;
        return mask;
    }
    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging || resizeMask != 0) {
            dragging = false;
            resizeMask = 0;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int logTop = winY + 120;
        int logBottom = winY + winH - 8;
        if (mouseX >= winX + 8 && mouseX <= winX + winW - 8
                && mouseY >= logTop && mouseY <= logBottom) {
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
    private static boolean inside(int[] rect, double mouseX, double mouseY) {
        return mouseX >= rect[0] && mouseX <= rect[0] + rect[2]
                && mouseY >= rect[1] && mouseY <= rect[1] + rect[3];
    }
    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
