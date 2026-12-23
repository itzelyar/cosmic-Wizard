package com.cosmicwizard.client;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.CosmicWizard;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/** Draws the Wizard: body, glowing parts and the golden shield. His diamond armor is hidden unless the config shows it. */
public class WizardRenderer extends HumanoidMobRenderer<CosmicWizard, WizardRenderState, WizardModel> {
    private static final Identifier WIZARD = CosmicWizardMod.id("textures/entity/wizard.png");
    private static final Identifier WIZARD_GLOW = CosmicWizardMod.id("textures/entity/wizard_glow.png");
    private static final Identifier COSMIC = CosmicWizardMod.id("textures/entity/cosmic_wizard.png");
    private static final Identifier COSMIC_GLOW = CosmicWizardMod.id("textures/entity/cosmic_wizard_glow.png");

    public WizardRenderer(EntityRendererProvider.Context context) {
        super(context, new WizardModel(context.bakeLayer(WizardModel.LAYER)), 0.5F);
        this.addLayer(new HumanoidArmorLayer<>(
                this,
                ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), WizardArmorModel::new),
                context.getEquipmentRenderer()));
        this.addLayer(new GlowLayer(this));
    }

    @Override
    public WizardRenderState createRenderState() {
        return new WizardRenderState();
    }

    @Override
    public void extractRenderState(CosmicWizard wizard, WizardRenderState state, float partialTick) {
        super.extractRenderState(wizard, state, partialTick);
        state.phase = wizard.getPhase();
        state.change = wizard.getChangeTicks() + partialTick;
        state.poseFrom = wizard.poseFrom;
        state.poseTo = wizard.poseTo;
        state.poseBlend = Mth.lerp(partialTick, wizard.poseBlendO, wizard.poseBlend);
        state.shieldSize = Mth.lerp(partialTick, wizard.shieldSizeO, wizard.shieldSize);
        state.shieldUp = wizard.isShieldUp();
        state.shieldBroken = wizard.shieldBroken;
        state.shieldPower = wizard.getShieldPower();
        state.shieldFlash = Math.max(0.0F, wizard.shieldFlash - partialTick) / 6.0F;
        if (state.shieldSize > 0.0F) state.shieldDirection = wizard.shieldDirection(partialTick);
        if (wizard.deathTime > 0) state.hasRedOverlay = false; // he dissolves into stars instead of turning red
        if (!Config.SHOW_ARMOR.get()) { // the armor protects him, but nobody can see it
            state.headEquipment = ItemStack.EMPTY;
            state.chestEquipment = ItemStack.EMPTY;
            state.legsEquipment = ItemStack.EMPTY;
            state.feetEquipment = ItemStack.EMPTY;
        }
    }

    @Override
    public Identifier getTextureLocation(WizardRenderState state) {
        return state.looksCosmic() ? COSMIC : WIZARD;
    }

    /** The shield reaches further than his body: draw him as long as the shield could be on the screen. */
    @Override
    protected AABB getBoundingBoxForCulling(CosmicWizard wizard) {
        return super.getBoundingBoxForCulling(wizard).inflate(2.5);
    }

    /** No tipping over when he really dies, see below. */
    @Override
    protected float getFlipDegrees() {
        return 0.0F;
    }

    @Override
    protected void setupRotations(WizardRenderState state, PoseStack poseStack, float bodyRot, float scale) {
        super.setupRotations(state, poseStack, bodyRot, scale);
        if (state.phase == CosmicWizard.PHASE_CHANGING) {
            // the fake death: falls on his back, lies there, and slowly gets up again
            float down = Mth.clamp(state.change / CosmicWizard.CHANGE_FALLEN, 0.0F, 1.0F);
            float up = Mth.clamp((state.change - CosmicWizard.CHANGE_GETS_UP) / 24.0F, 0.0F, 1.0F);
            float fall = down * down * (1.0F - up * up * (3.0F - 2.0F * up));
            if (fall > 0.0F) {
                poseStack.translate(0.0F, 0.28F * fall, -0.9F * fall);
                poseStack.mulPose(Axis.XP.rotationDegrees(88.0F * fall));
            }
            float kneel = Mth.clamp((state.change - CosmicWizard.CHANGE_GETS_UP - 8.0F) / (CosmicWizard.CHANGE_STANDS - CosmicWizard.CHANGE_GETS_UP), 0.0F, 1.0F);
            poseStack.translate(0.0F, -0.35F * Mth.sin(kneel * Mth.PI), 0.0F); // on his knees
            // trembles while he bends the staff
            float bend = Mth.clamp((state.change - CosmicWizard.CHANGE_BENDS) / (CosmicWizard.CHANGE_STAFF_BREAKS - CosmicWizard.CHANGE_BENDS), 0.0F, 1.0F);
            if (bend > 0.0F && bend < 1.0F) poseStack.mulPose(Axis.YP.rotationDegrees(Mth.sin(state.ageInTicks * 2.9F) * 2.2F * bend));
            // shaking right before the armor bursts
            float shake = Mth.clamp((state.change - CosmicWizard.CHANGE_ARMOR_BREAKS + 26.0F) / 26.0F, 0.0F, 1.0F);
            if (shake > 0.0F && shake < 1.0F) {
                poseStack.mulPose(Axis.YP.rotationDegrees(Mth.sin(state.ageInTicks * 2.6F) * 6.0F * shake));
            }
        }
        if (state.deathTime > 0.0F) {
            // the real death: spins faster and faster and shrinks into a star
            float t = Mth.clamp(state.deathTime / CosmicWizard.DEATH_TICKS, 0.0F, 1.0F);
            float size = 1.0F - t * t * t * 0.95F;
            poseStack.translate(0.0F, 1.1F * (1.0F - size), 0.0F);
            poseStack.scale(size, size, size);
            poseStack.mulPose(Axis.YP.rotationDegrees(t * t * 1440.0F));
        }
    }

    @Override
    public void submit(WizardRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        super.submit(state, poseStack, collector, camera);
        if (state.shieldSize > 0.01F) GoldenShield.submit(state, poseStack, collector);
    }

    /** Eyes, staff, stars, halo...: drawn a second time at full brightness. */
    private static final class GlowLayer extends RenderLayer<WizardRenderState, WizardModel> {
        private GlowLayer(RenderLayerParent<WizardRenderState, WizardModel> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, WizardRenderState state, float yRot, float xRot) {
            // everything goes dark while he plays dead
            if (state.phase == CosmicWizard.PHASE_CHANGING && state.change > 6.0F && state.change < CosmicWizard.CHANGE_GETS_UP + 10.0F) return;
            Identifier glow = state.looksCosmic() ? COSMIC_GLOW : WIZARD_GLOW;
            collector.order(1).submitModel(this.getParentModel(), state, poseStack, RenderTypes.eyes(glow),
                    LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
        }
    }
}
