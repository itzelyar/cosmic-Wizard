package com.cosmicwizard.client;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.CosmicWizard;
import com.cosmicwizard.entity.RoyalWizard;
import com.cosmicwizard.entity.SoulWizard;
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
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/**
 * Draws the Wizard: body, glowing parts and the golden shield. His diamond armor is hidden unless the config shows it.
 * The Cosmic Soul Wizard uses the same model: you can see through him, and he comes out of nothing but dust.
 */
public class WizardRenderer extends HumanoidMobRenderer<CosmicWizard, WizardRenderState, WizardModel> {
    private static final Identifier WIZARD = CosmicWizardMod.id("textures/entity/wizard.png");
    private static final Identifier WIZARD_GLOW = CosmicWizardMod.id("textures/entity/wizard_glow.png");
    private static final Identifier COSMIC = CosmicWizardMod.id("textures/entity/cosmic_wizard.png");
    private static final Identifier COSMIC_GLOW = CosmicWizardMod.id("textures/entity/cosmic_wizard_glow.png");
    private static final Identifier SOUL = CosmicWizardMod.id("textures/entity/cosmic_soul_wizard.png");
    private static final Identifier SOUL_GLOW = CosmicWizardMod.id("textures/entity/cosmic_soul_wizard_glow.png");

    /** The King and his six Wizards, in the order of RoyalWizard.Kind. */
    private static final Identifier[] ROYAL = skins(""), ROYAL_GLOW = skins("_glow");

    private static Identifier[] skins(String end) {
        RoyalWizard.Kind[] kinds = RoyalWizard.Kind.values();
        Identifier[] skins = new Identifier[kinds.length];
        for (int i = 0; i < kinds.length; i++) {
            String name = switch (kinds[i]) {
                case KING -> "king_wizard";
                case SOUL -> "cosmic_soul_wizard";
                default -> "royal_" + kinds[i].key();
            };
            skins[i] = CosmicWizardMod.id("textures/entity/" + name + end + ".png");
        }
        return skins;
    }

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
        state.kneel = state.phase == CosmicWizard.PHASE_CHANGING ? kneeling(state.change) : 0.0F;
        if (wizard instanceof SoulWizard soul) {
            state.soul = true;
            state.form = soul.getForm(partialTick);
            state.energy = soul.getEnergy();
        }
        if (wizard instanceof RoyalWizard royal) {
            RoyalWizard.Kind kind = royal.kind();
            state.royal = kind.ordinal();
            state.soul = kind == RoyalWizard.Kind.SOUL;
            state.king = kind != RoyalWizard.Kind.SOUL;
            state.legs = kind == RoyalWizard.Kind.POWER;
        }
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

    /** He lifts himself up to his knees, stays there until the staff is broken, and then the dust lifts him into the air. */
    private static float kneeling(float change) {
        float down = Mth.clamp((change - CosmicWizard.CHANGE_SITS_UP - 2.0F) / 26.0F, 0.0F, 1.0F);
        float up = Mth.clamp((change - CosmicWizard.CHANGE_RISE) / 26.0F, 0.0F, 1.0F);
        return smooth(down) * (1.0F - smooth(up));
    }

    private static float smooth(float t) { return t * t * (3.0F - 2.0F * t); }

    @Override
    public Identifier getTextureLocation(WizardRenderState state) {
        if (state.royal >= 0) return ROYAL[state.royal];
        return state.soul ? SOUL : state.looksCosmic() ? COSMIC : WIZARD;
    }

    /** How solid the Cosmic Soul Wizard is right now. */
    private static float solid(WizardRenderState state) { return state.form * (0.25F + 0.75F * state.energy); }

    @Override
    protected int getModelTint(WizardRenderState state) {
        return state.soul ? ARGB.white(solid(state)) : super.getModelTint(state);
    }

    @Override
    protected RenderType getRenderType(WizardRenderState state, boolean visible, boolean ghostly, boolean glowing) {
        return state.soul && visible ? RenderTypes.entityTranslucent(SOUL) : super.getRenderType(state, visible, ghostly, glowing);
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
            // the fake death: falls on his back, lies there, and slowly lifts himself up again, but only to his knees
            float down = Mth.clamp(state.change / CosmicWizard.CHANGE_FALLEN, 0.0F, 1.0F);
            float up = Mth.clamp((state.change - CosmicWizard.CHANGE_SITS_UP) / 26.0F, 0.0F, 1.0F);
            float fall = down * down * (1.0F - smooth(up));
            if (fall > 0.0F) {
                poseStack.translate(0.0F, 0.28F * fall, -0.9F * fall);
                poseStack.mulPose(Axis.XP.rotationDegrees(88.0F * fall));
            }
            poseStack.translate(0.0F, -WizardPoses.KNEEL * state.kneel, 0.0F);
            // trembles while he bends the staff
            float bend = Mth.clamp((state.change - CosmicWizard.CHANGE_BENDS) / (CosmicWizard.CHANGE_STAFF_BREAKS - CosmicWizard.CHANGE_BENDS), 0.0F, 1.0F);
            if (bend > 0.0F && bend < 1.0F) poseStack.mulPose(Axis.YP.rotationDegrees(Mth.sin(state.ageInTicks * 2.9F) * 2.2F * bend));
            // shaking right before the armor bursts
            float shake = Mth.clamp((state.change - CosmicWizard.CHANGE_ARMOR_BREAKS + 26.0F) / 26.0F, 0.0F, 1.0F);
            if (shake > 0.0F && shake < 1.0F) {
                poseStack.mulPose(Axis.YP.rotationDegrees(Mth.sin(state.ageInTicks * 2.6F) * 6.0F * shake));
            }
        }
        if (state.form < 1.0F) {
            // the dust turns into his body: he grows out of a small spinning star
            float left = 1.0F - smooth(state.form), size = 1.0F - left * 0.95F;
            poseStack.translate(0.0F, 1.1F * (1.0F - size), 0.0F);
            poseStack.scale(size, size, size);
            poseStack.mulPose(Axis.YP.rotationDegrees(left * left * -1440.0F));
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
            if (state.phase == CosmicWizard.PHASE_CHANGING && state.change > 6.0F && state.change < CosmicWizard.CHANGE_SITS_UP + 10.0F) return;
            if (state.soul) {
                collector.order(1).submitModel(this.getParentModel(), state, poseStack, RenderTypes.eyes(SOUL_GLOW), LightCoordsUtil.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY, ARGB.white(solid(state)), null, state.outlineColor, null);
                return;
            }
            Identifier glow = state.royal >= 0 ? ROYAL_GLOW[state.royal] : state.looksCosmic() ? COSMIC_GLOW : WIZARD_GLOW;
            collector.order(1).submitModel(this.getParentModel(), state, poseStack, RenderTypes.eyes(glow),
                    LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
        }
    }
}
