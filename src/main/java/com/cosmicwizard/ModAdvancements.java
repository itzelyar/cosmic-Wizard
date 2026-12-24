package com.cosmicwizard;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;

/** Gives the advancements from data/cosmicwizard/advancement that the game can't give by itself (trigger "impossible"). */
public final class ModAdvancements {
    /** "Big Mansion?": you have entered the Wizard's mansion. */
    public static final String BIG_MANSION = "big_mansion";
    /** "Strange World": you have beaten his very last form, The Cosmic Soul Wizard. The advancement only says "Kill the Wizard". */
    public static final String KILL_THE_WIZARD = "kill_the_wizard";
    /** "Maybe You Need Some Help": the King Wizard has thrown you out of his castle. */
    public static final String NEED_HELP = "need_help";
    /** "Universal": you have beaten The Universal King Wizard. */
    public static final String UNIVERSAL = "universal";
    /** The name of the only criterion in the files. It was "done" in 1.8.0, where the Cosmic Wizard was enough. */
    private static final String DONE = "beaten";

    private static final ResourceKey<Structure> MANSION = ResourceKey.create(Registries.STRUCTURE, CosmicWizardMod.id("wizard_mansion"));

    private ModAdvancements() {}

    /** To everybody who was there, no matter who landed the last hit (it can be one of your stone Wizards). */
    public static void giveToAllNear(ServerLevel level, Vec3 place, double range, String name) {
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator() && player.position().distanceTo(place) <= range) give(level, player, name);
        }
    }

    public static void giveTo(ServerPlayer player, String name) {
        if (player.level() instanceof ServerLevel level) give(level, player, name);
    }

    private static void give(ServerLevel level, ServerPlayer player, String name) {
        AdvancementHolder advancement = level.getServer().getAdvancements().get(CosmicWizardMod.id(name));
        if (advancement != null) player.getAdvancements().award(advancement, DONE); // null: a datapack has removed it
    }

    /** Looks once a second if somebody has just walked into a mansion. */
    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        if (event.player().tickCount % 20 != 0 || !(event.player() instanceof ServerPlayer player) || player.isSpectator()) return;
        if (player.level() instanceof ServerLevel level && isInMansion(level, player.blockPosition())) give(level, player, BIG_MANSION);
    }

    private static boolean isInMansion(ServerLevel level, BlockPos pos) {
        if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) <= pos.getY() + 1) return false; // no roof: he only stands next to it
        var registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        for (Structure structure : level.structureManager().getAllStructuresAt(pos).keySet()) {
            if (!registry.wrapAsHolder(structure).is(MANSION)) continue;
            StructureStart start = level.structureManager().getStructureAt(pos, structure);
            if (start != null && start.isValid()) return true;
        }
        return false;
    }
}
