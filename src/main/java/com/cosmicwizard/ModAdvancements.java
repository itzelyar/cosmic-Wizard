package com.cosmicwizard;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Gives the advancements from data/cosmicwizard/advancement that the game can't give by itself (trigger "impossible"). */
public final class ModAdvancements {
    /** You have beaten The Cosmic Wizard for real, not only the fake death. */
    public static final String KILL_THE_WIZARD = "kill_the_wizard";
    /** The name of the only criterion in these files. */
    private static final String DONE = "done";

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
