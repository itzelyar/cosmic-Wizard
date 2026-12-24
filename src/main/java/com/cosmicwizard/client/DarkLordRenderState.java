package com.cosmicwizard.client;

import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

/** Everything the renderer needs to know about the Dark Lord for one frame. */
public class DarkLordRenderState extends HumanoidRenderState {
    public int poseFrom, poseTo;
    public float poseBlend = 1.0F;
    /** 0 = he stands, 1 = he is on his knee. */
    public float kneel;
    /** 1 = his fire arm burns brighter because he is about to use it. */
    public float fire;
    /** A soldier of his army: no fire. */
    public boolean soldier;
}
