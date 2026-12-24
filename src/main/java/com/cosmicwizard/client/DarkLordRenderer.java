package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.DarkLord;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;

/** Draws the Dark Lord. Lava, fire, eyes and the sword glow in the dark. */
public class DarkLordRenderer extends HumanoidMobRenderer<DarkLord, DarkLordRenderState, DarkLordModel> {
    private static final Identifier TEXTURE = CosmicWizardMod.id("textures/entity/dark_lord.png");
    private static final Identifier GLOW = CosmicWizardMod.id("textures/entity/dark_lord_glow.png");

    public DarkLordRenderer(EntityRendererProvider.Context context) {
        super(context, new DarkLordModel(context.bakeLayer(DarkLordModel.LAYER)), 0.6F);
        this.addLayer(new GlowLayer(this));
    }

    @Override
    public DarkLordRenderState createRenderState() {
        return new DarkLordRenderState();
    }

    @Override
    public void extractRenderState(DarkLord lord, DarkLordRenderState state, float partialTick) {
        super.extractRenderState(lord, state, partialTick);
        state.poseFrom = lord.poseFrom;
        state.poseTo = lord.poseTo;
        state.poseBlend = Mth.lerp(partialTick, lord.poseBlendO, lord.poseBlend);
        state.kneel = is(state, DarkLord.POSE_KNEEL);
        state.fire = Math.max(is(state, DarkLord.POSE_PUNCH_READY), Math.max(is(state, DarkLord.POSE_RAISE), is(state, DarkLord.POSE_BREATH)));
    }

    /** How much of this pose you can see right now, 0 to 1. */
    private static float is(DarkLordRenderState state, int pose) {
        return (state.poseTo == pose ? state.poseBlend : 0.0F) + (state.poseFrom == pose ? 1.0F - state.poseBlend : 0.0F);
    }

    @Override
    public Identifier getTextureLocation(DarkLordRenderState state) {
        return TEXTURE;
    }

    private static final class GlowLayer extends RenderLayer<DarkLordRenderState, DarkLordModel> {
        private GlowLayer(RenderLayerParent<DarkLordRenderState, DarkLordModel> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, DarkLordRenderState state, float yRot, float xRot) {
            if (state.isInvisible) return;
            collector.order(1).submitModel(this.getParentModel(), state, poseStack, RenderTypes.eyes(GLOW),
                    LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
        }
    }
}
