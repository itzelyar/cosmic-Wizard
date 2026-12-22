package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.IcePrison;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** The ice prison: two see-through blocks of ice around you and a circle of ice spikes. */
public class IcePrisonRenderer extends EntityRenderer<IcePrison, IcePrisonRenderer.State> {
    private static final Identifier TEXTURE = CosmicWizardMod.id("textures/entity/ice_prison.png");

    public static class State extends EntityRenderState {
        public float yRot, size, grow;
        public boolean full;
    }

    /** Model units: 16 = 1 block, y = 24 is the ground. */
    public static class IceModel extends EntityModel<State> {
        public static final ModelLayerLocation LAYER = new ModelLayerLocation(CosmicWizardMod.id("ice_prison"), "main");
        private static final int SPIKES = 7;
        private final ModelPart block;

        public IceModel(ModelPart root) {
            super(root);
            this.block = root.getChild("block");
        }

        public static LayerDefinition createBodyLayer() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            root.addOrReplaceChild("block", CubeListBuilder.create()
                            .texOffs(0, 0).addBox(-8.0F, -34.0F, -8.0F, 16.0F, 34.0F, 16.0F)
                            .texOffs(64, 0).addBox(-6.0F, -38.0F, -5.0F, 11.0F, 38.0F, 11.0F),
                    PartPose.offsetAndRotation(0.0F, 24.0F, 0.0F, 0.0F, 0.35F, 0.0F));
            for (int i = 0; i < SPIKES; i++) {
                float angle = i * Mth.TWO_PI / SPIKES;
                float height = 12.0F + (i * 5 % 7);
                root.addOrReplaceChild("spike" + i, CubeListBuilder.create()
                                .texOffs(16 * i, 64).addBox(-2.0F, -height, -2.0F, 4.0F, height, 4.0F)
                                .texOffs(16 * i, 90).addBox(-1.0F, -height - 5.0F, -1.0F, 2.0F, 6.0F, 2.0F),
                        // stands on a circle and leans outwards
                        PartPose.offsetAndRotation(Mth.sin(angle) * 11.0F, 25.0F, Mth.cos(angle) * 11.0F, -0.35F, angle, 0.0F));
            }
            return LayerDefinition.create(mesh, 128, 128);
        }

        @Override
        public void setupAnim(State state) {
            super.setupAnim(state);
            this.block.visible = state.full;
        }
    }

    private final IceModel model;

    public IcePrisonRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new IceModel(context.bakeLayer(IceModel.LAYER));
        this.shadowRadius = 0.0F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(IcePrison ice, State state, float partialTick) {
        super.extractRenderState(ice, state, partialTick);
        state.yRot = ice.getYRot();
        state.size = ice.getSize();
        state.full = ice.isFull();
        state.grow = Mth.clamp((ice.tickCount + partialTick) / 4.0F, 0.0F, 1.0F);
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        poseStack.pushPose();
        float grow = 1.0F - (1.0F - state.grow) * (1.0F - state.grow);
        poseStack.scale(state.size, state.size * Math.max(0.05F, grow), state.size); // shoots out of the ground
        poseStack.mulPose(Axis.YP.rotationDegrees(-state.yRot));
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.translate(0.0F, -1.501F, 0.0F);
        collector.submitModel(this.model, state, poseStack, RenderTypes.entityTranslucent(TEXTURE),
                state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }
}
