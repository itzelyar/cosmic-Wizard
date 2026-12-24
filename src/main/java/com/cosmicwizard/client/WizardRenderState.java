package com.cosmicwizard.client;

import com.cosmicwizard.entity.CosmicWizard;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.phys.Vec3;

/** Everything the renderer needs to know about the Wizard (or one of his statues) for one frame. */
public class WizardRenderState extends HumanoidRenderState {
    public int phase = CosmicWizard.PHASE_ONE;
    /** Which one of the King's Wizards this is (RoyalWizard.Kind), -1 = none of them. */
    public int royal = -1;
    /** Ticks since the transformation began (only while he transforms). */
    public float change;
    public int poseFrom, poseTo;
    public float poseBlend = 1.0F;
    /** 0 = no shield, 1 = full size. */
    public float shieldSize;
    public boolean shieldUp;
    /** True while the pieces of a broken shield fly apart (not when he just lowers it). */
    public boolean shieldBroken;
    /** 1 = whole, close to 0 = full of cracks. */
    public float shieldPower = 1.0F;
    /** 1 right after a hit, then fades to 0. */
    public float shieldFlash;
    /** How well you can see it, 1 = like always. Less for your own shield in your own view. */
    public float shieldAlpha = 1.0F;
    public Vec3 shieldDirection = new Vec3(0.0, 0.0, 1.0);
    /** 0 = he stands (or lies), 1 = he is on his knees. */
    public float kneel;

    /** True for the Cosmic Soul Wizard. */
    public boolean soul;
    /** 0 = only dust, 1 = his body is complete. */
    public float form = 1.0F;
    /** 1 = full of energy, 0 = he has given everything away and you can hardly see him. */
    public float energy = 1.0F;

    /** True for the King Wizard: two halos and a bigger crown. */
    public boolean king;
    /** True for The Cosmic Power Wizard: he can't fly, he stands on his legs and has no halo. */
    public boolean legs;

    /** True for the Wizard statues: they have a normal wooden staff. */
    public boolean statue;
    /** Statues: still made of stone, so nothing moves. */
    public boolean frozen;
    /** Statues: 0 = stone, 1 = golden cracks everywhere. */
    public float cracks;
    /** Statues: 0 = alive, 1 = about to fall apart. */
    public float shattering;

    /** True as soon as his armor has burst: galaxy skin, robe, crown and halo. */
    public boolean looksCosmic() {
        return this.phase == CosmicWizard.PHASE_TWO
                || (this.phase == CosmicWizard.PHASE_CHANGING && this.change >= CosmicWizard.CHANGE_ARMOR_BREAKS);
    }
}
