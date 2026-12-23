package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.CosmicDust;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The cosmic dust in the middle of the mansion: one golden light for every dead statue, all of them fly in a circle, and a
 * circle of runes glows on the floor below. The more of them are there, the brighter it gets.
 */
public class CosmicDustRenderer extends EntityRenderer<CosmicDust, CosmicDustRenderer.State> {
    private static final RenderType LIGHT = RenderTypes.eyes(CosmicWizardMod.id("textures/entity/cosmic_energy.png"));
    private static final RenderType RUNES = RenderTypes.eyes(CosmicWizardMod.id("textures/entity/shield_runes.png"));
    private static final RenderType RINGS = RenderTypes.eyes(CosmicWizardMod.id("textures/entity/shield_rings.png"));
    /** Half the size of the circle on the floor. */
    private static final float CIRCLE = 3.6F;

    public static class State extends EntityRenderState {
        public Vec3[] lights = {};
        /** How many of them are here (0 to 1), and how far they have come together (0 to 1). */
        public float full, gathering;
    }

    public CosmicDustRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(CosmicDust dust, State state, float partialTick) {
        super.extractRenderState(dust, state, partialTick);
        state.gathering = dust.getGathering(partialTick);
        state.full = dust.getPiecesHere() / (float) dust.getPieces();
        state.lights = new Vec3[dust.getPiecesHere()];
        double time = dust.level().getGameTime() + (double) partialTick;
        for (int i = 0; i < state.lights.length; i++) state.lights[i] = dust.pieceAt(i, time, state.gathering);
    }

    @Override
    protected AABB getBoundingBoxForCulling(CosmicDust dust) {
        return super.getBoundingBoxForCulling(dust).inflate(4.0);
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        float age = state.ageInTicks, g = state.gathering * state.gathering;
        // the circle on the floor
        float bright = Math.min(1.0F, 0.18F + 0.62F * state.full + g * 0.4F) * (0.88F + 0.12F * Mth.sin(age * 0.15F));
        poseStack.pushPose();
        poseStack.translate(0.0F, 0.04F, 0.0F);
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(age * 0.8F + g * 720.0F));
        Glow.square(poseStack, collector, 1, RUNES, CIRCLE * (1.0F - 0.35F * g), 0, 1, ARGB.white(bright));
        poseStack.popPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(age * -1.3F - g * 1080.0F));
        poseStack.translate(0.0F, 0.0F, -0.02F);
        Glow.square(poseStack, collector, 2, RINGS, CIRCLE * (1.0F - 0.35F * g), 0, 1, ARGB.white(bright * 0.8F));
        poseStack.popPose();
        // the lights above it. While they come together they get bigger and bigger
        int frame = Math.floorMod((int) (age / 2.0F), 4);
        for (Vec3 p : state.lights) {
            poseStack.pushPose();
            poseStack.translate(p.x, p.y, p.z);
            poseStack.mulPose(camera.orientation);
            poseStack.mulPose(Axis.ZP.rotationDegrees(age * 5.0F));
            Glow.square(poseStack, collector, 3, LIGHT, 0.62F + 0.7F * g, frame, 4, -1);
            poseStack.popPose();
        }
        super.submit(state, poseStack, collector, camera);
    }
}
