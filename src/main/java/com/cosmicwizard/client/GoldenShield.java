package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.CosmicWizard;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The golden shield: a round disc, 3 blocks wide, that always floats between the Wizard and you.
 * Three layers: the golden energy with the dark gate, glowing arcs that turn one way, runes that turn the other way.
 * Every hit adds cracks, and the energy starts to flicker.
 */
final class GoldenShield {
    private GoldenShield() {}

    /** Half the width: 1.5 = 3 blocks. */
    private static final float HALF = 1.5F;
    /** How solid the energy in the middle is. Lower = you see the Wizard better behind it. */
    private static final float SEE_THROUGH = 0.68F;

    private static final RenderType BASE = RenderTypes.eyes(CosmicWizardMod.id("textures/entity/shield_base.png"));
    private static final RenderType RINGS = RenderTypes.eyes(CosmicWizardMod.id("textures/entity/shield_rings.png"));
    private static final RenderType RUNES = RenderTypes.eyes(CosmicWizardMod.id("textures/entity/shield_runes.png"));
    private static final RenderType CRACKS = RenderTypes.eyes(CosmicWizardMod.id("textures/entity/shield_cracks.png"));

    static void submit(WizardRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        float s = state.shieldSize;
        // grows when it appears, shrinks when he lowers it; when it breaks it bursts outwards and fades
        float scale = state.shieldBroken ? 1.0F + (1.0F - s) * 0.7F : s * s * (3.0F - 2.0F * s);
        float alpha = state.shieldBroken ? s : Math.min(1.0F, s * 1.5F);
        alpha *= state.shieldAlpha;
        float age = state.ageInTicks, flash = state.shieldFlash;
        Vec3 d = state.shieldDirection;
        float damage = 1.0F - state.shieldPower;
        float flicker = 1.0F - damage * 0.35F * (0.5F + 0.5F * Mth.sin(age * 1.7F));

        poseStack.pushPose();
        poseStack.translate(d.x * CosmicWizard.SHIELD_DISTANCE, CosmicWizard.SHIELD_HEIGHT + d.y * CosmicWizard.SHIELD_DISTANCE, d.z * CosmicWizard.SHIELD_DISTANCE);
        poseStack.mulPose(Axis.YP.rotation((float) Math.atan2(d.x, d.z)));
        poseStack.mulPose(Axis.XP.rotation((float) -Math.asin(d.y)));
        poseStack.scale(scale, scale, scale);

        Glow.square(poseStack, collector, 1, BASE, HALF, 0, 1, ARGB.white(alpha * flicker * Math.min(1.0F, SEE_THROUGH + flash * 0.4F)));

        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(age * 2.2F));
        Glow.square(poseStack, collector, 2, RINGS, HALF * (1.0F + flash * 0.10F), 0, 1, ARGB.white(alpha));
        poseStack.popPose();

        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(age * -1.1F));
        Glow.square(poseStack, collector, 3, RUNES, HALF * (1.0F + flash * 0.05F), 0, 1, ARGB.white(alpha));
        poseStack.popPose();

        if (damage > 0.02F) { // the crack picture has 3 frames: few, more, everywhere
            int frame = damage < 0.4F ? 0 : damage < 0.7F ? 1 : 2;
            Glow.square(poseStack, collector, 4, CRACKS, HALF, frame, 3, ARGB.white(alpha * Math.min(1.0F, 0.75F + flash * 0.25F)));
        }

        if (flash > 0.0F) { // bright flash when it is hit
            Glow.square(poseStack, collector, 5, RINGS, HALF * (1.05F + (1.0F - flash) * 0.3F), 0, 1, ARGB.white(alpha * flash));
        }
        poseStack.popPose();
    }
}
