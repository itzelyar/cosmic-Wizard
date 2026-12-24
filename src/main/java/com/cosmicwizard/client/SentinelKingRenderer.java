package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.Sentinel;
import com.cosmicwizard.entity.SentinelKing;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Draws the Sentinel King: dark purple stone, golden light, and a crown of real gold blocks. */
public class SentinelKingRenderer extends MobRenderer<SentinelKing, SentinelKingRenderer.State, SentinelModel> {
    private static final Identifier TEXTURE = CosmicWizardMod.id("textures/entity/sentinel_king.png");
    private static final Identifier GLOW = CosmicWizardMod.id("textures/entity/sentinel_cracks_3.png");

    public static class State extends SentinelRenderState {
        public MovingBlockRenderState gold, gem;
    }

    public SentinelKingRenderer(EntityRendererProvider.Context context) {
        super(context, new SentinelModel(context.bakeLayer(SentinelModel.LAYER)), 3.0F);
        this.addLayer(new CrownLayer(this));
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(SentinelKing king, State state, float partialTick) {
        super.extractRenderState(king, state, partialTick);
        SentinelRenderer.extractPose(king, state, partialTick);
        state.dying = king.deathTime <= 0 ? 0.0F : Mth.clamp((king.deathTime + partialTick) / Sentinel.DEATH_TICKS, 0.0F, 1.0F);
        state.frozen = !king.isAwake() || state.dying > 0.0F;
        if (state.dying > 0.0F) state.hasRedOverlay = false;
        BlockPos light = BlockPos.containing(king.getX(), king.getY() + 26.0, king.getZ());
        state.gold = CosmicBlockRenderer.blockAt(king.level(), light, Blocks.GOLD_BLOCK.defaultBlockState());
        state.gem = CosmicBlockRenderer.blockAt(king.level(), light, Blocks.AMETHYST_BLOCK.defaultBlockState());
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return TEXTURE;
    }

    /** His arms reach much further than his body, and his crown is above it. */
    @Override
    protected AABB getBoundingBoxForCulling(SentinelKing king) {
        return super.getBoundingBoxForCulling(king).inflate(12.0);
    }

    @Override
    protected float getFlipDegrees() {
        return 0.0F;
    }

    private static final class CrownLayer extends RenderLayer<State, SentinelModel> {
        private CrownLayer(RenderLayerParent<State, SentinelModel> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, State state, float yRot, float xRot) {
            SentinelModel model = this.getParentModel();
            model.setupAnim(state);
            if (state.dying < 0.9F) {
                collector.order(1).submitModel(model, state, poseStack, RenderTypes.eyes(GLOW), LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
            }
            poseStack.pushPose();
            for (ModelPart part : model.limbs[1]) part.translateAndRotate(poseStack);
            for (int i = 0; i < 12; i++) { // the ring, and every second one is a high point with a gem below it
                float angle = i * Mth.TWO_PI / 12.0F, x = Mth.sin(angle) * R, z = BACK - Mth.cos(angle) * R;
                boolean point = i % 2 == 0;
                block(poseStack, collector, state, state.gold, x, TOP - 1.2F, z, angle, 3.5F, 2.4F, 1.4F);
                if (point) block(poseStack, collector, state, state.gold, x, TOP - 4.4F, z, angle, 1.4F, i == 0 ? 6.0F : 4.0F, 1.2F);
                if (point) block(poseStack, collector, state, state.gem, x * 1.1F, TOP - 1.2F, BACK + (z - BACK) * 1.1F, angle, 1.4F, 1.4F, 1.4F);
            }
            poseStack.popPose();
        }

        /** Middle and size in model pixels. In a model, up is down. */
        private static void block(PoseStack poseStack, SubmitNodeCollector collector, State state, MovingBlockRenderState block, float x, float y, float z, float angle, float wide, float high, float deep) {
            poseStack.pushPose();
            poseStack.translate(x / 16.0F, y / 16.0F, z / 16.0F);
            poseStack.mulPose(Axis.YP.rotation(-angle));
            poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
            poseStack.scale(wide / 16.0F, high / 16.0F, deep / 16.0F);
            poseStack.translate(-0.5F, -0.5F, -0.5F);
            collector.submitMovingBlock(poseStack, block, state.outlineColor);
            poseStack.popPose();
        }
    }

    /** How wide his crown is, and where the top of his head is. */
    private static final float R = 6.3F, TOP = -8.3F, BACK = -1.4F;
}
