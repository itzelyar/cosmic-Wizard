package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.CosmicWizard;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/**
 * The Wizard: a hood, a beard, a long robe, a cape, wide sleeves and the cosmic staff. The staff is made of two
 * pieces, so it can break. The body has the shape of a player, so armor fits if you turn it on in the config.
 * Phase 2 also shows the crown, the halo and the crystals that fly around him, and uses another texture.
 * The boxes and both textures come from the same generator: the texture is painted at 2x detail
 * (256x256 picture on a 128x128 layout).
 */
public class WizardModel extends HumanoidModel<WizardRenderState> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(CosmicWizardMod.id("cosmic_wizard"), "main");

    private final ModelPart beard, crown;
    private final ModelPart collar, cape, capeLower, robe, halo, orbit;
    private final ModelPart staffLower, staffUpper, fist;

    public WizardModel(ModelPart root) {
        super(root);
        this.beard = this.head.getChild("beard");
        this.crown = this.head.getChild("crown");
        this.collar = this.body.getChild("collar");
        this.cape = this.body.getChild("cape");
        this.capeLower = this.cape.getChild("cape_lower");
        this.robe = this.body.getChild("robe");
        this.halo = this.body.getChild("halo");
        this.orbit = this.body.getChild("orbit");
        this.staffLower = this.rightArm.getChild("staff_lower");
        this.staffUpper = this.rightArm.getChild("staff_upper");
        this.fist = this.rightArm.getChild("fist");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(96, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F)
                .texOffs(108, 64).addBox(-1.0F, -4.0F, -6.0F, 2.0F, 3.0F, 2.0F),
                PartPose.offset(0.0F, 0.0F, 0.0F));
        head.addOrReplaceChild("hat", CubeListBuilder.create()
                .texOffs(0, 24).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(0.6F)),
                PartPose.offset(0.0F, 0.0F, 0.0F));
        head.addOrReplaceChild("beard", CubeListBuilder.create()
                .texOffs(104, 53).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 5.0F, 2.0F)
                .texOffs(42, 64).addBox(-3.0F, 5.0F, -2.0F, 6.0F, 4.0F, 2.0F)
                .texOffs(12, 71).addBox(-2.0F, 9.0F, -1.5F, 4.0F, 3.0F, 1.0F),
                PartPose.offset(0.0F, -1.0F, -3.6F));
        head.addOrReplaceChild("crown", CubeListBuilder.create()
                .texOffs(0, 53).addBox(-5.0F, 0.0F, -5.0F, 10.0F, 1.0F, 10.0F)
                .texOffs(90, 64).addBox(-1.0F, -5.0F, -5.0F, 2.0F, 5.0F, 1.0F)
                .texOffs(124, 53).addBox(-4.0F, -3.0F, -5.0F, 1.0F, 3.0F, 1.0F)
                .texOffs(124, 64).addBox(3.0F, -3.0F, -5.0F, 1.0F, 3.0F, 1.0F)
                .texOffs(0, 71).addBox(-5.0F, -3.0F, -1.0F, 1.0F, 3.0F, 2.0F)
                .texOffs(6, 71).addBox(4.0F, -3.0F, -1.0F, 1.0F, 3.0F, 2.0F)
                .texOffs(22, 71).addBox(-1.0F, -3.0F, 4.0F, 2.0F, 3.0F, 1.0F),
                PartPose.offset(0.0F, -9.5F, 0.0F));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(32, 24).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F),
                PartPose.offset(0.0F, 0.0F, 0.0F));
        body.addOrReplaceChild("collar", CubeListBuilder.create()
                .texOffs(16, 64).addBox(-6.0F, -4.0F, 0.0F, 12.0F, 5.0F, 1.0F),
                PartPose.offset(0.0F, 0.0F, 2.6F));
        PartDefinition cape = body.addOrReplaceChild("cape", CubeListBuilder.create()
                .texOffs(62, 40).addBox(-6.0F, 0.0F, 0.0F, 12.0F, 11.0F, 1.0F),
                PartPose.offset(0.0F, 0.0F, 3.3F));
        cape.addOrReplaceChild("cape_lower", CubeListBuilder.create()
                .texOffs(0, 40).addBox(-7.0F, 0.0F, 0.0F, 14.0F, 12.0F, 1.0F),
                PartPose.offset(0.0F, 11.0F, 0.0F));
        body.addOrReplaceChild("robe", CubeListBuilder.create()
                .texOffs(30, 40).addBox(-5.0F, 0.0F, -3.0F, 10.0F, 6.0F, 6.0F)
                .texOffs(56, 0).addBox(-6.0F, 6.0F, -4.0F, 12.0F, 8.0F, 8.0F),
                PartPose.offset(0.0F, 10.0F, 0.0F));
        body.addOrReplaceChild("halo", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-12.0F, -12.0F, 0.0F, 24.0F, 24.0F, 0.0F),
                PartPose.offset(0.0F, -4.0F, 5.5F));
        body.addOrReplaceChild("orbit", CubeListBuilder.create()
                .texOffs(58, 64).addBox(-13.0F, -1.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                .texOffs(66, 64).addBox(11.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                .texOffs(74, 64).addBox(-1.0F, 1.0F, -13.0F, 2.0F, 4.0F, 2.0F)
                .texOffs(82, 64).addBox(-1.0F, -2.0F, 11.0F, 2.0F, 4.0F, 2.0F),
                PartPose.offset(0.0F, 5.0F, 0.0F));
        PartDefinition right_arm = root.addOrReplaceChild("right_arm", CubeListBuilder.create()
                .texOffs(56, 24).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F),
                PartPose.offset(-5.0F, 2.0F, 0.0F));
        right_arm.addOrReplaceChild("right_cuff", CubeListBuilder.create()
                .texOffs(40, 53).addBox(-3.0F, 0.0F, -3.0F, 6.0F, 4.0F, 6.0F),
                PartPose.offset(-1.0F, 5.0F, 0.0F));
        right_arm.addOrReplaceChild("fist", CubeListBuilder.create()
                .texOffs(88, 40).addBox(-3.0F, -3.0F, -3.0F, 6.0F, 6.0F, 6.0F),
                PartPose.offset(-1.0F, 8.5F, 0.0F));
        right_arm.addOrReplaceChild("staff_lower", CubeListBuilder.create()
                .texOffs(120, 24).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 13.0F, 2.0F)
                .texOffs(96, 64).addBox(-1.5F, 12.0F, -1.5F, 3.0F, 2.0F, 3.0F),
                PartPose.offset(-1.0F, 8.5F, -1.0F));
        right_arm.addOrReplaceChild("staff_upper", CubeListBuilder.create()
                .texOffs(48, 0).addBox(-1.0F, -15.0F, -1.0F, 2.0F, 15.0F, 2.0F)
                .texOffs(0, 64).addBox(-2.0F, -18.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                .texOffs(112, 40).addBox(-4.0F, -25.0F, -1.0F, 2.0F, 8.0F, 2.0F)
                .texOffs(120, 40).addBox(2.0F, -25.0F, -1.0F, 2.0F, 8.0F, 2.0F)
                .texOffs(88, 53).addBox(-2.0F, -24.0F, -2.0F, 4.0F, 4.0F, 4.0F)
                .texOffs(116, 64).addBox(-1.0F, -29.0F, -1.0F, 2.0F, 3.0F, 2.0F),
                PartPose.offset(-1.0F, 8.5F, -1.0F));
        PartDefinition left_arm = root.addOrReplaceChild("left_arm", CubeListBuilder.create()
                .texOffs(72, 24).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F),
                PartPose.offset(5.0F, 2.0F, 0.0F));
        left_arm.addOrReplaceChild("left_cuff", CubeListBuilder.create()
                .texOffs(64, 53).addBox(-3.0F, 0.0F, -3.0F, 6.0F, 4.0F, 6.0F),
                PartPose.offset(1.0F, 5.0F, 0.0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create()
                .texOffs(88, 24).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F),
                PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create()
                .texOffs(104, 24).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F),
                PartPose.offset(1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(WizardRenderState state) {
        super.setupAnim(state); // resets every part
        float[] angles = WizardPoses.apply(this, state);
        float age = state.ageInTicks;
        boolean cosmic = state.looksCosmic();

        // which parts exist right now
        this.crown.visible = cosmic;
        this.halo.visible = cosmic;
        this.orbit.visible = cosmic;
        this.rightLeg.visible = !cosmic;
        this.leftLeg.visible = !cosmic;
        this.fist.visible = state.poseTo == CosmicWizard.POSE_PUNCH_READY || state.poseTo == CosmicWizard.POSE_PUNCH;

        // the staff: whole, breaking, gone
        float broken = state.phase == CosmicWizard.PHASE_CHANGING ? state.change - CosmicWizard.CHANGE_STAFF_BREAKS : -1.0F;
        this.staffLower.visible = state.phase != CosmicWizard.PHASE_TWO && broken < 26.0F;
        this.staffUpper.visible = state.phase != CosmicWizard.PHASE_TWO && broken < 14.0F;
        for (ModelPart staff : new ModelPart[] {this.staffLower, this.staffUpper}) {
            staff.xRot = angles[WizardPoses.STAFF];
            staff.yRot = angles[WizardPoses.STAFF + 1];
            staff.zRot = angles[WizardPoses.STAFF + 2];
        }
        if (broken > 0.0F) { // the upper half jumps away
            this.staffUpper.x -= broken * 0.7F;
            this.staffUpper.z -= broken * 0.9F - broken * broken * 0.05F;
            this.staffUpper.zRot += broken * 0.22F;
        }

        // cloth and beard move a little
        float speed = Math.min(1.0F, state.walkAnimationSpeed);
        float wave = Mth.sin(age * 0.09F);
        this.collar.xRot = -0.25F;
        this.cape.xRot = 0.10F + speed * 0.45F + wave * 0.03F + (cosmic ? 0.10F : 0.0F) - Math.min(0.0F, this.body.xRot) * 0.5F;
        this.capeLower.xRot = 0.08F + speed * 0.25F + Mth.sin(age * 0.09F - 1.0F) * 0.06F;
        this.beard.xRot = Math.max(0.0F, -this.head.xRot) * -0.6F + Mth.sin(age * 0.07F + 1.0F) * 0.03F;
        this.beard.zRot = Mth.sin(age * 0.05F) * 0.03F;
        this.robe.zRot = Mth.cos(state.walkAnimationPos * 0.6662F) * speed * 0.05F;
        // fast flight: the robe streams behind him
        this.robe.xRot = (cosmic ? 0.05F + wave * 0.05F : 0.0F) + Math.max(0.0F, this.body.xRot) * (cosmic ? 0.45F : -0.6F);
        if (cosmic) {
            this.robe.zRot += Mth.sin(age * 0.06F) * 0.04F;
            this.crown.y += Mth.sin(age * 0.08F) * 0.5F - 0.5F;
            this.crown.yRot = Mth.sin(age * 0.03F) * 0.15F;
            this.halo.zRot = age * 0.025F;
            this.orbit.yRot = age * 0.06F;
            this.orbit.y += Mth.sin(age * 0.1F) * 1.5F;
        }
    }
}
