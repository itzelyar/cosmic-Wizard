package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.CosmicBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.FallingBlockRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.RenderShape;

/** A real block that tumbles through the air inside a shell of cosmic energy. */
public class CosmicBlockRenderer extends EntityRenderer<CosmicBlock, CosmicBlockRenderer.State> {
    private static final RenderType AURA = RenderTypes.eyes(CosmicWizardMod.id("textures/entity/block_aura.png"));

    public static class State extends FallingBlockRenderState {
        public float spinX, spinY, spinZ;
    }

    public CosmicBlockRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.5F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(CosmicBlock block, State state, float partialTick) {
        super.extractRenderState(block, state, partialTick);
        BlockPos pos = BlockPos.containing(block.getX(), block.getBoundingBox().maxY, block.getZ()); // the light up there
        state.movingBlockRenderState.randomSeedPos = pos;
        state.movingBlockRenderState.blockPos = pos;
        state.movingBlockRenderState.blockState = block.getBlock();
        if (block.level() instanceof ClientLevel level) {
            state.movingBlockRenderState.biome = level.getBiome(pos);
            state.movingBlockRenderState.cardinalLighting = level.cardinalLighting();
            state.movingBlockRenderState.lightEngine = level.getLightEngine();
        }
        // starts straight (it comes out of the ground) and then tumbles, every block in another direction
        float age = block.tickCount + partialTick;
        float speed = Mth.clamp((age - 5.0F) / 12.0F, 0.0F, 1.0F) * age * (block.isFlying() ? 9.0F : 4.0F);
        int id = block.getId();
        state.spinX = speed * (0.6F + (id % 5) * 0.2F);
        state.spinY = speed * (id % 2 == 0 ? 1.0F : -1.0F);
        state.spinZ = speed * ((id % 3) - 1) * 0.5F;
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        poseStack.pushPose();
        poseStack.translate(0.0F, 0.49F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(state.spinY));
        poseStack.mulPose(Axis.XP.rotationDegrees(state.spinX));
        poseStack.mulPose(Axis.ZP.rotationDegrees(state.spinZ));
        if (state.movingBlockRenderState.blockState.getRenderShape() == RenderShape.MODEL) {
            poseStack.pushPose();
            poseStack.translate(-0.5F, -0.5F, -0.5F);
            collector.submitMovingBlock(poseStack, state.movingBlockRenderState, state.outlineColor);
            poseStack.popPose();
        }
        // the glowing shell: six sides, a bit bigger than the block
        float pulse = 0.55F + 0.2F * Mth.sin(state.ageInTicks * 0.35F);
        for (int side = 0; side < 6; side++) {
            poseStack.pushPose();
            if (side < 4) poseStack.mulPose(Axis.YP.rotationDegrees(side * 90.0F));
            else poseStack.mulPose(Axis.XP.rotationDegrees(side == 4 ? 90.0F : -90.0F));
            poseStack.translate(0.0F, 0.0F, 0.56F);
            Glow.square(poseStack, collector, 1, AURA, 0.56F, 0, 1, ARGB.white(pulse));
            poseStack.popPose();
        }
        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }
}
