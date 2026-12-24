package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.CosmicWizard;
import com.cosmicwizard.entity.KingWizard;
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

/** Draws the King Wizard: the Wizard's model in royal purple and gold, with two halos and a bigger crown. */
public class KingWizardRenderer extends HumanoidMobRenderer<KingWizard, WizardRenderState, WizardModel> {
    private static final Identifier TEXTURE = CosmicWizardMod.id("textures/entity/king_wizard.png");
    private static final Identifier GLOW = CosmicWizardMod.id("textures/entity/king_wizard_glow.png");

    public KingWizardRenderer(EntityRendererProvider.Context context) {
        super(context, new WizardModel(context.bakeLayer(WizardModel.LAYER)), 0.6F);
        this.addLayer(new GlowLayer(this));
    }

    @Override
    public WizardRenderState createRenderState() {
        return new WizardRenderState();
    }

    @Override
    public void extractRenderState(KingWizard king, WizardRenderState state, float partialTick) {
        super.extractRenderState(king, state, partialTick);
        state.phase = CosmicWizard.PHASE_TWO;
        state.king = true;
        state.poseFrom = king.poseFrom;
        state.poseTo = king.poseTo;
        state.poseBlend = Mth.lerp(partialTick, king.poseBlendO, king.poseBlend);
    }

    @Override
    public Identifier getTextureLocation(WizardRenderState state) {
        return TEXTURE;
    }

    private static final class GlowLayer extends RenderLayer<WizardRenderState, WizardModel> {
        private GlowLayer(RenderLayerParent<WizardRenderState, WizardModel> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, WizardRenderState state, float yRot, float xRot) {
            if (state.isInvisible) return;
            collector.order(1).submitModel(this.getParentModel(), state, poseStack, RenderTypes.eyes(GLOW),
                    LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
        }
    }
}
