package com.cosmicwizard.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;

/** A glowing picture that always looks at you and spins: the fireball and the shooting stars. */
public class GlowBallRenderer<T extends Entity> extends EntityRenderer<T, GlowBallRenderer.State> {
    public static class State extends EntityRenderState {
        public float size = 1.0F;
    }

    private final RenderType type;
    private final float half, height, spin;
    private final int frames;

    public GlowBallRenderer(EntityRendererProvider.Context context, Identifier texture, float half, float height, int frames, float spin) {
        super(context);
        this.type = RenderTypes.eyes(texture);
        this.half = half;
        this.height = height;
        this.frames = frames;
        this.spin = spin;
        this.shadowRadius = 0.0F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    /** 1 = normal. */
    protected float sizeOf(T entity) { return 1.0F; }

    @Override
    public void extractRenderState(T entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.size = this.sizeOf(entity);
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        int frame = Math.floorMod((int) (state.ageInTicks / 2.0F), this.frames);
        poseStack.pushPose();
        poseStack.translate(0.0F, this.height, 0.0F);
        poseStack.mulPose(camera.orientation);
        poseStack.mulPose(Axis.ZP.rotationDegrees(state.ageInTicks * this.spin));
        Glow.square(poseStack, collector, 1, this.type, this.half * state.size, frame, this.frames, -1);
        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }
}
