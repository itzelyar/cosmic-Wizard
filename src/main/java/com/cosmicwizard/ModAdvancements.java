package com.cosmicwizard;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Gives the advancements from data/cosmicwizard/advancement that the game can't give by itself (trigger "impossible"). */
public final class ModAdvancements {
    /** "Strange World": you have beaten his very last form, The Cosmic Soul Wizard. The advancement only says "Kill the Wizard". */
    public static final String KILL_THE_WIZARD = "kill_the_wizard";
    /** The name of the only criterion in the file. It was "done" in 1.8.0, where the Cosmic Wizard was enough. */
    private static final String DONE = "beaten";

    private ModAdvancements() {}

    /** To everybody who was there, no matter who landed the last hit (it can be one of your stone Wizards). */
    public static void giveToAllNear(ServerLevel level, Vec3 place, double range, String name) {
        AdvancementHolder advancement = level.getServer().getAdvancements().get(CosmicWizardMod.id(name));
        if (advancement == null) return; // a datapack has removed it
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator() && player.position().distanceTo(place) <= range) player.getAdvancements().award(advancement, DONE);
        }
    }
}
