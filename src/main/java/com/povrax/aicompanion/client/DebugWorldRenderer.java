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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Original camera-relative debug lines for companion and player modes. */
public final class DebugWorldRenderer {
    private static final int TRAIL_LIMIT = 64;
    private static final Map<UUID, List<Vec3>> PLAYER_TRAILS = new HashMap<>();

    private DebugWorldRenderer() {
    }

    public static void render(WorldRenderContext context) {
        if (!CompanionDebugScreen.companion3d && !CompanionDebugScreen.player3d) {
            return;
        }
        List<Line> lines = new ArrayList<>();
        if (CompanionDebugScreen.companion3d) {
            for (CompanionDebugBridge.Visual visual : CompanionDebugBridge.visuals()) {
                // The bridge owns immutable values; no server entity is accessed on the render thread.
                addEntity(lines, visual.frame().hitbox(), visual.frame().route(), visual.trail(),
                        visual.frame().viewStart(), visual.frame().viewEnd(), false);
            }
        }
        if (CompanionDebugScreen.player3d) {
            addPlayers(lines, Minecraft.getInstance());
        }
        if (!lines.isEmpty()) {
            draw(context, lines);
        }
    }

    private static void addPlayers(List<Line> lines, Minecraft minecraft) {
        if (minecraft.level == null) {
            PLAYER_TRAILS.clear();
            return;
        }
        for (Player player : minecraft.level.players()) {
            UUID id = player.getUUID();
            List<Vec3> trail = PLAYER_TRAILS.computeIfAbsent(id, ignored -> new ArrayList<>());
            Vec3 position = player.position();
            if (trail.isEmpty() || trail.get(trail.size() - 1).distanceToSqr(position) > 0.0001) {
                trail.add(position);
                if (trail.size() > TRAIL_LIMIT) {
                    trail.remove(0);
                }
            }
            List<BlockPos> route = new ArrayList<>(trail.size());
            for (Vec3 point : trail) {
                route.add(BlockPos.containing(point));
            }
            Vec3 eye = player.getEyePosition();
            addEntity(lines, player.getBoundingBox(), route, trail, eye,
                    eye.add(player.getLookAngle().scale(8.0)), true);
        }
    }

    private static void addEntity(List<Line> lines, AABB box, List<BlockPos> route, List<Vec3> trail,
                                  Vec3 eye, Vec3 rayEnd, boolean player) {
        if (box == null) {
            return;
        }
        float red = player ? 1.0F : 0.2F;
        float green = player ? 0.65F : 0.9F;
        float blue = player ? 0.15F : 1.0F;
        box(lines, box, red, green, blue);
        route(lines, route, 0.2F, 1.0F, 0.35F);
        trail(lines, trail, 1.0F, 0.9F, 0.2F);
        line(lines, eye, rayEnd, 1.0F, 0.25F, 0.9F);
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

    private static void draw(WorldRenderContext context, List<Line> lines) {
        PoseStack pose = context.matrixStack();
        if (pose == null) {
            return;
        }
        Vec3 camera = context.camera().getPosition();
        float oldWidth = RenderSystem.getShaderLineWidth();
        pose.pushPose();
        try {
            pose.translate(-camera.x, -camera.y, -camera.z);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.lineWidth(2.0F);
            BufferBuilder buffer = RenderSystem.renderThreadTesselator().begin(
                    VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR);
            for (Line line : lines) {
                vertex(buffer, pose, line.from(), line.r(), line.g(), line.b(), line.a());
                vertex(buffer, pose, line.to(), line.r(), line.g(), line.b(), line.a());
            }
            BufferUploader.drawWithShader(buffer.buildOrThrow());
        } finally {
            pose.popPose();
            RenderSystem.lineWidth(oldWidth);
            RenderSystem.disableBlend();
        }
    }

    private static void vertex(BufferBuilder buffer, PoseStack pose, Vec3 point,
                               float r, float g, float b, float a) {
        buffer.addVertex(pose.last().pose(), (float) point.x, (float) point.y, (float) point.z)
                .setColor(r, g, b, a);
    }

    private record Line(Vec3 from, Vec3 to, float r, float g, float b, float a) {
    }
}
