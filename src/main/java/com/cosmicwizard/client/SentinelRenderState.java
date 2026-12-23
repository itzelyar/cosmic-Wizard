package com.cosmicwizard.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** Everything the renderer needs to know about the Sentinel for one frame. */
public class SentinelRenderState extends LivingEntityRenderState {
    public int poseFrom, poseTo;
    public float poseBlend = 1.0F;
    /** True while it is still a statue: nothing moves. */
    public boolean frozen;
    /** 0 = stone, 1 = eyes, core and all cracks glow. */
    public float cracks;
    /** 0 = alive, 1 = falls apart. */
    public float dying;
    /** The one made of blocks has no core before its blocks are together. */
    public boolean showCore = true;
}
