package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.Sentinel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/** Draws the Sentinel: old mossy stone as a statue, glowing golden lines, eyes and core when it is awake. */
public class SentinelRenderer extends MobRenderer<Sentinel, SentinelRenderState, SentinelModel> {
    private static final Identifier STONE = CosmicWizardMod.id("textures/entity/sentinel.png");
    private static final Identifier AWAKE = CosmicWizardMod.id("textures/entity/sentinel_awake.png");
    private static final Identifier[] CRACKS = {
            CosmicWizardMod.id("textures/entity/sentinel_cracks_1.png"),
            CosmicWizardMod.id("textures/entity/sentinel_cracks_2.png"),
            CosmicWizardMod.id("textures/entity/sentinel_cracks_3.png")};

    public SentinelRenderer(EntityRendererProvider.Context context) {
        super(context, new SentinelModel(context.bakeLayer(SentinelModel.LAYER)), 1.1F);
        this.addLayer(new CrackLayer(this));
    }

    @Override
    public SentinelRenderState createRenderState() {
        return new SentinelRenderState();
    }

    @Override
    public void extractRenderState(Sentinel sentinel, SentinelRenderState state, float partialTick) {
        super.extractRenderState(sentinel, state, partialTick);
        extractPose(sentinel, state, partialTick);
        state.dying = sentinel.deathTime <= 0 ? 0.0F : Mth.clamp((sentinel.deathTime + partialTick) / Sentinel.DEATH_TICKS, 0.0F, 1.0F);
        state.frozen = !sentinel.isAwake() || state.dying > 0.0F;
        if (state.dying > 0.0F) state.hasRedOverlay = false;
    }

    static void extractPose(Sentinel sentinel, SentinelRenderState state, float partialTick) {
        state.poseFrom = sentinel.poseFrom;
        state.poseTo = sentinel.poseTo;
        state.poseBlend = Mth.lerp(partialTick, sentinel.poseBlendO, sentinel.poseBlend);
        state.cracks = Mth.lerp(partialTick, sentinel.glowO, sentinel.glow);
    }

    @Override
    public Identifier getTextureLocation(SentinelRenderState state) {
        return state.frozen && state.dying <= 0.0F ? STONE : AWAKE;
    }

    /** Its arms reach much further than its body. */
    @Override
    protected AABB getBoundingBoxForCulling(Sentinel sentinel) {
        return super.getBoundingBoxForCulling(sentinel).inflate(3.0);
    }

    @Override
    protected float getFlipDegrees() {
        return 0.0F;
    }

    @Override
    protected void setupRotations(SentinelRenderState state, PoseStack poseStack, float bodyRot, float scale) {
        super.setupRotations(state, poseStack, bodyRot, scale);
        float shake = state.dying > 0.0F ? 0.4F + state.dying : state.frozen ? state.cracks : 0.0F;
        if (shake > 0.0F) {
            poseStack.mulPose(Axis.YP.rotationDegrees(Mth.sin(state.ageInTicks * 2.7F) * 1.4F * shake));
            poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.sin(state.ageInTicks * 2.1F + 1.0F) * 0.8F * shake));
        }
    }

    private static final class CrackLayer extends RenderLayer<SentinelRenderState, SentinelModel> {
        private CrackLayer(RenderLayerParent<SentinelRenderState, SentinelModel> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, SentinelRenderState state, float yRot, float xRot) {
            Identifier frame = StatueWizardRenderer.crackFrame(CRACKS, state.cracks);
            if (frame == null) return;
            collector.order(1).submitModel(this.getParentModel(), state, poseStack, RenderTypes.eyes(frame),
                    LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
        }
    }
}
