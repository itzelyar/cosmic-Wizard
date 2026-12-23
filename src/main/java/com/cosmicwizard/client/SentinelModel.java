package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/**
 * The Sentinel: a stone giant with a glowing core, golden lines and huge fists. It is drawn twice as big as a normal
 * model, so one pixel of its texture is as big as one pixel of a block.
 * The boxes, the poses and all textures come from the same generator.
 */
public class SentinelModel extends EntityModel<SentinelRenderState> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(CosmicWizardMod.id("sentinel"), "main");

    /** Where each part starts in the rows below (x, y, z rotation in radians). DROP = how far it goes down on its knees. */
    private static final int HEAD = 0, BODY = 3, RIGHT_ARM = 6, RIGHT_FORE = 9, LEFT_ARM = 12, LEFT_FORE = 15, DROP = 18;

    /** One row per Sentinel.POSE_... number. */
    private static final float[][] POSES = {
            {0.4F, 0.0F, 0.0F, 0.02F, 0.0F, 0.0F, -0.05F, 0.0F, 0.07F, -0.14F, 0.0F, -0.05F, -0.05F, 0.0F, -0.07F, -0.14F, 0.0F, 0.05F, 0.0F}, // STATUE
            {0.05F, 0.0F, 0.0F, 0.1F, 0.0F, 0.0F, -0.1F, 0.0F, 0.16F, -0.45F, 0.0F, -0.1F, -0.1F, 0.0F, -0.16F, -0.45F, 0.0F, 0.1F, 1.5F}, // STAND
            {-0.55F, 0.0F, 0.0F, -0.22F, 0.0F, 0.0F, -0.55F, 0.35F, 0.95F, -1.05F, 0.0F, 0.0F, -0.55F, -0.35F, -0.95F, -1.05F, 0.0F, -0.0F, 1.0F}, // ROAR
            {-0.35F, 0.0F, 0.0F, -0.28F, 0.0F, 0.0F, -2.75F, 0.1F, 0.22F, -0.45F, 0.0F, -0.3F, -2.75F, -0.1F, -0.22F, -0.45F, 0.0F, 0.3F, 0.5F}, // SLAM_UP
            {-0.4F, 0.0F, 0.0F, 0.72F, 0.0F, 0.0F, -1.02F, -0.06F, 0.0F, -0.12F, 0.0F, 0.0F, -1.02F, 0.06F, -0.0F, -0.12F, 0.0F, -0.0F, 5.0F}, // SLAM_DOWN
            {0.0F, 0.3F, 0.0F, -0.12F, 0.42F, 0.0F, -2.7F, 0.0F, 0.3F, -0.6F, 0.0F, -0.1F, -0.75F, 0.0F, -0.3F, -0.7F, 0.0F, 0.2F, 1.0F}, // FIST_UP_R
            {-0.35F, -0.25F, 0.0F, 0.68F, -0.35F, 0.0F, -1.05F, -0.15F, 0.0F, -0.1F, 0.0F, 0.0F, 0.35F, 0.0F, -0.45F, -0.5F, 0.0F, 0.0F, 4.5F}, // FIST_DOWN_R
            {0.0F, -0.3F, 0.0F, -0.12F, -0.42F, 0.0F, -0.75F, 0.0F, 0.3F, -0.7F, 0.0F, -0.2F, -2.7F, 0.0F, -0.3F, -0.6F, 0.0F, 0.1F, 1.0F}, // FIST_UP_L
            {-0.35F, 0.25F, 0.0F, 0.68F, 0.35F, 0.0F, 0.35F, 0.0F, 0.45F, -0.5F, 0.0F, 0.0F, -1.05F, 0.15F, 0.0F, -0.1F, 0.0F, 0.0F, 4.5F}, // FIST_DOWN_L
            {-0.25F, 0.0F, 0.0F, 0.42F, 0.0F, 0.0F, 0.55F, 0.0F, 0.35F, -0.55F, 0.0F, 0.0F, 0.55F, 0.0F, -0.35F, -0.55F, 0.0F, 0.0F, 6.5F}, // CROUCH
            {-0.25F, 0.0F, 0.0F, -0.1F, 0.0F, 0.0F, -2.75F, 0.1F, 0.25F, -0.5F, 0.0F, -0.35F, -2.75F, -0.1F, -0.25F, -0.5F, 0.0F, 0.35F, 2.5F}, // LEAP
            {0.7F, 0.0F, 0.0F, 0.55F, 0.0F, 0.0F, -0.55F, 0.0F, 0.12F, -0.15F, 0.0F, 0.0F, -0.55F, 0.0F, -0.12F, -0.15F, 0.0F, 0.0F, 8.5F}, // DYING
    };

    /**
     * The body of a Sentinel made of blocks, one row per block: which limb it belongs to, its box (x, y, z, width, height,
     * depth, 16 = one block), which of the picked blocks it is (GroundSentinel.CHEST...), and how high it is above the ground.
     */
    static final float[][] BLOCKS = {
            {0.0F, -10.0F, -20.0F, -6.0F, 10.0F, 14.0F, 12.0F, 0.0F, 29.4F},
            {0.0F, 0.0F, -20.0F, -6.0F, 10.0F, 14.0F, 12.0F, 0.0F, 29.4F},
            {0.0F, -7.0F, -6.0F, -4.0F, 14.0F, 9.0F, 8.0F, 1.0F, 18.0F},
            {1.0F, -4.0F, -8.0F, -5.0F, 8.0F, 9.0F, 8.0F, 2.0F, 38.4F},
            {2.0F, -8.0F, -6.0F, -6.0F, 10.0F, 8.0F, 12.0F, 3.0F, 34.9F},
            {2.0F, -6.0F, 2.0F, -4.0F, 7.0F, 11.0F, 8.0F, 3.0F, 25.4F},
            {3.0F, -5.0F, 0.0F, -5.0F, 10.0F, 8.0F, 10.0F, 3.0F, 16.4F},
            {3.0F, -6.0F, 8.0F, -6.0F, 12.0F, 10.0F, 12.0F, 4.0F, 8.3F},
            {4.0F, -2.0F, -6.0F, -6.0F, 10.0F, 8.0F, 12.0F, 3.0F, 34.9F},
            {4.0F, -1.0F, 2.0F, -4.0F, 7.0F, 11.0F, 8.0F, 3.0F, 25.4F},
            {5.0F, -5.0F, 0.0F, -5.0F, 10.0F, 8.0F, 10.0F, 3.0F, 16.4F},
            {5.0F, -6.0F, 8.0F, -6.0F, 12.0F, 10.0F, 12.0F, 4.0F, 8.3F},
            {6.0F, -4.0F, -1.0F, -4.0F, 8.0F, 11.0F, 8.0F, 5.0F, 12.8F},
            {7.0F, -5.0F, 0.0F, -5.0F, 10.0F, 9.0F, 11.0F, 5.0F, 4.5F},
            {8.0F, -4.0F, -1.0F, -4.0F, 8.0F, 11.0F, 8.0F, 5.0F, 12.8F},
            {9.0F, -5.0F, 0.0F, -5.0F, 10.0F, 9.0F, 11.0F, 5.0F, 4.5F},
    };

    private final ModelPart body, head, core, tab, rightArm, rightFore, leftArm, leftFore, rightLeg, rightShin, leftLeg, leftShin;
    /** The way through the parts to every limb in the list above. */
    final ModelPart[][] limbs;

    public SentinelModel(ModelPart root) {
        super(root);
        this.body = root.getChild("body");
        this.head = this.body.getChild("head");
        this.core = this.body.getChild("core");
        this.tab = this.body.getChild("tab");
        this.rightArm = this.body.getChild("right_arm");
        this.rightFore = this.rightArm.getChild("right_fore");
        this.leftArm = this.body.getChild("left_arm");
        this.leftFore = this.leftArm.getChild("left_fore");
        this.rightLeg = root.getChild("right_leg");
        this.rightShin = this.rightLeg.getChild("right_shin");
        this.leftLeg = root.getChild("left_leg");
        this.leftShin = this.leftLeg.getChild("left_shin");
        this.limbs = new ModelPart[][] {{this.body}, {this.body, this.head}, {this.body, this.rightArm}, {this.body, this.rightArm, this.rightFore}, {this.body, this.leftArm}, {this.body, this.leftArm, this.leftFore}, {this.rightLeg}, {this.rightLeg, this.rightShin}, {this.leftLeg}, {this.leftLeg, this.leftShin}};
    }

    /** For the one made of blocks: it moves like the real one, but only the glowing core is drawn. The renderer adds the blocks. */
    static SentinelModel onlyCore(ModelPart root) {
        SentinelModel model = new SentinelModel(root);
        for (ModelPart[] limb : model.limbs) limb[limb.length - 1].skipDraw = true;
        model.tab.visible = false;
        model.body.getChild("back").visible = false;
        return model;
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-10.0F, -20.0F, -6.0F, 20.0F, 14.0F, 12.0F)
                .texOffs(70, 46).addBox(-7.0F, -6.0F, -4.0F, 14.0F, 9.0F, 8.0F),
                PartPose.offset(0.0F, 6.0F, 0.0F));
        body.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(98, 65).addBox(-3.0F, -3.0F, -1.0F, 6.0F, 6.0F, 2.0F),
                PartPose.offset(0.0F, -13.0F, -6.0F));
        body.addOrReplaceChild("tab", CubeListBuilder.create()
                .texOffs(50, 65).addBox(-4.0F, 0.0F, -1.0F, 8.0F, 11.0F, 1.0F),
                PartPose.offset(0.0F, 2.0F, -4.0F));
        body.addOrReplaceChild("back", CubeListBuilder.create()
                .texOffs(112, 0).addBox(-1.5F, -9.0F, -1.0F, 3.0F, 11.0F, 3.0F)
                .texOffs(118, 26).addBox(-7.0F, -5.0F, -1.0F, 2.0F, 8.0F, 2.0F)
                .texOffs(114, 46).addBox(5.0F, -5.0F, -1.0F, 2.0F, 8.0F, 2.0F),
                PartPose.offset(0.0F, -16.0F, 6.0F));
        body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 65).addBox(-4.0F, -8.0F, -5.0F, 8.0F, 9.0F, 8.0F)
                .texOffs(68, 65).addBox(-5.0F, -9.0F, -6.0F, 10.0F, 3.0F, 5.0F)
                .texOffs(32, 65).addBox(-1.0F, -14.0F, -5.0F, 2.0F, 6.0F, 7.0F)
                .texOffs(0, 82).addBox(-3.0F, -1.0F, -6.0F, 6.0F, 3.0F, 2.0F),
                PartPose.offset(0.0F, -19.0F, -3.0F));
        PartDefinition right_arm = body.addOrReplaceChild("right_arm", CubeListBuilder.create()
                .texOffs(0, 26).addBox(-8.0F, -6.0F, -6.0F, 10.0F, 8.0F, 12.0F)
                .texOffs(0, 46).addBox(-6.0F, 2.0F, -4.0F, 7.0F, 11.0F, 8.0F),
                PartPose.offset(-12.0F, -16.0F, 0.0F));
        right_arm.addOrReplaceChild("right_fore", CubeListBuilder.create()
                .texOffs(30, 46).addBox(-5.0F, 0.0F, -5.0F, 10.0F, 8.0F, 10.0F)
                .texOffs(64, 0).addBox(-6.0F, 8.0F, -6.0F, 12.0F, 10.0F, 12.0F),
                PartPose.offset(-2.5F, 13.0F, 0.0F));
        PartDefinition left_arm = body.addOrReplaceChild("left_arm", CubeListBuilder.create().mirror()
                .texOffs(0, 26).addBox(-2.0F, -6.0F, -6.0F, 10.0F, 8.0F, 12.0F)
                .texOffs(0, 46).addBox(-1.0F, 2.0F, -4.0F, 7.0F, 11.0F, 8.0F),
                PartPose.offset(12.0F, -16.0F, 0.0F));
        left_arm.addOrReplaceChild("left_fore", CubeListBuilder.create().mirror()
                .texOffs(30, 46).addBox(-5.0F, 0.0F, -5.0F, 10.0F, 8.0F, 10.0F)
                .texOffs(64, 0).addBox(-6.0F, 8.0F, -6.0F, 12.0F, 10.0F, 12.0F),
                PartPose.offset(2.5F, 13.0F, 0.0F));
        PartDefinition right_leg = root.addOrReplaceChild("right_leg", CubeListBuilder.create()
                .texOffs(86, 26).addBox(-4.0F, -1.0F, -4.0F, 8.0F, 11.0F, 8.0F),
                PartPose.offset(-5.0F, 6.0F, 0.0F));
        right_leg.addOrReplaceChild("right_shin", CubeListBuilder.create()
                .texOffs(44, 26).addBox(-5.0F, 0.0F, -5.0F, 10.0F, 9.0F, 11.0F),
                PartPose.offset(0.0F, 9.0F, 0.0F));
        PartDefinition left_leg = root.addOrReplaceChild("left_leg", CubeListBuilder.create().mirror()
                .texOffs(86, 26).addBox(-4.0F, -1.0F, -4.0F, 8.0F, 11.0F, 8.0F),
                PartPose.offset(5.0F, 6.0F, 0.0F));
        left_leg.addOrReplaceChild("left_shin", CubeListBuilder.create().mirror()
                .texOffs(44, 26).addBox(-5.0F, 0.0F, -5.0F, 10.0F, 9.0F, 11.0F),
                PartPose.offset(0.0F, 9.0F, 0.0F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(SentinelRenderState state) {
        super.setupAnim(state); // resets every part
        float[] from = POSES[state.poseFrom], to = POSES[state.poseTo];
        float t = state.poseBlend * state.poseBlend * (3.0F - 2.0F * state.poseBlend);
        float[] a = new float[from.length];
        for (int i = 0; i < a.length; i++) a[i] = from[i] + (to[i] - from[i]) * t;

        this.core.visible = state.showCore;
        float swing = 0.0F;
        if (!state.frozen) {
            float age = state.ageInTicks;
            float walk = Math.min(1.0F, state.walkAnimationSpeed * 1.6F);
            swing = Mth.cos(state.walkAnimationPos * 0.42F) * walk;
            // looks at you, breathes, and its whole body rocks when it walks
            a[HEAD] += Mth.clamp(state.xRot, -25.0F, 25.0F) * Mth.DEG_TO_RAD;
            a[HEAD + 1] += Mth.clamp(state.yRot, -35.0F, 35.0F) * Mth.DEG_TO_RAD;
            float breath = Mth.sin(age * 0.05F);
            a[BODY] += breath * 0.015F;
            a[BODY + 2] += Mth.sin(state.walkAnimationPos * 0.42F) * walk * 0.06F;
            a[RIGHT_ARM + 2] += breath * 0.025F;
            a[LEFT_ARM + 2] -= breath * 0.025F;
            a[RIGHT_ARM] -= swing * 0.35F;
            a[LEFT_ARM] += swing * 0.35F;
            a[DROP] += (1.0F - Math.abs(swing)) * walk * 0.8F;
            float pulse = 1.0F + 0.06F * Mth.sin(age * 0.22F);
            this.core.xScale = pulse;
            this.core.yScale = pulse;
        }
        set(this.head, a, HEAD);
        set(this.body, a, BODY);
        set(this.rightArm, a, RIGHT_ARM);
        set(this.rightFore, a, RIGHT_FORE);
        set(this.leftArm, a, LEFT_ARM);
        set(this.leftFore, a, LEFT_FORE);

        // the knees bend so far that the feet stay on the ground
        float drop = Mth.clamp(a[DROP], 0.0F, 8.9F);
        float knee = (float) Math.acos(1.0F - drop / 9.0F);
        this.body.y += drop;
        this.rightLeg.y += drop;
        this.leftLeg.y += drop;
        this.rightLeg.xRot = -knee + swing * 0.5F;
        this.leftLeg.xRot = -knee - swing * 0.5F;
        this.rightLeg.yRot = 0.12F * (1.0F + knee);
        this.leftLeg.yRot = -this.rightLeg.yRot;
        this.rightShin.xRot = knee + Math.max(0.0F, -swing) * 0.35F;
        this.leftShin.xRot = knee + Math.max(0.0F, swing) * 0.35F;
        // the cloth in front hangs straight down
        this.tab.xRot = Math.min(0.0F, -this.body.xRot) - knee * 0.35F;
    }

    private static void set(ModelPart part, float[] angles, int start) {
        part.xRot = angles[start];
        part.yRot = angles[start + 1];
        part.zRot = angles[start + 2];
    }
}
