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
 * pieces, so he can bend and break it. The body has the shape of a player, so armor fits if you turn it on in the config.
 * The Wizard statues use the same model with a normal wooden staff.
 * Phase 2 also shows the crown, the halo and the crystals that fly around him, and uses another texture.
 * The Cosmic Soul Wizard has a second, bigger halo and more crystals.
 * The boxes and all textures come from the same generator: the texture is painted at 2x detail
 * (256x256 picture on a 128x128 layout).
 */
public class WizardModel extends HumanoidModel<WizardRenderState> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(CosmicWizardMod.id("cosmic_wizard"), "main");

    /** So much bigger is the second halo of the Cosmic Soul Wizard. */
    private static final float HALO_SIZE = 1.45F;

    private final ModelPart beard, crown;
    private final ModelPart collar, cape, capeLower, robe, halo, orbit, soulHalo, soulOrbit;
    private final ModelPart staffLower, staffUpper, staffHalf, plainStaff, fist, leftFist;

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
        this.soulHalo = this.body.getChild("halo2");
        this.soulOrbit = this.body.getChild("orbit2");
        this.staffLower = this.rightArm.getChild("staff_lower");
        this.staffUpper = this.rightArm.getChild("staff_upper");
        this.staffHalf = this.leftArm.getChild("staff_half");
        this.plainStaff = this.rightArm.getChild("plain_staff");
        this.fist = this.rightArm.getChild("fist");
        this.leftFist = this.leftArm.getChild("left_fist");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 35).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F)
                .texOffs(30, 86).addBox(-1.0F, -4.0F, -6.0F, 2.0F, 3.0F, 2.0F),
                PartPose.offset(0.0F, 0.0F, 0.0F));
        head.addOrReplaceChild("hat", CubeListBuilder.create()
                .texOffs(32, 35).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(0.6F)),
                PartPose.offset(0.0F, 0.0F, 0.0F));
        head.addOrReplaceChild("beard", CubeListBuilder.create()
                .texOffs(16, 78).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 5.0F, 2.0F)
                .texOffs(78, 78).addBox(-3.0F, 5.0F, -2.0F, 6.0F, 4.0F, 2.0F)
                .texOffs(58, 86).addBox(-2.0F, 9.0F, -1.5F, 4.0F, 3.0F, 1.0F),
                PartPose.offset(0.0F, -1.0F, -3.6F));
        head.addOrReplaceChild("crown", CubeListBuilder.create()
                .texOffs(24, 66).addBox(-5.0F, 0.0F, -5.0F, 10.0F, 1.0F, 10.0F)
                .texOffs(0, 86).addBox(-1.0F, -5.0F, -5.0F, 2.0F, 5.0F, 1.0F)
                .texOffs(74, 86).addBox(-4.0F, -3.0F, -5.0F, 1.0F, 3.0F, 1.0F)
                .texOffs(78, 86).addBox(3.0F, -3.0F, -5.0F, 1.0F, 3.0F, 1.0F)
                .texOffs(46, 86).addBox(-5.0F, -3.0F, -1.0F, 1.0F, 3.0F, 2.0F)
                .texOffs(52, 86).addBox(4.0F, -3.0F, -1.0F, 1.0F, 3.0F, 2.0F)
                .texOffs(68, 86).addBox(-1.0F, -3.0F, 4.0F, 2.0F, 3.0F, 1.0F),
                PartPose.offset(0.0F, -9.5F, 0.0F));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(104, 0).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F),
                PartPose.offset(0.0F, 0.0F, 0.0F));
        body.addOrReplaceChild("collar", CubeListBuilder.create()
                .texOffs(52, 78).addBox(-6.0F, -4.0F, 0.0F, 12.0F, 5.0F, 1.0F),
                PartPose.offset(0.0F, 0.0F, 2.6F));
        PartDefinition cape = body.addOrReplaceChild("cape", CubeListBuilder.create()
                .texOffs(70, 51).addBox(-6.0F, 0.0F, 0.0F, 12.0F, 11.0F, 1.0F),
                PartPose.offset(0.0F, 0.0F, 3.3F));
        cape.addOrReplaceChild("cape_lower", CubeListBuilder.create()
                .texOffs(8, 51).addBox(-7.0F, 0.0F, 0.0F, 14.0F, 12.0F, 1.0F),
                PartPose.offset(0.0F, 11.0F, 0.0F));
        body.addOrReplaceChild("robe", CubeListBuilder.create()
                .texOffs(38, 51).addBox(-5.0F, 0.0F, -3.0F, 10.0F, 6.0F, 6.0F)
                .texOffs(64, 0).addBox(-6.0F, 6.0F, -4.0F, 12.0F, 8.0F, 8.0F),
                PartPose.offset(0.0F, 10.0F, 0.0F));
        body.addOrReplaceChild("halo", CubeListBuilder.create()
                .texOffs(8, 0).addBox(-12.0F, -12.0F, 0.0F, 24.0F, 24.0F, 0.0F),
                PartPose.offset(0.0F, -4.0F, 5.5F));
        body.addOrReplaceChild("orbit", CubeListBuilder.create()
                .texOffs(94, 78).addBox(-13.0F, -1.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                .texOffs(102, 78).addBox(11.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                .texOffs(110, 78).addBox(-1.0F, 1.0F, -13.0F, 2.0F, 4.0F, 2.0F)
                .texOffs(118, 78).addBox(-1.0F, -2.0F, 11.0F, 2.0F, 4.0F, 2.0F),
                PartPose.offset(0.0F, 5.0F, 0.0F));
        body.addOrReplaceChild("halo2", CubeListBuilder.create()
                .texOffs(8, 0).addBox(-12.0F, -12.0F, 0.0F, 24.0F, 24.0F, 0.0F),
                PartPose.offset(0.0F, -4.0F, 6.8F));
        body.addOrReplaceChild("orbit2", CubeListBuilder.create()
                .texOffs(94, 78).addBox(-13.0F, -1.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                .texOffs(102, 78).addBox(11.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                .texOffs(110, 78).addBox(-1.0F, 1.0F, -13.0F, 2.0F, 4.0F, 2.0F)
                .texOffs(118, 78).addBox(-1.0F, -2.0F, 11.0F, 2.0F, 4.0F, 2.0F),
                PartPose.offset(0.0F, 9.0F, 0.0F));
        PartDefinition right_arm = root.addOrReplaceChild("right_arm", CubeListBuilder.create()
                .texOffs(64, 35).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F),
                PartPose.offset(-5.0F, 2.0F, 0.0F));
        right_arm.addOrReplaceChild("right_cuff", CubeListBuilder.create()
                .texOffs(64, 66).addBox(-3.0F, 0.0F, -3.0F, 6.0F, 4.0F, 6.0F),
                PartPose.offset(-1.0F, 5.0F, 0.0F));
        right_arm.addOrReplaceChild("fist", CubeListBuilder.create()
                .texOffs(96, 51).addBox(-3.0F, -3.0F, -3.0F, 6.0F, 6.0F, 6.0F),
                PartPose.offset(-1.0F, 8.5F, 0.0F));
        right_arm.addOrReplaceChild("staff_lower", CubeListBuilder.create()
                .texOffs(0, 51).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 13.0F, 2.0F)
                .texOffs(6, 86).addBox(-1.5F, 12.0F, -1.5F, 3.0F, 2.0F, 3.0F),
                PartPose.offset(-1.0F, 8.5F, -1.0F));
        right_arm.addOrReplaceChild("staff_upper", CubeListBuilder.create()
                .texOffs(56, 0).addBox(-1.0F, -15.0F, -1.0F, 2.0F, 15.0F, 2.0F)
                .texOffs(36, 78).addBox(-2.0F, -18.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                .texOffs(120, 51).addBox(-4.0F, -25.0F, -1.0F, 2.0F, 8.0F, 2.0F)
                .texOffs(112, 66).addBox(2.0F, -25.0F, -1.0F, 2.0F, 8.0F, 2.0F)
                .texOffs(0, 78).addBox(-2.0F, -24.0F, -2.0F, 4.0F, 4.0F, 4.0F)
                .texOffs(38, 86).addBox(-1.0F, -29.0F, -1.0F, 2.0F, 3.0F, 2.0F),
                PartPose.offset(-1.0F, 8.5F, -1.0F));
        right_arm.addOrReplaceChild("plain_staff", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-1.0F, -18.0F, -1.0F, 2.0F, 33.0F, 2.0F)
                .texOffs(18, 86).addBox(-1.5F, -20.0F, -1.5F, 3.0F, 2.0F, 3.0F)
                .texOffs(120, 66).addBox(-1.0F, -25.0F, -1.0F, 2.0F, 5.0F, 2.0F),
                PartPose.offset(-1.0F, 8.5F, -1.0F));
        PartDefinition left_arm = root.addOrReplaceChild("left_arm", CubeListBuilder.create()
                .texOffs(80, 35).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F),
                PartPose.offset(5.0F, 2.0F, 0.0F));
        left_arm.addOrReplaceChild("left_cuff", CubeListBuilder.create()
                .texOffs(88, 66).addBox(-3.0F, 0.0F, -3.0F, 6.0F, 4.0F, 6.0F),
                PartPose.offset(1.0F, 5.0F, 0.0F));
        left_arm.addOrReplaceChild("left_fist", CubeListBuilder.create()
                .texOffs(0, 66).addBox(-3.0F, -3.0F, -3.0F, 6.0F, 6.0F, 6.0F),
                PartPose.offset(1.0F, 8.5F, 0.0F));
        left_arm.addOrReplaceChild("staff_half", CubeListBuilder.create()
                .texOffs(56, 0).addBox(-1.0F, -15.0F, -1.0F, 2.0F, 15.0F, 2.0F)
                .texOffs(36, 78).addBox(-2.0F, -18.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                .texOffs(120, 51).addBox(-4.0F, -25.0F, -1.0F, 2.0F, 8.0F, 2.0F)
                .texOffs(112, 66).addBox(2.0F, -25.0F, -1.0F, 2.0F, 8.0F, 2.0F)
                .texOffs(0, 78).addBox(-2.0F, -24.0F, -2.0F, 4.0F, 4.0F, 4.0F)
                .texOffs(38, 86).addBox(-1.0F, -29.0F, -1.0F, 2.0F, 3.0F, 2.0F),
                PartPose.offset(1.0F, 8.5F, -1.0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create()
                .texOffs(96, 35).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F),
                PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create()
                .texOffs(112, 35).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F),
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
        this.halo.visible = cosmic && !state.legs;
        this.orbit.visible = cosmic && !state.legs;
        this.soulHalo.visible = (state.soul || state.king) && !state.legs;
        if (state.king) this.crown.xScale = this.crown.yScale = this.crown.zScale = 1.3F;
        this.soulOrbit.visible = (state.soul || state.king) && !state.legs;
        this.rightLeg.visible = !cosmic || state.legs;
        this.leftLeg.visible = !cosmic || state.legs;
        boolean fists = (state.poseTo >= CosmicWizard.POSE_FISTS_READY && state.poseTo <= CosmicWizard.POSE_FIST_LEFT)
                || state.poseTo == CosmicWizard.POSE_LIFT_LOW || state.poseTo == CosmicWizard.POSE_LIFT_HIGH;
        this.fist.visible = fists || state.poseTo == CosmicWizard.POSE_PUNCH_READY || state.poseTo == CosmicWizard.POSE_PUNCH;
        this.leftFist.visible = fists || state.poseTo == CosmicWizard.POSE_GRAB || state.poseTo == CosmicWizard.POSE_SLAM || state.poseTo == CosmicWizard.POSE_STEAL;

        // the staff: whole, bent, broken (then one half is in each hand), gone. In phase 2 he has none, the statues have a normal one
        boolean cosmicStaff = !state.statue && state.phase != CosmicWizard.PHASE_TWO;
        float broken = state.phase == CosmicWizard.PHASE_CHANGING ? state.change - CosmicWizard.CHANGE_STAFF_BREAKS : -1.0F;
        this.plainStaff.visible = state.statue;
        this.staffLower.visible = cosmicStaff && broken < 26.0F;
        this.staffUpper.visible = cosmicStaff && broken < 0.0F;
        this.staffHalf.visible = cosmicStaff && broken >= 0.0F && broken < 26.0F;
        turn(this.plainStaff, angles, WizardPoses.STAFF);
        turn(this.staffLower, angles, WizardPoses.STAFF);
        turn(this.staffUpper, angles, WizardPoses.STAFF_UPPER);
        for (ModelPart staff : new ModelPart[] {this.staffLower, this.staffUpper}) {
            staff.x += angles[WizardPoses.SHIFT];
            staff.y += angles[WizardPoses.SHIFT + 1];
            staff.z += angles[WizardPoses.SHIFT + 2];
        }
        turn(this.staffHalf, WizardPoses.HALF_ANGLES, 0);
        this.staffHalf.x += WizardPoses.HALF_SHIFT[0];
        this.staffHalf.y += WizardPoses.HALF_SHIFT[1];
        this.staffHalf.z += WizardPoses.HALF_SHIFT[2];
        if (broken > 9.0F) { // he lets go: both halves tumble away
            float away = broken - 9.0F;
            this.staffLower.y += away * 1.1F;
            this.staffLower.z += away * 0.5F;
            this.staffLower.zRot += away * 0.20F;
            this.staffHalf.y += away * 1.1F;
            this.staffHalf.z += away * 0.5F;
            this.staffHalf.zRot -= away * 0.20F;
        }

        if (state.frozen) return; // stone: the cloth doesn't move either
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
        if (state.soul || state.king) { // both turn the other way
            this.soulHalo.xScale = this.soulHalo.yScale = HALO_SIZE;
            this.soulHalo.zRot = 0.39F - age * 0.017F;
            this.soulOrbit.yRot = -age * 0.045F;
            this.soulOrbit.y += Mth.cos(age * 0.08F) * 1.5F;
        }
        float kneel = state.kneel;
        if (kneel > 0.0F) { // on his knees: the robe folds up on the ground and the cape lies behind him
            this.robe.xRot += (-this.body.xRot - this.robe.xRot) * kneel;
            this.robe.xScale = 1.0F + 0.22F * kneel;
            this.robe.yScale = 1.0F - 0.5F * kneel;
            this.robe.zScale = 1.0F + 0.3F * kneel;
            this.capeLower.xRot += (1.22F - this.body.xRot - this.cape.xRot - this.capeLower.xRot) * kneel;
        }
    }

    private static void turn(ModelPart part, float[] angles, int start) {
        part.xRot = angles[start];
        part.yRot = angles[start + 1];
        part.zRot = angles[start + 2];
    }
}
