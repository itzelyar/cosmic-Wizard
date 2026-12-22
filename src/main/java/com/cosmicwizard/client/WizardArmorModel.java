package com.cosmicwizard.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;

/** The diamond armor on the Wizard (only visible with showDiamondArmor = true in the config): it follows his poses. */
public class WizardArmorModel extends HumanoidModel<WizardRenderState> {
    public WizardArmorModel(ModelPart root) {
        super(root);
    }

    @Override
    public void setupAnim(WizardRenderState state) {
        super.setupAnim(state);
        WizardPoses.apply(this, state);
    }
}
