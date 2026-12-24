package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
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
 * The Dark Lord: his right half (arm, leg, half of his face) is fire and lava, his left half is black armor. The sword is
 * in his left hand. The boxes, the poses and the textures come from the same generator.
 */
public class DarkLordModel extends HumanoidModel<DarkLordRenderState> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(CosmicWizardMod.id("dark_lord"), "main");

    /** One row per DarkLord.POSE_... number: x, y, z rotation of head, body, right arm, left arm, right leg, left leg, sword. */
    private static final float[][] POSES = {
            {0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.05F, 0.0F, 0.16F, -0.25F, 0.0F, -0.18F, 0.0F, 0.0F, 0.04F, 0.0F, 0.0F, -0.04F, 1.35F, 0.0F, 0.1F}, // IDLE
            {0.0F, 0.0F, 0.0F, 0.0F, -0.55F, 0.0F, 0.3F, 0.0F, 0.35F, -2.5F, 0.2F, -0.45F, 0.25F, 0.0F, 0.05F, -0.25F, 0.0F, -0.05F, 0.7F, 0.0F, -0.2F}, // SLASH_READY
            {0.1F, 0.0F, 0.0F, 0.25F, 0.6F, 0.0F, 0.5F, 0.0F, 0.5F, -0.75F, -0.75F, 0.15F, -0.35F, 0.0F, 0.05F, 0.4F, 0.0F, -0.05F, 1.55F, 0.0F, 0.3F}, // SLASH
            {0.0F, 0.0F, 0.0F, 0.0F, 0.6F, 0.0F, 0.85F, 0.0F, 0.4F, -0.6F, 0.0F, -0.3F, 0.3F, 0.0F, 0.05F, -0.3F, 0.0F, -0.05F, 1.2F, 0.0F, 0.1F}, // PUNCH_READY
            {-0.1F, 0.0F, 0.0F, 0.35F, -0.5F, 0.0F, -1.65F, -0.1F, 0.0F, 0.55F, 0.0F, -0.4F, 0.55F, 0.0F, 0.05F, -0.35F, 0.0F, -0.05F, 1.2F, 0.0F, 0.1F}, // PUNCH
            {-0.4F, 0.0F, 0.0F, -0.1F, 0.0F, 0.0F, -2.8F, 0.0F, 0.25F, -0.2F, 0.0F, -0.35F, 0.1F, 0.0F, 0.08F, -0.1F, 0.0F, -0.08F, 1.3F, 0.0F, 0.1F}, // RAISE
            {0.0F, 0.0F, 0.0F, 0.1F, -0.35F, 0.0F, -1.55F, 0.05F, 0.0F, -0.1F, 0.0F, -0.4F, 0.3F, 0.0F, 0.05F, -0.3F, 0.0F, -0.05F, 1.3F, 0.0F, 0.1F}, // BREATH
            {0.35F, 0.0F, 0.0F, 0.3F, 0.0F, 0.0F, -0.2F, 0.0F, 0.3F, -1.05F, 0.2F, 0.05F, 1.35F, 0.0F, 0.05F, -0.9F, 0.0F, -0.05F, 1.95F, 0.0F, 0.0F}, // KNEEL
            {0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -0.75F, -0.35F, 0.15F, -0.25F, 0.0F, -0.18F, 0.0F, 0.0F, 0.04F, 0.0F, 0.0F, -0.04F, 1.35F, 0.0F, 0.1F}, // TALK
            {-0.05F, 0.2F, 0.0F, 0.0F, 0.25F, 0.0F, 0.1F, 0.0F, 0.2F, -1.5F, 0.1F, 0.0F, 0.1F, 0.0F, 0.05F, -0.1F, 0.0F, -0.05F, 1.57F, 0.0F, 0.0F}, // POINT
            {0.0F, 0.0F, 0.0F, 0.1F, -0.35F, 0.0F, -1.75F, 0.1F, 0.0F, 0.45F, 0.0F, -0.35F, 0.3F, 0.0F, 0.05F, -0.3F, 0.0F, -0.05F, 1.3F, 0.0F, 0.1F}, // GRAB
            {0.0F, 0.0F, 0.0F, 0.0F, -0.5F, 0.0F, -1.6F, 0.35F, 0.0F, 0.75F, -0.1F, -0.25F, 0.35F, 0.0F, 0.05F, -0.35F, 0.0F, -0.05F, 0.82F, 0.0F, 0.0F}, // STAB_READY
            {0.1F, 0.0F, 0.0F, 0.3F, 0.6F, 0.0F, -0.6F, 0.0F, 0.5F, -1.45F, -0.35F, 0.0F, -0.4F, 0.0F, 0.05F, 0.45F, 0.0F, -0.05F, 3.0F, 0.0F, 0.0F}, // STAB
            {0.1F, 0.0F, 0.0F, 0.15F, 0.0F, 0.0F, -0.3F, 0.0F, 1.45F, -1.35F, -1.2F, -0.25F, 0.3F, 0.0F, 0.12F, -0.3F, 0.0F, -0.12F, 2.95F, 0.0F, 0.0F}, // SPIN
            {0.1F, 0.0F, 0.0F, 0.0F, 0.15F, 0.0F, -1.3F, -0.75F, 0.0F, -1.1F, 0.75F, 0.0F, 0.12F, 0.0F, 0.08F, -0.12F, 0.0F, -0.08F, 0.4F, 0.0F, -0.9F}, // SHIELD
            {0.2F, 0.0F, 0.0F, 0.25F, 0.0F, 0.0F, -2.3F, 0.0F, 0.55F, -2.7F, 0.0F, -0.35F, 0.7F, 0.0F, 0.05F, -0.5F, 0.0F, -0.05F, 0.4F, 0.0F, 0.0F}, // LEAP
    };
    private static final int HEAD = 0, BODY = 3, RIGHT_ARM = 6, LEFT_ARM = 9, RIGHT_LEG = 12, LEFT_LEG = 15, SWORD = 18;
    /** So far his body sinks down when he is on his knee (in pixels). */
    private static final float KNEEL = 5.5F;

    private final ModelPart horn, flames, tabard, cape, fireArm, sword;

    public DarkLordModel(ModelPart root) {
        super(root);
        this.horn = this.head.getChild("horn");
        this.flames = this.head.getChild("flames");
        this.tabard = this.body.getChild("tabard");
        this.cape = this.body.getChild("cape");
        this.fireArm = this.rightArm.getChild("fire_arm");
        this.sword = this.leftArm.getChild("sword");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(64, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F),
                PartPose.offset(0.0F, 0.0F, 0.0F));
        head.addOrReplaceChild("hat", CubeListBuilder.create()
                .texOffs(96, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(0.6F)),
                PartPose.offset(0.0F, 0.0F, 0.0F));
        head.addOrReplaceChild("horn", CubeListBuilder.create()
                .texOffs(104, 41).addBox(0.0F, -1.5F, -1.5F, 3.0F, 3.0F, 3.0F)
                .texOffs(96, 41).addBox(2.0F, -7.0F, -1.0F, 2.0F, 6.0F, 2.0F)
                .texOffs(122, 25).addBox(1.0F, -10.0F, -0.5F, 1.0F, 4.0F, 1.0F),
                PartPose.offset(4.4F, -6.0F, 0.0F));
        head.addOrReplaceChild("flames", CubeListBuilder.create()
                .texOffs(88, 25).addBox(-5.0F, -6.0F, -4.0F, 5.0F, 7.0F, 8.0F),
                PartPose.offset(0.0F, -8.0F, 0.0F));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 25).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, new CubeDeformation(0.3F)),
                PartPose.offset(0.0F, 0.0F, 0.0F));
        body.addOrReplaceChild("tabard", CubeListBuilder.create()
                .texOffs(0, 41).addBox(-4.5F, 0.0F, -2.5F, 9.0F, 9.0F, 5.0F),
                PartPose.offset(0.0F, 11.0F, 0.0F));
        body.addOrReplaceChild("cape", CubeListBuilder.create()
                .texOffs(38, 0).addBox(-6.0F, 0.0F, 0.0F, 12.0F, 21.0F, 1.0F),
                PartPose.offset(0.0F, 0.0F, 2.6F));
        PartDefinition right_arm = root.addOrReplaceChild("right_arm", CubeListBuilder.create()
                .texOffs(24, 25).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F),
                PartPose.offset(-5.0F, 2.0F, 0.0F));
        right_arm.addOrReplaceChild("fire_arm", CubeListBuilder.create()
                .texOffs(10, 0).addBox(-3.5F, -8.0F, -3.5F, 7.0F, 15.0F, 7.0F),
                PartPose.offset(-1.0F, 4.0F, 0.0F));
        right_arm.addOrReplaceChild("claw", CubeListBuilder.create()
                .texOffs(56, 41).addBox(-2.5F, -2.0F, -2.5F, 5.0F, 5.0F, 5.0F),
                PartPose.offset(-1.0F, 9.0F, 0.0F));
        PartDefinition left_arm = root.addOrReplaceChild("left_arm", CubeListBuilder.create()
                .texOffs(40, 25).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F),
                PartPose.offset(5.0F, 2.0F, 0.0F));
        left_arm.addOrReplaceChild("pauldron", CubeListBuilder.create()
                .texOffs(28, 41).addBox(-3.0F, -1.0F, -3.5F, 7.0F, 5.0F, 7.0F)
                .texOffs(116, 41).addBox(1.5F, -5.0F, -1.0F, 2.0F, 4.0F, 2.0F),
                PartPose.offset(1.0F, -3.0F, 0.0F));
        left_arm.addOrReplaceChild("gauntlet", CubeListBuilder.create()
                .texOffs(76, 41).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 4.0F, 5.0F),
                PartPose.offset(1.0F, 6.0F, 0.0F));
        left_arm.addOrReplaceChild("sword", CubeListBuilder.create()
                .texOffs(114, 25).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 7.0F, 2.0F)
                .texOffs(26, 55).addBox(-1.5F, 7.0F, -1.5F, 3.0F, 2.0F, 3.0F)
                .texOffs(0, 55).addBox(-5.0F, -2.0F, -1.5F, 10.0F, 2.0F, 3.0F)
                .texOffs(0, 0).addBox(-2.0F, -26.0F, -0.5F, 4.0F, 24.0F, 1.0F)
                .texOffs(38, 55).addBox(-1.0F, -29.0F, -0.5F, 2.0F, 3.0F, 1.0F),
                PartPose.offset(1.0F, 9.0F, 0.0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create()
                .texOffs(56, 25).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F),
                PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create()
                .texOffs(72, 25).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, new CubeDeformation(0.15F)),
                PartPose.offset(1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(DarkLordRenderState state) {
        super.setupAnim(state); // resets every part
        float[] from = POSES[state.poseFrom], to = POSES[state.poseTo];
        float t = state.poseBlend * state.poseBlend * (3.0F - 2.0F * state.poseBlend), age = state.ageInTicks;
        float[] a = new float[from.length];
        for (int i = 0; i < a.length; i++) a[i] = from[i] + (to[i] - from[i]) * t;
        a[HEAD] += Mth.clamp(state.xRot, -50.0F, 50.0F) * Mth.DEG_TO_RAD;
        a[HEAD + 1] += Mth.clamp(state.yRot, -70.0F, 70.0F) * Mth.DEG_TO_RAD;
        float speed = Math.min(1.0F, state.walkAnimationSpeed), swing = Mth.cos(state.walkAnimationPos * 0.6662F) * speed;
        a[RIGHT_LEG] += swing * 0.9F * (1.0F - state.kneel);
        a[LEFT_LEG] -= swing * 0.9F * (1.0F - state.kneel);
        a[RIGHT_ARM] -= swing * 0.4F;
        float breath = Mth.sin(age * 0.067F) * 0.035F;
        a[RIGHT_ARM + 2] += breath;
        a[LEFT_ARM + 2] -= breath;
        set(this.head, a, HEAD);
        set(this.body, a, BODY);
        set(this.rightArm, a, RIGHT_ARM);
        set(this.leftArm, a, LEFT_ARM);
        set(this.rightLeg, a, RIGHT_LEG);
        set(this.leftLeg, a, LEFT_LEG);
        set(this.sword, a, SWORD);
        // shoulders follow a twisted body, hips follow a leaning body
        float twist = a[BODY + 1], lean = a[BODY], down = KNEEL * state.kneel;
        this.rightArm.x = -5.0F * Mth.cos(twist);
        this.rightArm.z = 5.0F * Mth.sin(twist);
        this.leftArm.x = 5.0F * Mth.cos(twist);
        this.leftArm.z = -5.0F * Mth.sin(twist);
        this.rightLeg.y = this.leftLeg.y = 12.0F * Mth.cos(lean) + down;
        this.rightLeg.z = this.leftLeg.z = 12.0F * Mth.sin(lean);
        this.head.y += down;
        this.body.y += down;
        this.rightArm.y = this.leftArm.y = 2.0F + down;
        this.flames.visible = this.fireArm.visible = !state.soldier;
        // the fire is never still, the cape blows behind him when he runs
        this.horn.zRot = -0.15F;
        this.cape.xRot = 0.14F + speed * 0.55F + Mth.sin(age * 0.09F) * 0.03F;
        this.tabard.xRot = -lean * 0.7F - speed * 0.12F;
        this.flames.yScale = 1.0F + 0.16F * Mth.sin(age * 0.55F) + 0.08F * Mth.sin(age * 1.31F);
        this.flames.xScale = 1.0F + 0.05F * Mth.sin(age * 0.83F + 1.0F);
        float arm = 1.0F + 0.07F * Mth.sin(age * 0.71F) + state.fire * 0.35F;
        this.fireArm.xScale = this.fireArm.zScale = arm;
        this.fireArm.yRot = 0.06F * Mth.sin(age * 0.47F);
    }

    private static void set(ModelPart part, float[] angles, int start) {
        part.xRot = angles[start];
        part.yRot = angles[start + 1];
        part.zRot = angles[start + 2];
    }
}
