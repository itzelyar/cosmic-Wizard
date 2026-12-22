package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.StarPortal;
import com.cosmicwizard.portal.StarShape;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/** The blue star portal: a turning galaxy inside a glowing five-pointed star. */
public class StarPortalRenderer extends EntityRenderer<StarPortal, StarPortalRenderer.State> {
    private static final RenderType SWIRL = RenderTypes.eyes(CosmicWizardMod.id("textures/entity/portal_swirl.png"));
    private static final RenderType WISPS = RenderTypes.eyes(CosmicWizardMod.id("textures/entity/portal_wisps.png"));
    private static final RenderType EDGE = RenderTypes.eyes(CosmicWizardMod.id("textures/entity/portal_edge.png"));
    /** Half the width of the edge picture, in blocks (the star's tips are at 1.35, the rest is glow). */
    private static final float EDGE_HALF = 1.8F;

    public static class State extends EntityRenderState {
        public float yRot, size, open;
    }

    public StarPortalRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(StarPortal portal, State state, float partialTick) {
        super.extractRenderState(portal, state, partialTick);
        state.yRot = portal.getYRot();
        state.size = portal.getSize();
        state.open = portal.isClosing()
                ? 1.0F - Mth.clamp((portal.closingTicks + partialTick) / StarPortal.CLOSE_TICKS, 0.0F, 1.0F)
                : Mth.clamp((portal.tickCount + partialTick) / StarPortal.OPEN_TICKS, 0.0F, 1.0F);
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        float open = state.open * state.open * (3.0F - 2.0F * state.open);
        float scale = state.size * open;
        if (scale > 0.01F) {
            float age = state.ageInTicks;
            poseStack.pushPose();
            poseStack.translate(0.0F, StarShape.CENTER_Y * state.size, 0.0F);
            poseStack.mulPose(Axis.YP.rotationDegrees(-state.yRot));
            poseStack.mulPose(Axis.ZP.rotationDegrees((1.0F - open) * 216.0F)); // spins while it opens and closes
            poseStack.scale(scale, scale, scale);
            star(poseStack, collector, 1, SWIRL, age * 0.05F, 1.0F, 1.0F);
            star(poseStack, collector, 2, WISPS, age * -0.08F, 0.8F, 0.9F);
            float pulse = 0.85F + 0.15F * Mth.sin(age * 0.15F);
            Glow.square(poseStack, collector, 3, EDGE, EDGE_HALF, 0, 1, ARGB.white(pulse));
            poseStack.popPose();
        }
        super.submit(state, poseStack, collector, camera);
    }

    /** The inside of the star, five kites. The picture on it is turned by an angle, the star itself isn't. */
    private static void star(PoseStack poseStack, SubmitNodeCollector collector, int order, RenderType type, float turn, float zoom, float alpha) {
        int color = ARGB.white(alpha);
        float cos = Mth.cos(turn) * 0.5F / (StarShape.OUTER * 1.05F) * zoom, sin = Mth.sin(turn) * 0.5F / (StarShape.OUTER * 1.05F) * zoom;
        collector.order(order).submitCustomGeometry(poseStack, type, (pose, buffer) -> {
            for (int tip = 0; tip < 10; tip += 2) {
                float[] xs = {0.0F, StarShape.x(tip - 1), StarShape.x(tip), StarShape.x(tip + 1)};
                float[] ys = {0.0F, StarShape.y(tip - 1), StarShape.y(tip), StarShape.y(tip + 1)};
                for (int i = 0; i < 4; i++) corner(buffer, pose, xs[i], ys[i], cos, sin, color);
                for (int i = 3; i >= 0; i--) corner(buffer, pose, xs[i], ys[i], cos, sin, color); // seen from behind
            }
        });
    }

    private static void corner(com.mojang.blaze3d.vertex.VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float cos, float sin, int color) {
        Glow.vertex(buffer, pose, x, y, 0.5F + x * cos - y * sin, 0.5F + x * sin + y * cos, color);
    }
}
