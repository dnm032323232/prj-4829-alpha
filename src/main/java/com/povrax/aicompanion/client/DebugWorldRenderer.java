package com.povrax.aicompanion.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Camera-relative debug lines drawn through Minecraft's line buffer source. */
public final class DebugWorldRenderer {
    private static final float LINE_WIDTH = 3.0F;
    private static final float ROUTE_WIDTH = 7.0F;
    private static final float THIN_LINE_WIDTH = 1.0F;
    private static final double VIEW_DISTANCE = 3.0;
    private static final int ARC_SEGMENTS = 12;
    private static final double ARC_HEIGHT = 1.0;
    private static final float ARC_R = 1.0F, ARC_G = 0.75F, ARC_B = 0.0F;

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
        List<Box> boxes = new ArrayList<>();
        List<Line> lines = new ArrayList<>();
        List<Line> thinLines = new ArrayList<>();
        List<Line> routes = new ArrayList<>();
        if (CompanionDebugScreen.companion3d) {
            addCompanions(boxes, lines, thinLines, routes, minecraft);
        }
        if (CompanionDebugScreen.player3d) {
            addPlayer(boxes, lines, routes, minecraft);
        }
        if (!boxes.isEmpty() || !lines.isEmpty() || !thinLines.isEmpty() || !routes.isEmpty()) {
            draw(minecraft, context, boxes, lines, thinLines, routes);
        }
    }

    private static void addCompanions(List<Box> boxes, List<Line> lines, List<Line> thinLines,
                                      List<Line> routes, Minecraft minecraft) {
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
            boxes.add(new Box(player.getBoundingBox(), 0.1F, 1.0F, 0.1F, 0.9F));
            line(lines, eye, eye.add(player.getLookAngle().scale(VIEW_DISTANCE)), 1.0F, 1.0F, 0.0F);
            trail(lines, visual.trail(), 1.0F, 0.5F, 0.0F);
            line(thinLines, eye, visual.frame().target(), 0.2F, 1.0F, 1.0F);
            route(boxes, routes, visual.frame().route(), 1.0F, 0.0F, 1.0F);
        }
    }

    private static void addPlayer(List<Box> boxes, List<Line> lines, List<Line> routes,
                                  Minecraft minecraft) {
        Player player = minecraft.player;
        if (player == null) {
            return;
        }
        boxes.add(new Box(player.getBoundingBox(), 0.1F, 0.4F, 1.0F, 0.9F));
        trail(lines, CompanionDebugBridge.playerTrail(player.getUUID()), 0.4F, 0.8F, 1.0F);
        for (CompanionDebugBridge.Visual visual : CompanionDebugBridge.visuals()) {
            route(boxes, routes, visual.frame().route(), 0.0F, 1.0F, 1.0F);
        }
    }

    private static void route(List<Box> boxes, List<Line> lines, List<BlockPos> route,
                              float r, float g, float b) {
        for (BlockPos node : route) {
            Vec3 center = node.getCenter();
            boxes.add(new Box(new AABB(center.x - 0.12, center.y - 0.12, center.z - 0.12,
                    center.x + 0.12, center.y + 0.12, center.z + 0.12), 1.0F, 1.0F, 1.0F, 1.0F));
        }
        for (int i = 1; i < route.size(); i++) {
            BlockPos from = route.get(i - 1), to = route.get(i);
            if (isArcSegment(from, to)) {
                arc(lines, from.getCenter(), to.getCenter());
            } else {
                line(lines, from.getCenter(), to.getCenter(), r, g, b);
            }
        }
        if (!route.isEmpty()) {
            boxes.add(new Box(new AABB(route.get(route.size() - 1)), 1.0F, 1.0F, 0.0F, 1.0F));
        }
    }

    static boolean isArcSegment(BlockPos from, BlockPos to) {
        int dx = to.getX() - from.getX(), dz = to.getZ() - from.getZ();
        return to.getY() > from.getY()
                || Math.abs(dx) + Math.abs(dz) >= 2 && !(Math.abs(dx) == 1 && Math.abs(dz) == 1);
    }

    static Vec3 arcPoint(Vec3 from, Vec3 to, double t) {
        double u = Math.max(0.0, Math.min(1.0, t));
        Vec3 chord = to.subtract(from).scale(u);
        return from.add(chord).add(new Vec3(0.0, 4.0 * ARC_HEIGHT * u * (1.0 - u), 0.0));
    }

    private static void arc(List<Line> lines, Vec3 from, Vec3 to) {
        Vec3 previous = from;
        for (int i = 1; i <= ARC_SEGMENTS; i++) {
            Vec3 next = arcPoint(from, to, (double) i / ARC_SEGMENTS);
            line(lines, previous, next, ARC_R, ARC_G, ARC_B);
            previous = next;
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

    private static void draw(Minecraft minecraft, WorldRenderContext context, List<Box> boxes,
                             List<Line> lines, List<Line> thinLines, List<Line> routes) {
        PoseStack pose = context.matrixStack();
        if (pose == null || context.camera() == null) {
            return;
        }
        Vec3 camera = context.camera().getPosition();
        RenderState state = RenderState.capture();
        pose.pushPose();
        try {
            pose.translate(-camera.x, -camera.y, -camera.z);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
            if (!boxes.isEmpty() || !lines.isEmpty()) {
                RenderSystem.lineWidth(LINE_WIDTH);
                VertexConsumer consumer = buffers.getBuffer(RenderType.lines());
                for (Box box : boxes) {
                    LevelRenderer.renderLineBox(pose, consumer, box.bounds(),
                            box.r(), box.g(), box.b(), box.a());
                }
                for (Line line : lines) {
                    writeLine(consumer, pose, line);
                }
                buffers.endBatch(RenderType.lines());
            }
            if (!thinLines.isEmpty()) {
                RenderSystem.lineWidth(THIN_LINE_WIDTH);
                VertexConsumer consumer = buffers.getBuffer(RenderType.lines());
                for (Line line : thinLines) {
                    writeLine(consumer, pose, line);
                }
                buffers.endBatch(RenderType.lines());
            }
            if (!routes.isEmpty()) {
                RenderSystem.lineWidth(ROUTE_WIDTH);
                VertexConsumer consumer = buffers.getBuffer(RenderType.lines());
                for (Line line : routes) {
                    writeLine(consumer, pose, line);
                }
                buffers.endBatch(RenderType.lines());
            }
        } finally {
            pose.popPose();
            state.restore();
        }
    }

    private static void writeLine(VertexConsumer consumer, PoseStack pose, Line line) {
        vertex(consumer, pose, line.from(), line.r(), line.g(), line.b(), line.a());
        vertex(consumer, pose, line.to(), line.r(), line.g(), line.b(), line.a());
    }

    private static void vertex(VertexConsumer consumer, PoseStack pose, Vec3 point,
                               float r, float g, float b, float a) {
        consumer.addVertex(pose.last(), (float) point.x, (float) point.y, (float) point.z)
                .setColor(r, g, b, a).setNormal(pose.last(), 0.0F, 1.0F, 0.0F);
    }

    private record Box(AABB bounds, float r, float g, float b, float a) {
    }

    private record Line(Vec3 from, Vec3 to, float r, float g, float b, float a) {
    }

    private record RenderState(boolean depthTest, boolean blend, boolean depthMask, float lineWidth,
                               int srcRgb, int dstRgb, int srcAlpha, int dstAlpha) {
        static RenderState capture() {
            return new RenderState(GL11.glGetBoolean(GL11.GL_DEPTH_TEST),
                    GL11.glGetBoolean(GL11.GL_BLEND), GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK),
                    RenderSystem.getShaderLineWidth(), GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB),
                    GL11.glGetInteger(GL14.GL_BLEND_DST_RGB), GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA),
                    GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA));
        }

        void restore() {
            RenderSystem.lineWidth(lineWidth);
            RenderSystem.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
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
}
