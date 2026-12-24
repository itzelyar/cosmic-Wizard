package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.DarkSoldier;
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

/** Draws the soldiers of the Dark Lord: his model without the fire, in black armor from head to foot. */
public class DarkSoldierRenderer extends HumanoidMobRenderer<DarkSoldier, DarkLordRenderState, DarkLordModel> {
    private static final Identifier TEXTURE = CosmicWizardMod.id("textures/entity/dark_soldier.png");
    private static final Identifier GLOW = CosmicWizardMod.id("textures/entity/dark_soldier_glow.png");

    public DarkSoldierRenderer(EntityRendererProvider.Context context) {
        super(context, new DarkLordModel(context.bakeLayer(DarkLordModel.LAYER)), 0.5F);
        this.addLayer(new GlowLayer(this));
    }

    @Override
    public DarkLordRenderState createRenderState() {
        return new DarkLordRenderState();
    }

    @Override
    public void extractRenderState(DarkSoldier soldier, DarkLordRenderState state, float partialTick) {
        super.extractRenderState(soldier, state, partialTick);
        state.soldier = true;
        state.poseFrom = soldier.poseFrom;
        state.poseTo = soldier.poseTo;
        state.poseBlend = Mth.lerp(partialTick, soldier.poseBlendO, soldier.poseBlend);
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
