package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.CosmicBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

/** A piece of the ground (1x1x1 to 3x3x3 real blocks) that tumbles through the air inside a shell of golden energy. */
public class CosmicBlockRenderer extends EntityRenderer<CosmicBlock, CosmicBlockRenderer.State> {
    private static final RenderType AURA = RenderTypes.eyes(CosmicWizardMod.id("textures/entity/block_aura.png"));

    public static class State extends EntityRenderState {
        public float spinX, spinY, spinZ;
        public int size = 1;
        /** Which blocks are drawn: size x size x size, null = nothing there. */
        public MovingBlockRenderState[] blocks = {};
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
    public void extractRenderState(CosmicBlock piece, State state, float partialTick) {
        super.extractRenderState(piece, state, partialTick);
        int size = state.size = piece.getSize();
        BlockPos pos = BlockPos.containing(piece.getX(), piece.getBoundingBox().maxY, piece.getZ()); // the light up there
        BlockState[] cells = piece.getCells();
        state.blocks = new MovingBlockRenderState[cells.length];
        for (int i = 0; i < cells.length; i++) {
            boolean hidden = size == 3 && i == 13; // the one in the middle
            if (hidden || cells[i].isAir() || cells[i].getRenderShape() != RenderShape.MODEL) continue;
            state.blocks[i] = blockAt(piece.level(), pos, cells[i]);
        }
        // starts straight (it comes out of the ground) and then tumbles, big pieces slower than small ones
        float age = piece.tickCount + partialTick;
        float speed = Mth.clamp((age - 8.0F) / 12.0F, 0.0F, 1.0F) * age * (piece.isFlying() ? 9.0F : 3.0F) / size;
        int id = piece.getId();
        state.spinX = speed * (0.6F + (id % 5) * 0.2F);
        state.spinY = speed * (id % 2 == 0 ? 1.0F : -1.0F);
        state.spinZ = speed * ((id % 3) - 1) * 0.5F;
    }

    /** Everything the game needs to draw a block that isn't part of the world. pos = where it gets its light and its colors from. */
    static MovingBlockRenderState blockAt(Level world, BlockPos pos, BlockState look) {
        MovingBlockRenderState block = new MovingBlockRenderState();
        block.randomSeedPos = pos;
        block.blockPos = pos;
        block.blockState = look;
        if (world instanceof ClientLevel level) {
            block.biome = level.getBiome(pos);
            block.cardinalLighting = level.cardinalLighting();
            block.lightEngine = level.getLightEngine();
        }
        return block;
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        int size = state.size;
        poseStack.pushPose();
        poseStack.translate(0.0F, 0.49F * size, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(state.spinY));
        poseStack.mulPose(Axis.XP.rotationDegrees(state.spinX));
        poseStack.mulPose(Axis.ZP.rotationDegrees(state.spinZ));
        for (int i = 0; i < state.blocks.length; i++) {
            if (state.blocks[i] == null) continue;
            poseStack.pushPose();
            poseStack.translate(i % size - size * 0.5F, i / (size * size) - size * 0.5F, i / size % size - size * 0.5F);
            collector.submitMovingBlock(poseStack, state.blocks[i], state.outlineColor);
            poseStack.popPose();
        }
        // the glowing shell: six sides, a bit bigger than the piece
        float pulse = 0.55F + 0.2F * Mth.sin(state.ageInTicks * 0.35F);
        float half = 0.5F * size + 0.06F;
        for (int side = 0; side < 6; side++) {
            poseStack.pushPose();
            if (side < 4) poseStack.mulPose(Axis.YP.rotationDegrees(side * 90.0F));
            else poseStack.mulPose(Axis.XP.rotationDegrees(side == 4 ? 90.0F : -90.0F));
            poseStack.translate(0.0F, 0.0F, half);
            Glow.square(poseStack, collector, 1, AURA, half, 0, 1, ARGB.white(pulse));
            poseStack.popPose();
        }
        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }
}
