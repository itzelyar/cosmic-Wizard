package com.cosmicwizard.client;

import com.cosmicwizard.entity.CosmicWizard;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.phys.Vec3;

/** Everything the renderer needs to know about the Wizard for one frame. */
public class WizardRenderState extends HumanoidRenderState {
    public int phase = CosmicWizard.PHASE_ONE;
    /** Ticks since the transformation began (only while he transforms). */
    public float change;
    public int poseFrom, poseTo;
    public float poseBlend = 1.0F;
    /** 0 = no shield, 1 = full size. */
    public float shieldSize;
    public boolean shieldUp;
    /** 1 = whole, close to 0 = full of cracks. */
    public float shieldPower = 1.0F;
    /** 1 right after a hit, then fades to 0. */
    public float shieldFlash;
    public Vec3 shieldDirection = new Vec3(0.0, 0.0, 1.0);

    /** True as soon as his armor has burst: galaxy skin, robe, crown and halo. */
    public boolean looksCosmic() {
        return this.phase == CosmicWizard.PHASE_TWO
                || (this.phase == CosmicWizard.PHASE_CHANGING && this.change >= CosmicWizard.CHANGE_ARMOR_BREAKS);
    }
}
