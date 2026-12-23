package com.cosmicwizard.client;

import com.cosmicwizard.entity.FlyingWeapon;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;

/** Your weapon, spinning through the air after he threw it away. */
public class FlyingWeaponRenderer extends EntityRenderer<FlyingWeapon, FlyingWeaponRenderer.State> {
    public static class State extends EntityRenderState {
        public final ItemStackRenderState item = new ItemStackRenderState();
        public float turn;
    }

    private final ItemModelResolver resolver;

    public FlyingWeaponRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.resolver = context.getItemModelResolver();
        this.shadowRadius = 0.0F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(FlyingWeapon weapon, State state, float partialTick) {
        super.extractRenderState(weapon, state, partialTick);
        this.resolver.updateForNonLiving(state.item, weapon.getItem(), ItemDisplayContext.GROUND, weapon);
        state.turn = weapon.getId() * 37.0F;
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (!state.item.isEmpty()) {
            poseStack.pushPose();
            poseStack.translate(0.0F, 0.25F, 0.0F);
            poseStack.scale(2.2F, 2.2F, 2.2F);
            poseStack.mulPose(Axis.YP.rotationDegrees(state.turn));
            poseStack.mulPose(Axis.ZP.rotationDegrees(state.ageInTicks * -38.0F));
            poseStack.translate(0.0F, -0.2F, 0.0F);
            state.item.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
            poseStack.popPose();
        }
        super.submit(state, poseStack, collector, camera);
    }
}
