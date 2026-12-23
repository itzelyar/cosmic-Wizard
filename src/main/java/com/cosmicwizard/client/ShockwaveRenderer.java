package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.Shockwave;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/** The shockwave: a ring of golden flames that gets bigger and bigger, and a glow on the ground behind it. */
public class ShockwaveRenderer extends EntityRenderer<Shockwave, ShockwaveRenderer.State> {
    private static final RenderType WAVE = RenderTypes.eyes(CosmicWizardMod.id("textures/entity/shockwave.png"));
    private static final int PIECES = 48;

    public static class State extends EntityRenderState {
        public float radius, reach = 14.0F;
    }

    public ShockwaveRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(Shockwave wave, State state, float partialTick) {
        super.extractRenderState(wave, state, partialTick);
        state.radius = (float) wave.getRadius(partialTick);
        state.reach = Math.max(1.0F, wave.getReach());
    }

    @Override
    protected AABB getBoundingBoxForCulling(Shockwave wave) {
        return super.getBoundingBoxForCulling(wave).inflate(wave.getReach() + 1.0);
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        float r = Math.min(state.radius, state.reach);
        float left = 1.0F - r / state.reach;                       // it gets lower and weaker on its way
        float height = 0.7F + 0.7F * left;
        int flames = ARGB.white(Math.min(1.0F, 0.35F + left * 1.5F)), glow = ARGB.white(0.55F * Math.min(1.0F, 0.2F + left));
        collector.order(1).submitCustomGeometry(poseStack, WAVE, (pose, buffer) -> {
            for (int i = 0; i < PIECES; i++) {
                float a0 = Mth.TWO_PI * i / PIECES, a1 = Mth.TWO_PI * (i + 1) / PIECES;
                float x0 = Mth.cos(a0), z0 = Mth.sin(a0), x1 = Mth.cos(a1), z1 = Mth.sin(a1);
                float top = r + 0.35F, inner = Math.max(0.0F, r - 1.9F);
                // the flames, a bit bent outwards, seen from both sides
                strip(buffer, pose, x0 * r, 0.02F, z0 * r, x1 * r, z1 * r, x0 * top, height, z0 * top, x1 * top, z1 * top, flames);
                strip(buffer, pose, x1 * r, 0.02F, z1 * r, x0 * r, z0 * r, x1 * top, height, z1 * top, x0 * top, z0 * top, flames);
                // the glow on the ground
                strip(buffer, pose, x1 * r, 0.06F, z1 * r, x0 * r, z0 * r, x1 * inner, 0.06F, z1 * inner, x0 * inner, z0 * inner, glow);
                strip(buffer, pose, x0 * r, 0.06F, z0 * r, x1 * r, z1 * r, x0 * inner, 0.06F, z0 * inner, x1 * inner, z1 * inner, glow);
            }
        });
        super.submit(state, poseStack, collector, camera);
    }

    /** One piece of the ring: the bright lower edge from (x0, z0) to (x1, z1) and the faded upper edge above it. */
    private static void strip(VertexConsumer buffer, PoseStack.Pose pose, float x0, float y, float z0, float x1, float z1,
                              float tx0, float ty, float tz0, float tx1, float tz1, int color) {
        Glow.vertex(buffer, pose, x0, y, z0, 0.0F, 1.0F, color);
        Glow.vertex(buffer, pose, x1, y, z1, 1.0F, 1.0F, color);
        Glow.vertex(buffer, pose, tx1, ty, tz1, 1.0F, 0.0F, color);
        Glow.vertex(buffer, pose, tx0, ty, tz0, 0.0F, 0.0F, color);
    }
}
