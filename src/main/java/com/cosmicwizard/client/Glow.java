package com.cosmicwizard.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;

/** Draws flat glowing pictures in the world (shield, portals, projectiles). */
final class Glow {
    private Glow() {}

    /**
     * A square picture around the middle of the current pose, facing +Z and -Z.
     * order: pictures with a higher number are drawn on top. frame / frames: which part of a vertical film strip.
     */
    static void square(PoseStack poseStack, SubmitNodeCollector collector, int order, RenderType type, float half, int frame, int frames, int color) {
        float v0 = frame / (float) frames, v1 = (frame + 1) / (float) frames;
        collector.order(order).submitCustomGeometry(poseStack, type, (pose, buffer) -> {
            vertex(buffer, pose, -half, -half, 0.0F, v1, color);
            vertex(buffer, pose, half, -half, 1.0F, v1, color);
            vertex(buffer, pose, half, half, 1.0F, v0, color);
            vertex(buffer, pose, -half, half, 0.0F, v0, color);
            // the same picture for people behind it
            vertex(buffer, pose, -half, half, 0.0F, v0, color);
            vertex(buffer, pose, half, half, 1.0F, v0, color);
            vertex(buffer, pose, half, -half, 1.0F, v1, color);
            vertex(buffer, pose, -half, -half, 0.0F, v1, color);
        });
    }

    static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float u, float v, int color) {
        vertex(buffer, pose, x, y, 0.0F, u, v, color);
    }

    static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z, float u, float v, int color) {
        buffer.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
