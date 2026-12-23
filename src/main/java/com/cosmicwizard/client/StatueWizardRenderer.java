package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.CosmicWizard;
import com.cosmicwizard.entity.StatueWizard;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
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

/**
 * Draws a Wizard statue: gray stone, then golden cracks that spread while it wakes up, and in the end a Wizard who is
 * half stone and half cloth. When it dies it turns back into stone and shakes until it falls apart.
 */
public class StatueWizardRenderer extends HumanoidMobRenderer<StatueWizard, WizardRenderState, WizardModel> {
    private static final Identifier STONE = CosmicWizardMod.id("textures/entity/statue_wizard.png");
    private static final Identifier AWAKE = CosmicWizardMod.id("textures/entity/statue_wizard_awake.png");
    private static final Identifier[] CRACKS = {
            CosmicWizardMod.id("textures/entity/statue_wizard_cracks_1.png"),
            CosmicWizardMod.id("textures/entity/statue_wizard_cracks_2.png"),
            CosmicWizardMod.id("textures/entity/statue_wizard_cracks_3.png")};

    public StatueWizardRenderer(EntityRendererProvider.Context context) {
        super(context, new WizardModel(context.bakeLayer(WizardModel.LAYER)), 0.5F);
        this.addLayer(new CrackLayer(this));
    }

    @Override
    public WizardRenderState createRenderState() {
        return new WizardRenderState();
    }

    @Override
    public void extractRenderState(StatueWizard statue, WizardRenderState state, float partialTick) {
        super.extractRenderState(statue, state, partialTick);
        state.phase = CosmicWizard.PHASE_ONE;
        state.statue = true;
        state.shattering = statue.shattering(partialTick);
        state.frozen = !statue.isAwake() || state.shattering > 0.3F;
        state.poseFrom = statue.poseFrom;
        state.poseTo = statue.poseTo;
        state.poseBlend = Mth.lerp(partialTick, statue.poseBlendO, statue.poseBlend);
        state.cracks = Mth.lerp(partialTick, statue.glowO, statue.glow);
        if (statue.deathTime > 0) state.hasRedOverlay = false;
    }

    @Override
    public Identifier getTextureLocation(WizardRenderState state) {
        return state.frozen ? STONE : AWAKE;
    }

    /** It doesn't fall over, it falls apart. */
    @Override
    protected float getFlipDegrees() {
        return 0.0F;
    }

    @Override
    protected void setupRotations(WizardRenderState state, PoseStack poseStack, float bodyRot, float scale) {
        super.setupRotations(state, poseStack, bodyRot, scale);
        float shake = state.shattering > 0.0F ? state.shattering * 2.0F : state.frozen ? state.cracks : 0.0F;
        if (shake > 0.0F) {
            poseStack.mulPose(Axis.YP.rotationDegrees(Mth.sin(state.ageInTicks * 2.7F) * 3.5F * shake));
            poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.sin(state.ageInTicks * 2.1F + 1.0F) * 1.5F * shake));
        }
    }

    /** Which picture of the cracks belongs to this progress (0 to 1)? Null = none. */
    static Identifier crackFrame(Identifier[] frames, float progress) {
        return progress <= 0.02F ? null : frames[Mth.clamp((int) (progress * frames.length), 0, frames.length - 1)];
    }

    private static final class CrackLayer extends RenderLayer<WizardRenderState, WizardModel> {
        private CrackLayer(RenderLayerParent<WizardRenderState, WizardModel> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, WizardRenderState state, float yRot, float xRot) {
            Identifier frame = crackFrame(CRACKS, state.cracks);
            if (frame == null) return;
            collector.order(1).submitModel(this.getParentModel(), state, poseStack, RenderTypes.eyes(frame),
                    LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
        }
    }
}
