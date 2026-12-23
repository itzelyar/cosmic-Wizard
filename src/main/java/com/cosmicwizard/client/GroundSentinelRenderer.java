package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.GroundSentinel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/**
 * Draws the Sentinel made of blocks. It moves exactly like the real one, but every part of its body is a real block from
 * the ground, in a thin shell of golden energy. The blocks come out of the ground and fly together when it is built,
 * and they fall down again when it dies.
 */
public class GroundSentinelRenderer extends MobRenderer<GroundSentinel, GroundSentinelRenderer.State, SentinelModel> {
    private static final Identifier CORE = CosmicWizardMod.id("textures/entity/sentinel_awake.png");
    private static final RenderType CORE_GLOW = RenderTypes.eyes(CosmicWizardMod.id("textures/entity/sentinel_cracks_3.png"));
    private static final RenderType AURA = RenderTypes.eyes(CosmicWizardMod.id("textures/entity/block_aura.png"));
    private static final RenderType EYES = RenderTypes.eyes(CosmicWizardMod.id("textures/entity/ground_sentinel_eyes.png"));

    public static class State extends SentinelRenderState {
        /** What each part is made of: GroundSentinel.CHEST, BELLY... */
        public final MovingBlockRenderState[] blocks = new MovingBlockRenderState[6];
        /** 0 = all blocks are still in the ground, 1 = it is complete. */
        public float built = 1.0F;
    }

    public GroundSentinelRenderer(EntityRendererProvider.Context context) {
        super(context, SentinelModel.onlyCore(context.bakeLayer(SentinelModel.LAYER)), 0.8F);
        this.addLayer(new BlockLayer(this));
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(GroundSentinel sentinel, State state, float partialTick) {
        super.extractRenderState(sentinel, state, partialTick);
        SentinelRenderer.extractPose(sentinel, state, partialTick);
        state.dying = sentinel.fallingApart(partialTick);
        state.frozen = !sentinel.isAwake() || state.dying > 0.0F;
        state.built = sentinel.isAwake() ? 1.0F : state.cracks;
        state.showCore = state.built > 0.6F && state.dying <= 0.0F;
        if (state.dying > 0.0F) state.hasRedOverlay = false;
        BlockPos light = BlockPos.containing(sentinel.getX(), sentinel.getY() + 1.5, sentinel.getZ());
        for (int i = 0; i < state.blocks.length; i++) state.blocks[i] = CosmicBlockRenderer.blockAt(sentinel.level(), light, sentinel.getBlock(i));
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return CORE;
    }

    /** Its arms reach further than its body, and at the beginning its blocks are spread all around. */
    @Override
    protected AABB getBoundingBoxForCulling(GroundSentinel sentinel) {
        return super.getBoundingBoxForCulling(sentinel).inflate(3.0);
    }

    @Override
    protected float getFlipDegrees() {
        return 0.0F;
    }

    private static final class BlockLayer extends RenderLayer<State, SentinelModel> {
        private BlockLayer(RenderLayerParent<State, SentinelModel> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, State state, float yRot, float xRot) {
            SentinelModel model = this.getParentModel();
            model.setupAnim(state); // the blocks follow the limbs of the model
            for (int i = 0; i < SentinelModel.BLOCKS.length; i++) block(poseStack, collector, state, model, i);
            if (!state.showCore) return;

            collector.order(1).submitModel(model, state, poseStack, CORE_GLOW, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
            poseStack.pushPose(); // two glowing eyes in front of its head
            for (ModelPart part : model.limbs[1]) part.translateAndRotate(poseStack);
            poseStack.translate(0.0F, -4.0F / 16.0F, -5.15F / 16.0F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F)); // in here, up is down
            Glow.square(poseStack, collector, 2, EYES, 4.0F / 16.0F, 0, 1, -1);
            poseStack.popPose();
        }

        private static void block(PoseStack poseStack, SubmitNodeCollector collector, State state, SentinelModel model, int number) {
            float[] row = SentinelModel.BLOCKS[number];
            float width = row[4], height = row[5], depth = row[6], high = row[8];
            // one after the other they fly together; when it dies they fall down and roll away
            float p = Mth.clamp(state.built * 1.7F - number * 0.045F, 0.0F, 1.0F);
            p = p * p * (3.0F - 2.0F * p);
            float away = (1.0F - p) * 30.0F + state.dying * (9.0F + number % 4 * 3.0F);
            float down = (1.0F - p) * (high + 12.0F) + Math.max(0.0F, Math.min(high - 5.0F, state.dying * state.dying * 52.0F));
            float turn = ((1.0F - p) * 2.6F + state.dying * 1.3F) * (number % 2 == 0 ? -1.0F : 1.0F);

            poseStack.pushPose();
            poseStack.translate(Mth.cos(number * 2.4F) * away / 16.0F, down / 16.0F, Mth.sin(number * 2.4F) * away / 16.0F);
            for (ModelPart part : model.limbs[(int) row[0]]) part.translateAndRotate(poseStack);
            poseStack.translate((row[1] + width * 0.5F) / 16.0F, (row[2] + height * 0.5F) / 16.0F, (row[3] + depth * 0.5F) / 16.0F);
            if (turn != 0.0F) {
                poseStack.mulPose(Axis.YP.rotation(turn));
                poseStack.mulPose(Axis.XP.rotation(turn * 0.7F));
            }
            poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F)); // models are upside down, blocks are not
            poseStack.scale(width / 16.0F, height / 16.0F, depth / 16.0F);

            poseStack.pushPose();
            poseStack.translate(-0.5F, -0.5F, -0.5F);
            collector.submitMovingBlock(poseStack, state.blocks[(int) row[7]], state.outlineColor);
            poseStack.popPose();

            float glow = (0.38F + 0.12F * Mth.sin(state.ageInTicks * 0.2F + number)) * (1.0F - state.dying);
            if (glow > 0.02F) {
                for (int side = 0; side < 6; side++) {
                    poseStack.pushPose();
                    if (side < 4) poseStack.mulPose(Axis.YP.rotationDegrees(side * 90.0F));
                    else poseStack.mulPose(Axis.XP.rotationDegrees(side == 4 ? 90.0F : -90.0F));
                    poseStack.translate(0.0F, 0.0F, 0.52F);
                    Glow.square(poseStack, collector, 1, AURA, 0.52F, 0, 1, ARGB.white(glow));
                    poseStack.popPose();
                }
            }
            poseStack.popPose();
        }
    }
}
