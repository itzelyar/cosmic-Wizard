package com.cosmicwizard.client;

import com.cosmicwizard.entity.CosmicWizard;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * All poses of the Wizard and his statues. The body and the (hidden) armor on it use the same code, so they always move together.
 * He blends smoothly from the last pose to the new one.
 */
final class WizardPoses {
    private WizardPoses() {}

    /** Where each part starts in the rows below (x, y, z rotation in radians). */
    static final int HEAD = 0, BODY = 3, RIGHT_ARM = 6, LEFT_ARM = 9, RIGHT_LEG = 12, LEFT_LEG = 15, STAFF = 18, STAFF_UPPER = 21, SHIFT = 24;

    /** One row per CosmicWizard.POSE_... number. */
    private static final float[][] POSES = {
            {0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -0.45F, 0.0F, 0.12F, 0.05F, 0.0F, -0.1F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.5F, 0.0F, -0.1F, 0.5F, 0.0F, -0.1F, 0.0F, 0.0F, 0.0F}, // IDLE
            {-0.1F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -1.95F, -0.2F, 0.15F, -1.25F, 0.45F, -0.1F, 0.12F, 0.0F, 0.04F, -0.12F, 0.0F, -0.04F, 2.45F, 0.0F, 0.0F, 2.45F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F}, // ICE
            {0.0F, 0.0F, 0.0F, 0.08F, 0.25F, 0.0F, -1.55F, -0.05F, 0.0F, -0.5F, 0.2F, -0.35F, 0.35F, 0.0F, 0.05F, -0.3F, 0.0F, -0.05F, 2.95F, 0.0F, 0.0F, 2.95F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F}, // FIRE
            {-0.55F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -2.85F, 0.0F, 0.12F, -2.3F, -0.55F, 0.0F, 0.1F, 0.0F, 0.06F, -0.1F, 0.0F, -0.06F, 2.85F, 0.0F, -0.12F, 2.85F, 0.0F, -0.12F, 0.0F, 0.0F, 0.0F}, // SKY
            {0.2F, 0.0F, 0.0F, 0.15F, 0.0F, 0.0F, -1.0F, -0.35F, 0.0F, -1.0F, 0.45F, 0.0F, 0.2F, 0.0F, 0.08F, -0.2F, 0.0F, -0.08F, 1.0F, 0.2F, 0.0F, 1.0F, 0.2F, 0.0F, 0.0F, 0.0F, 0.0F}, // BURST
            {0.1F, 0.55F, 0.1F, 0.0F, 0.0F, 0.0F, 0.05F, 0.0F, 1.15F, 0.1F, 0.0F, -0.7F, 0.05F, 0.1F, 0.14F, -0.04F, -0.1F, -0.05F, 0.05F, 0.0F, -0.35F, 0.05F, 0.0F, -0.35F, 0.0F, 0.0F, 0.0F}, // LYING
            {-0.6F, 0.0F, 0.0F, -0.1F, 0.0F, 0.0F, 0.35F, 0.0F, 1.0F, 0.35F, 0.0F, -1.0F, 0.3F, 0.0F, 0.05F, 0.1F, 0.0F, -0.05F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F}, // RISING
            {0.0F, 0.0F, 0.0F, 0.06F, 0.0F, 0.0F, -0.3F, 0.0F, 0.4F, -0.3F, 0.0F, -0.4F, 0.3F, 0.0F, 0.0F, 0.15F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F}, // FLOAT
            {0.0F, 0.0F, 0.0F, 0.0F, 0.55F, 0.0F, 0.95F, 0.0F, 0.35F, -1.35F, 0.35F, 0.0F, 0.5F, 0.0F, 0.0F, 0.1F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F}, // PUNCH_READY
            {-0.2F, 0.0F, 0.0F, 0.4F, -0.4F, 0.0F, -1.75F, -0.15F, 0.0F, 0.75F, 0.0F, -0.45F, 0.8F, 0.0F, 0.0F, 0.6F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F}, // PUNCH
            {-0.15F, 0.0F, 0.0F, -0.05F, 0.0F, 0.0F, -2.05F, 0.8F, 0.0F, -2.05F, -0.8F, 0.0F, 0.3F, 0.0F, 0.0F, 0.15F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F}, // STARS
            {0.5F, 0.25F, 0.1F, 0.28F, 0.0F, 0.0F, -0.75F, 0.0F, 0.35F, -1.0F, 0.6F, 0.0F, -0.25F, 0.0F, 0.08F, 0.45F, 0.0F, -0.08F, 0.95F, 0.0F, -0.35F, 0.95F, 0.0F, -0.35F, 0.0F, 0.0F, 0.0F}, // STAGGER
            {-0.05F, 0.0F, 0.0F, 0.0F, -0.3F, 0.0F, 0.35F, 0.0F, 0.55F, -1.62F, 0.1F, 0.0F, 0.35F, 0.0F, 0.0F, 0.1F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F}, // GRAB
            {0.05F, 0.3F, 0.0F, 0.12F, 0.45F, 0.0F, 0.25F, 0.0F, 0.5F, -0.95F, 1.15F, 0.0F, 0.5F, 0.0F, 0.0F, 0.3F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F}, // SLAM
            {-0.55F, 0.0F, 0.0F, 0.62F, 0.0F, 0.0F, 0.95F, 0.0F, 0.3F, 0.95F, 0.0F, -0.3F, 0.9F, 0.0F, 0.0F, 0.8F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F}, // DASH
            {0.0F, 0.0F, 0.0F, 0.1F, -0.2F, 0.0F, -2.4F, -0.1F, 0.1F, -1.35F, 0.2F, 0.0F, 0.4F, 0.0F, 0.0F, 0.1F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F}, // THROW
            {0.5F, 0.0F, 0.0F, 0.4F, 0.0F, 0.0F, -1.75F, 0.1F, 0.12F, -0.75F, 0.15F, 0.1F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.75F, -0.1F, -0.12F, 1.75F, -0.1F, -0.12F, 0.0F, 0.0F, 0.0F}, // KNEELING
            {0.22F, 0.0F, 0.0F, 0.05F, 0.0F, 0.0F, -1.3F, -0.1F, 0.0F, -1.3F, 0.1F, 0.0F, 0.1F, 0.0F, 0.06F, -0.1F, 0.0F, -0.06F, 0.1F, -1.3F, 1.5708F, 0.1F, -1.3F, 1.5708F, 5.1036F, 0.9934F, 0.863F}, // STAFF_HOLD
            {-0.25F, 0.0F, 0.0F, -0.08F, 0.0F, 0.0F, -1.15F, 0.75F, 0.25F, -1.15F, -0.75F, -0.25F, 0.15F, 0.0F, 0.08F, -0.15F, 0.0F, -0.08F, 0.8654F, -0.7621F, 0.6448F, -0.7909F, -0.8408F, 2.6197F, 5.1766F, -0.4667F, -1.9108F}, // STAFF_SNAP
            {-0.1F, 0.0F, 0.0F, 0.12F, 0.45F, 0.0F, 0.75F, 0.0F, 0.4F, -1.45F, 0.35F, 0.0F, 0.4F, 0.0F, 0.0F, 0.1F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F}, // FISTS_READY
            {-0.15F, 0.0F, 0.0F, 0.32F, -0.55F, 0.0F, -1.7F, -0.1F, 0.0F, 0.6F, 0.0F, -0.4F, 0.6F, 0.0F, 0.0F, 0.3F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F}, // FIST_RIGHT
            {-0.15F, 0.0F, 0.0F, 0.32F, 0.55F, 0.0F, 0.6F, 0.0F, 0.4F, -1.7F, 0.1F, 0.0F, 0.3F, 0.0F, 0.0F, 0.6F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F}, // FIST_LEFT
            {-0.05F, 0.0F, 0.0F, 0.05F, -0.35F, 0.0F, -0.95F, -0.35F, 0.2F, -1.62F, 0.1F, 0.0F, 0.35F, 0.0F, 0.0F, 0.1F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F}, // STEAL
            {-0.05F, 0.0F, 0.0F, 0.05F, 0.55F, 0.0F, 0.75F, 0.0F, 0.3F, -1.25F, 0.35F, 0.0F, 0.4F, 0.0F, 0.0F, 0.1F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F}, // STAB_READY
            {-0.2F, 0.0F, 0.0F, 0.42F, -0.5F, 0.0F, -0.42F, -0.2F, 0.0F, 0.7F, 0.0F, -0.45F, 0.7F, 0.0F, 0.0F, 0.5F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F}, // STAB
            {-0.55F, 0.0F, 0.0F, -0.12F, 0.0F, 0.0F, -2.7F, 0.0F, -0.78F, -2.7F, 0.0F, 0.78F, 0.3F, 0.0F, 0.0F, 0.15F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F}, // LAST_STAND
            {0.12F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -0.72F, 0.12F, 0.1F, -0.95F, 0.75F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.72F, -0.08F, -0.13F, 0.72F, -0.08F, -0.13F, 0.0F, 0.0F, 0.0F}, // STATUE
            {-0.1F, 0.0F, 0.0F, -0.05F, 0.0F, 0.0F, -0.55F, 0.0F, 0.55F, 0.15F, 0.0F, -1.25F, 0.9F, 0.0F, 0.0F, 0.4F, 0.0F, 0.0F, 0.7F, 0.0F, -0.4F, 0.7F, 0.0F, -0.4F, 0.0F, 0.0F, 0.0F}, // HOP
            {0.25F, 0.0F, 0.0F, 0.45F, 0.0F, 0.0F, -0.95F, 0.0F, 0.35F, -0.95F, 0.0F, -0.35F, 0.4F, 0.0F, 0.0F, 0.2F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F}, // LIFT_LOW
            {-0.35F, 0.0F, 0.0F, -0.18F, 0.0F, 0.0F, -2.45F, 0.0F, -0.62F, -2.45F, 0.0F, 0.62F, 0.35F, 0.0F, 0.0F, 0.15F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F}, // LIFT_HIGH
    };

    /** The same numbers in the moment before the staff snaps. */
    private static final float[] STAFF_BENT = {0.3F, 0.0F, 0.0F, 0.14F, 0.0F, 0.0F, -1.08F, -0.1F, 0.0F, -1.08F, 0.1F, 0.0F, 0.15F, 0.0F, 0.08F, -0.15F, 0.0F, -0.08F, 0.8654F, -0.7621F, 0.6448F, -0.7909F, -0.8408F, 2.6197F, 5.1766F, -0.4667F, -1.9108F};
    /** After that the upper half stays in his left hand. */
    static final float[] HALF_ANGLES = {-0.8654F, -0.7621F, 2.4968F};
    static final float[] HALF_SHIFT = {-5.1766F, -0.4667F, -1.9108F};

    /** So far his body sinks down when he is on his knees (in blocks), and the angle of his legs then. */
    static final float KNEEL = 0.4375F;
    private static final float KNEEL_LEG = 1.3F;

    /** The arm that holds the golden shield. */
    private static final float[] SHIELD_ARM = {-1.4F, 0.3F, 0.0F};

    static float[] apply(HumanoidModel<?> model, WizardRenderState state) {
        float[] from = POSES[state.poseFrom], to = POSES[state.poseTo];
        float t = state.poseBlend * state.poseBlend * (3.0F - 2.0F * state.poseBlend);
        float[] a = new float[from.length];
        for (int i = 0; i < a.length; i++) a[i] = from[i] + (to[i] - from[i]) * t;

        if (state.phase == CosmicWizard.PHASE_CHANGING && state.poseTo == CosmicWizard.POSE_STAFF_HOLD) {
            // two seconds long he bends the staff, his arms tremble
            float bend = Mth.clamp((state.change - CosmicWizard.CHANGE_BENDS) / (CosmicWizard.CHANGE_STAFF_BREAKS - CosmicWizard.CHANGE_BENDS), 0.0F, 1.0F);
            float tremble = Mth.sin(state.ageInTicks * 3.3F) * 0.05F * bend;
            for (int i = 0; i < a.length; i++) a[i] += (STAFF_BENT[i] - a[i]) * bend * bend;
            a[RIGHT_ARM] += tremble;
            a[LEFT_ARM] += tremble;
        }

        boolean lying = state.poseTo == CosmicWizard.POSE_LYING;
        if (!lying && !state.frozen) {
            // looks at you, breathes, walks
            a[HEAD] += Mth.clamp(state.xRot, -50.0F, 50.0F) * Mth.DEG_TO_RAD;
            a[HEAD + 1] += Mth.clamp(state.yRot, -70.0F, 70.0F) * Mth.DEG_TO_RAD;
            float breath = Mth.sin(state.ageInTicks * 0.067F) * 0.035F;
            a[RIGHT_ARM + 2] += breath + 0.02F;
            a[LEFT_ARM + 2] -= breath + 0.02F;
            float swing = Mth.cos(state.walkAnimationPos * 0.6662F) * Math.min(1.0F, state.walkAnimationSpeed);
            a[RIGHT_LEG] += swing * 0.8F;
            a[LEFT_LEG] -= swing * 0.8F;
            a[LEFT_ARM] += swing * 0.5F * (1.0F - state.shieldSize);
        }
        a[RIGHT_LEG] *= 0.5F; // the robe leaves no room for big steps
        a[LEFT_LEG] *= 0.5F;
        // the left hand holds the shield
        float hold = state.shieldSize * (state.poseTo == CosmicWizard.POSE_IDLE ? 1.0F : 0.6F);
        for (int i = 0; i < 3; i++) a[LEFT_ARM + i] += (SHIELD_ARM[i] - a[LEFT_ARM + i]) * hold;

        set(model.head, a, HEAD);
        set(model.body, a, BODY);
        set(model.rightArm, a, RIGHT_ARM);
        set(model.leftArm, a, LEFT_ARM);
        set(model.rightLeg, a, RIGHT_LEG);
        set(model.leftLeg, a, LEFT_LEG);

        // shoulders follow a twisted body, hips follow a leaning body
        float twist = a[BODY + 1], lean = a[BODY];
        model.rightArm.x = -5.0F * Mth.cos(twist);
        model.rightArm.z = 5.0F * Mth.sin(twist);
        model.leftArm.x = 5.0F * Mth.cos(twist);
        model.leftArm.z = -5.0F * Mth.sin(twist);
        model.rightLeg.y = model.leftLeg.y = 12.0F * Mth.cos(lean);
        model.rightLeg.z = model.leftLeg.z = 12.0F * Mth.sin(lean);
        if (state.kneel > 0.0F) { // his legs lie on the ground behind him, below the cape
            for (ModelPart leg : new ModelPart[] {model.rightLeg, model.leftLeg}) {
                leg.xRot += (KNEEL_LEG - leg.xRot) * state.kneel;
                leg.yRot += ((leg == model.rightLeg ? 0.1F : -0.1F) - leg.yRot) * state.kneel;
                leg.zRot *= 1.0F - state.kneel;
                leg.yScale = 1.0F - 0.15F * state.kneel;
                leg.zScale = 1.0F - 0.4F * state.kneel;
            }
        }
        return a;
    }

    private static void set(ModelPart part, float[] angles, int start) {
        part.xRot = angles[start];
        part.yRot = angles[start + 1];
        part.zRot = angles[start + 2];
    }
}
