package com.povrax.aicompanion.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Original camera-relative debug lines for companion and player modes. */
public final class DebugWorldRenderer {
    private static final float LINE_WIDTH = 3.0F;
    private static final float ROUTE_WIDTH = 4.0F;
    private static final double VIEW_DISTANCE = 3.0;

    private DebugWorldRenderer() {
    }

    public static void render(WorldRenderContext context) {
        if (!CompanionDebugScreen.companion3d && !CompanionDebugScreen.player3d) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        List<Line> lines = new ArrayList<>();
        List<Line> routes = new ArrayList<>();
        if (CompanionDebugScreen.companion3d) {
            addCompanions(lines, routes, minecraft);
        }
        if (CompanionDebugScreen.player3d) {
            addPlayer(lines, routes, minecraft);
        }
        if (!lines.isEmpty() || !routes.isEmpty()) {
            draw(context, lines, routes);
        }
    }

    private static void addCompanions(List<Line> lines, List<Line> routes, Minecraft minecraft) {
        Map<UUID, CompanionDebugBridge.Visual> visuals = new HashMap<>();
        for (CompanionDebugBridge.Visual visual : CompanionDebugBridge.visuals()) {
            visuals.put(visual.frame().id(), visual);
        }
        for (Player player : minecraft.level.players()) {
            if (player.isLocalPlayer()) {
                continue;
            }
            CompanionDebugBridge.Visual visual = visuals.get(player.getUUID());
            if (visual == null) {
                continue;
            }
            Vec3 eye = player.getEyePosition();
            box(lines, player.getBoundingBox(), 0.1F, 1.0F, 0.1F);
            line(lines, eye, eye.add(player.getLookAngle().scale(VIEW_DISTANCE)), 1.0F, 1.0F, 0.1F);
            trail(lines, visual.trail(), 1.0F, 0.5F, 0.1F);
            route(routes, visual.frame().route(), 1.0F, 0.1F, 0.8F);
        }
    }

    private static void addPlayer(List<Line> lines, List<Line> routes, Minecraft minecraft) {
        Player player = minecraft.player;
        if (player == null) {
            return;
        }
        box(lines, player.getBoundingBox(), 0.1F, 0.4F, 1.0F);
        trail(lines, CompanionDebugBridge.playerTrail(player.getUUID()), 0.4F, 0.8F, 1.0F);
        for (CompanionDebugBridge.Visual visual : CompanionDebugBridge.visuals()) {
            route(routes, visual.frame().route(), 0.7F, 0.2F, 1.0F);
        }
    }

    private static void box(List<Line> lines, AABB b, float r, float g, float bl) {
        line(lines, new Vec3(b.minX, b.minY, b.minZ), new Vec3(b.maxX, b.minY, b.minZ), r, g, bl);
        line(lines, new Vec3(b.minX, b.minY, b.maxZ), new Vec3(b.maxX, b.minY, b.maxZ), r, g, bl);
        line(lines, new Vec3(b.minX, b.maxY, b.minZ), new Vec3(b.maxX, b.maxY, b.minZ), r, g, bl);
        line(lines, new Vec3(b.minX, b.maxY, b.maxZ), new Vec3(b.maxX, b.maxY, b.maxZ), r, g, bl);
        line(lines, new Vec3(b.minX, b.minY, b.minZ), new Vec3(b.minX, b.maxY, b.minZ), r, g, bl);
        line(lines, new Vec3(b.maxX, b.minY, b.minZ), new Vec3(b.maxX, b.maxY, b.minZ), r, g, bl);
        line(lines, new Vec3(b.minX, b.minY, b.maxZ), new Vec3(b.minX, b.maxY, b.maxZ), r, g, bl);
        line(lines, new Vec3(b.maxX, b.minY, b.maxZ), new Vec3(b.maxX, b.maxY, b.maxZ), r, g, bl);
        line(lines, new Vec3(b.minX, b.minY, b.minZ), new Vec3(b.minX, b.minY, b.maxZ), r, g, bl);
        line(lines, new Vec3(b.maxX, b.minY, b.minZ), new Vec3(b.maxX, b.minY, b.maxZ), r, g, bl);
        line(lines, new Vec3(b.minX, b.maxY, b.minZ), new Vec3(b.minX, b.maxY, b.maxZ), r, g, bl);
        line(lines, new Vec3(b.maxX, b.maxY, b.minZ), new Vec3(b.maxX, b.maxY, b.maxZ), r, g, bl);
    }

    private static void route(List<Line> lines, List<BlockPos> route, float r, float g, float b) {
        for (int i = 1; i < route.size(); i++) {
            line(lines, route.get(i - 1).getBottomCenter(), route.get(i).getBottomCenter(), r, g, b);
        }
    }

    private static void trail(List<Line> lines, List<Vec3> trail, float r, float g, float b) {
        for (int i = 1; i < trail.size(); i++) {
            line(lines, trail.get(i - 1), trail.get(i), r, g, b);
        }
    }

    private static void line(List<Line> lines, Vec3 from, Vec3 to, float r, float g, float b) {
        if (from != null && to != null) {
            lines.add(new Line(from, to, r, g, b, 0.9F));
        }
    }

    private static void draw(WorldRenderContext context, List<Line> lines, List<Line> routes) {
        PoseStack pose = context.matrixStack();
        if (pose == null || context.camera() == null) {
            return;
        }
        Vec3 camera = context.camera().getPosition();
        boolean depthTest = GL11.glGetBoolean(GL11.GL_DEPTH_TEST);
        boolean blend = GL11.glGetBoolean(GL11.GL_BLEND);
        boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        float oldWidth = RenderSystem.getShaderLineWidth();
        float[] oldColor = RenderSystem.getShaderColor().clone();
        var oldShader = RenderSystem.getShader();
        pose.pushPose();
        try {
            pose.translate(-camera.x, -camera.y, -camera.z);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            drawBatch(pose, lines, LINE_WIDTH);
            drawBatch(pose, routes, ROUTE_WIDTH);
        } finally {
            pose.popPose();
            RenderSystem.lineWidth(oldWidth);
            RenderSystem.setShaderColor(oldColor[0], oldColor[1], oldColor[2], oldColor[3]);
            RenderSystem.setShader(() -> oldShader);
            RenderSystem.depthMask(depthMask);
            if (depthTest) {
                RenderSystem.enableDepthTest();
            } else {
                RenderSystem.disableDepthTest();
            }
            if (blend) {
                RenderSystem.enableBlend();
            } else {
                RenderSystem.disableBlend();
            }
        }
    }

    private static void drawBatch(PoseStack pose, List<Line> lines, float width) {
        if (lines.isEmpty()) {
            return;
        }
        RenderSystem.lineWidth(width);
        BufferBuilder buffer = RenderSystem.renderThreadTesselator().begin(
                VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR);
        for (Line line : lines) {
            vertex(buffer, pose, line.from(), line.r(), line.g(), line.b(), line.a());
            vertex(buffer, pose, line.to(), line.r(), line.g(), line.b(), line.a());
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private static void vertex(BufferBuilder buffer, PoseStack pose, Vec3 point,
                               float r, float g, float b, float a) {
        buffer.addVertex(pose.last().pose(), (float) point.x, (float) point.y, (float) point.z)
                .setColor(r, g, b, a);
    }

    private record Line(Vec3 from, Vec3 to, float r, float g, float b, float a) {
    }
}
