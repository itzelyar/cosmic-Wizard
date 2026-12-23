package com.cosmicwizard.client;

import com.cosmicwizard.entity.CosmicWizard;
import com.cosmicwizard.entity.StaffShield;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** The Wizard's golden shield, but in front of you. In your own view it is a bit further away and you can see through it. */
public class StaffShieldRenderer extends EntityRenderer<StaffShield, StaffShieldRenderer.State> {
    public static class State extends WizardRenderState {
        /** From the place of this entity to the middle of the owner's shield (without the distance to him). */
        public Vec3 shift = Vec3.ZERO;
    }

    public StaffShieldRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(StaffShield shield, State state, float partialTick) {
        super.extractRenderState(shield, state, partialTick);
        Entity owner = shield.getOwner();
        state.shieldSize = owner == null ? 0.0F : Mth.clamp((shield.tickCount + partialTick) / 5.0F, 0.0F, 1.0F);
        if (owner == null) return;
        Minecraft mc = Minecraft.getInstance();
        boolean mine = owner == mc.player && mc.options.getCameraType().isFirstPerson();
        state.shieldPower = shield.getPower();
        state.shieldFlash = Math.max(0.0F, shield.flash - partialTick) / 6.0F;
        state.shieldDirection = shield.direction(owner, partialTick);
        state.shieldAlpha = mine ? 0.2F + 0.35F * state.shieldFlash : 1.0F;
        // the game draws this entity at its own place, but the shield belongs to where the owner is right now
        Vec3 eye = owner.getEyePosition(partialTick).subtract(state.x, state.y, state.z);
        state.shift = eye.add(0.0, mine ? 0.0 : -0.35, 0.0).add(state.shieldDirection.scale(mine ? 1.1 : 0.0));
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.shieldSize > 0.01F) {
            poseStack.pushPose();
            poseStack.translate(state.shift.x, state.shift.y - CosmicWizard.SHIELD_HEIGHT, state.shift.z);
            GoldenShield.submit(state, poseStack, collector);
            poseStack.popPose();
        }
        super.submit(state, poseStack, collector, camera);
    }
}
