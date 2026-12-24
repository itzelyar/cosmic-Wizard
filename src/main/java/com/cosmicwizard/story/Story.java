package com.cosmicwizard.story;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModAdvancements;
import com.cosmicwizard.ModSounds;
import com.cosmicwizard.entity.DarkLord;
import com.cosmicwizard.entity.KingWizard;
import com.cosmicwizard.entity.LostArmor;
import com.cosmicwizard.entity.StarPortal;
import com.cosmicwizard.portal.PortalTravel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * How far every player is in the story. It is saved with the player and survives his death.
 *
 *  NEW         has never beaten all of a Wizard's forms
 *  CHALLENGED  the King Wizard was here and wants him to beat 4 more Wizards. After the last one he is pulled into the
 *              King's castle, loses, and gets thrown out
 *  BEATEN      needs the help of the Dark Lord (compass from piglins, castle in the Nether)
 *  ALLIED      the Dark Lord helps him, they go to the King's castle together
 *  MET         the King and the Dark Lord have met again. The last fight, see {@link FinalFight}
 *  WON         the King Wizard is dead
 */
public final class Story {
    private Story() {}

    public static final int NEW = 0, CHALLENGED = 1, BEATEN = 2, ALLIED = 3, MET = 4, WON = 5;

    private static final String SAVED = "PlayerPersisted", MINE = "CosmicWizardStory";
    /** The star below you is open for so long before you fall. */
    private static final int FALL_AFTER = 45;

    // not saved: things that only last a few seconds. The numbers are server ticks
    private static final Map<UUID, Integer> PULL_AT = new HashMap<>();
    private static final Map<UUID, Integer> FALLING = new HashMap<>();
    private static final Map<UUID, Integer> SOFT_LANDING = new HashMap<>();
    private static final Map<UUID, Integer> CANT_DIE = new HashMap<>();
    private static final Set<UUID> BEATEN_NOW = new HashSet<>();

    // ------------------------------------------------------------------ what is saved

    private static CompoundTag data(ServerPlayer player) {
        return player.getPersistentData().getCompoundOrEmpty(SAVED).getCompoundOrEmpty(MINE);
    }

    private static void save(ServerPlayer player, CompoundTag mine) {
        CompoundTag saved = player.getPersistentData().getCompoundOrEmpty(SAVED).copy();
        saved.put(MINE, mine);
        player.getPersistentData().put(SAVED, saved);
    }

    private static int number(ServerPlayer player, String key) { return data(player).getIntOr(key, 0); }

    private static void set(ServerPlayer player, String key, int value) {
        CompoundTag mine = data(player).copy();
        mine.putInt(key, value);
        save(player, mine);
    }

    public static int stage(ServerPlayer player) { return number(player, "Stage"); }

    public static void setStage(ServerPlayer player, int stage) { set(player, "Stage", stage); }

    public static int wayLine(ServerPlayer player) { return number(player, "WayLine"); }

    public static void setWayLine(ServerPlayer player, int line) { set(player, "WayLine", line); }

    /** How far he is in the last fight: 1 the Sentinel King is dead, 2 The Universal King Wizard, 3 the six Wizards are dead, 4 the Dark Lord is dead. */
    public static int finalStep(ServerPlayer player) { return number(player, "FinalStep"); }

    /** The Dark Lord has given his life in the last fight. */
    public static boolean isLordDead(ServerPlayer player) { return stage(player) >= MET && finalStep(player) >= 4; }

    /** He has already heard what the King says at the beginning of the last fight. */
    static boolean hasHeard(ServerPlayer player) { return number(player, "FinalHeard") > 0; }

    static void setHeard(ServerPlayer player) { set(player, "FinalHeard", 1); }

    public static void setFinalStep(ServerPlayer player, int step) { set(player, "FinalStep", step); }

    /** Remembers where he is now: later he comes back to this place. */
    public static void rememberHome(ServerPlayer player) {
        if (KingRealm.isHere(player.level())) return;
        CompoundTag mine = data(player).copy();
        mine.putString("HomeDimension", player.level().dimension().identifier().toString());
        mine.putDouble("HomeX", player.getX());
        mine.putDouble("HomeY", player.getY());
        mine.putDouble("HomeZ", player.getZ());
        save(player, mine);
    }

    /** The place he came from. If it is unknown: the middle of the Overworld. */
    public static PortalTravel.Destination home(ServerPlayer player) {
        CompoundTag mine = data(player);
        MinecraftServer server = player.level().getServer();
        ServerLevel level = PortalTravel.dimension(server, mine.getStringOr("HomeDimension", ""));
        if (level != null && !KingRealm.isHere(level)) {
            return new PortalTravel.Destination(level, new Vec3(mine.getDoubleOr("HomeX", 0.5), mine.getDoubleOr("HomeY", 100.0), mine.getDoubleOr("HomeZ", 0.5)));
        }
        ServerLevel overworld = server.getLevel(Level.OVERWORLD);
        PortalTravel.Destination safe = PortalTravel.land(new PortalTravel.Plan(overworld, 0, 0, 70));
        return safe != null ? safe : new PortalTravel.Destination(overworld, new Vec3(0.5, 100.0, 0.5));
    }

    /** For testing: everything starts again. */
    public static void reset(ServerPlayer player) {
        save(player, new CompoundTag());
        PULL_AT.remove(player.getUUID());
        FALLING.remove(player.getUUID());
    }

    public static void skipTheWizards(ServerPlayer player) {
        set(player, "Stage", CHALLENGED);
        set(player, "Fought", 0);
        set(player, "Wizards", Config.KING_WIZARDS.get());
    }

    // ------------------------------------------------------------------ after a fight

    /** The Cosmic Soul Wizard and all of his stone Wizards are dead. */
    public static void onWizardBeaten(ServerLevel level, Vec3 place) {
        ServerPlayer visited = null;
        int now = level.getServer().getTickCount();
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || player.position().distanceTo(place) > 96.0) continue;
            int stage = stage(player);
            if (stage == NEW) {
                set(player, "Wizards", 0);
                setStage(player, CHALLENGED);
                if (visited == null || player.position().distanceTo(place) < visited.position().distanceTo(place)) visited = player;
            } else if (stage == CHALLENGED) {
                set(player, "Wizards", number(player, "Wizards") + 1);
                // the last one: he has some time to pick up his things. Otherwise only the message comes a bit later
                PULL_AT.put(player.getUUID(), now + (isReady(player) ? Math.max(60, Config.REALM_TIME.get() * 20) : 100));
                if (isReady(player)) KingRealm.startBuilding(level.getServer());
            }
        }
        if (visited != null) KingWizard.visit(level, visited);
    }

    private static boolean isReady(ServerPlayer player) {
        return stage(player) == CHALLENGED && number(player, "Wizards") >= Config.KING_WIZARDS.get();
    }

    // ------------------------------------------------------------------ every tick

    public static void onServerTick(TickEvent.ServerTickEvent.Post event) {
        KingRealm.tick(event.server());
        FinalFight.tick(event.server());
    }

    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        if (!(event.player() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level) || player.isSpectator()) return;
        UUID id = player.getUUID();
        int now = level.getServer().getTickCount();
        LostArmor.tick(player);
        if (BEATEN_NOW.remove(id)) {
            if (KingRealm.isHere(level) && player.isAlive()) beatenByTheKing(player);
            return;
        }
        if (SOFT_LANDING.containsKey(id)) {
            player.resetFallDistance();
            if (now > SOFT_LANDING.get(id) || player.onGround() && now > SOFT_LANDING.get(id) - 390) SOFT_LANDING.remove(id);
        }
        if (KingRealm.isHere(level)) {
            tickInRealm(level, player, now);
            return;
        }
        if (FALLING.containsKey(id)) {
            tickFalling(level, player, now - FALLING.get(id));
            return;
        }
        if (player.tickCount % 10 != 0 || !player.isAlive()) return;
        if (stage(player) != CHALLENGED) return;
        if (number(player, "Fought") > 0) { // he was with the King and got away (died there, or an admin moved him): he has lost too
            lose(player);
            return;
        }
        Integer at = PULL_AT.get(id);
        if (at != null && at - now > 20000) PULL_AT.remove(id); // left over from another world
        if (at != null && now >= at) {
            PULL_AT.remove(id);
            if (!isReady(player)) {
                player.sendOverlayMessage(Component.translatable("story.cosmicwizard.progress", number(player, "Wizards"), Config.KING_WIZARDS.get()));
                if (number(player, "Wizards") + 1 >= Config.KING_WIZARDS.get()) KingRealm.startBuilding(level.getServer());
                return;
            }
        }
        if (!isReady(player) || PULL_AT.containsKey(id) || player.tickCount < 100) return;
        pullDown(level, player, now);
    }

    // ------------------------------------------------------------------ the portal below you

    private static void pullDown(ServerLevel level, ServerPlayer player, int now) {
        if (KingRealm.get(level.getServer()) == null) { // a datapack has removed it
            CosmicWizardMod.LOGGER.warn("The dimension {} doesn't exist", KingRealm.KEY);
            lose(player);
            return;
        }
        rememberHome(player);
        FALLING.put(player.getUUID(), now);
        StarPortal.openOnTheGround(level, player.position().add(0.0, 0.05, 0.0), 1.5F, FALL_AFTER + 25);
        player.sendOverlayMessage(Component.translatable("story.cosmicwizard.summoned"));
        KingRealm.startBuilding(level.getServer());
    }

    private static void tickFalling(ServerLevel level, ServerPlayer player, int time) {
        if (!player.isAlive() || time < 0 || time > 400) {
            FALLING.remove(player.getUUID());
            return;
        }
        player.setDeltaMovement(new Vec3(0.0, -0.08, 0.0)); // you can't get away
        player.hurtMarked = true;
        if (time < FALL_AFTER) return;
        FALLING.remove(player.getUUID());
        ServerLevel realm = KingRealm.get(level.getServer());
        KingRealm.finish(realm);
        set(player, "Fought", 1);
        ModSounds.play(level, player.position(), ModSounds.PORTAL_TRAVEL, 1.2F, 0.7F);
        StarPortal.openOnTheGround(realm, KingRealm.SKY.add(0.0, 2.5, 0.0), 1.5F, 60);
        player.stopRiding();
        player.teleport(new TeleportTransition(realm, KingRealm.SKY, Vec3.ZERO, 180.0F, 50.0F, TeleportTransition.PLACE_PORTAL_TICKET));
        landSoftly(player);
        ModSounds.play(realm, KingRealm.SKY, ModSounds.PORTAL_TRAVEL, 1.2F, 0.7F);
    }

    /** No fall damage until he stands on the ground again. */
    public static void landSoftly(ServerPlayer player) {
        player.resetFallDistance();
        SOFT_LANDING.put(player.getUUID(), player.level().getServer().getTickCount() + 400);
    }

    // ------------------------------------------------------------------ in the empire

    private static void tickInRealm(ServerLevel realm, ServerPlayer player, int now) {
        if (!player.isAlive()) return;
        if (player.getY() < KingRealm.FLOOR - 45) { // fell off the road or the island
            Vec3 back = KingRealm.isInArena(player.position()) ? KingRealm.ARENA_START : stage(player) == CHALLENGED || player.getZ() < 0.0 ? KingRealm.COURT : KingRealm.ROAD_START;
            player.teleport(new TeleportTransition(realm, back.add(0.0, 0.1, 0.0), Vec3.ZERO, 180.0F, 0.0F, TeleportTransition.PLACE_PORTAL_TICKET));
            landSoftly(player);
            return;
        }
        if (player.tickCount % 10 != 0) return;
        KingRealm.removeDragons(realm);
        int stage = stage(player);
        if (stage == CHALLENGED) {
            if (number(player, "Fought") > 0 && !KingWizard.isBusyWith(realm, player)) KingWizard.destroy(realm, player);
            return;
        }
        if (stage < MET && player.position().distanceTo(KingRealm.THRONE) < 90.0) KingWizard.sitOnThrone(realm);
        if (stage >= ALLIED && !isLordDead(player)) DarkLord.accompany(realm, player);
    }

    /** To the place where the last fight happens. */
    public static void toTheArena(ServerPlayer player) {
        ServerLevel realm = KingRealm.get(player.level().getServer());
        if (realm == null) return;
        rememberHome(player);
        KingRealm.finish(realm);
        KingRealm.finishArena(realm);
        player.stopRiding();
        ModSounds.play((ServerLevel) player.level(), player.position(), ModSounds.PORTAL_TRAVEL, 1.2F, 0.7F);
        player.teleport(new TeleportTransition(realm, KingRealm.ARENA_START.add(0.0, 0.1, 0.0), Vec3.ZERO, 180.0F, 0.0F, TeleportTransition.PLACE_PORTAL_TICKET));
        landSoftly(player);
        ModSounds.play(realm, KingRealm.ARENA_START, ModSounds.PORTAL_TRAVEL, 1.2F, 0.7F);
    }

    /** In the next tick {@link #beatenByTheKing} happens. */
    static void throwOutSoon(ServerPlayer player) {
        keepAlive(player, 20);
        BEATEN_NOW.add(player.getUUID());
    }

    /** He has lost the last fight: he is at home, alive, and can come back. */
    private static void beatenByTheKing(ServerPlayer player) {
        LostArmor.giveBack(player);
        sendHome(player);
        player.setHealth(player.getMaxHealth());
        giveCompass(player);
        player.sendOverlayMessage(Component.translatable("story.cosmicwizard.final.lost").withStyle(s -> s.withColor(0xE3A8FF)));
    }

    /** Only if he doesn't have one. */
    public static void giveCompass(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).is(CosmicWizardMod.KING_COMPASS.get())) return;
        }
        give(player, new ItemStack(CosmicWizardMod.KING_COMPASS.get()));
    }

    /** The King has shown him who is the strongest. */
    public static void throwOut(ServerPlayer player) {
        sendHome(player);
        lose(player);
    }

    private static void sendHome(ServerPlayer player) {
        PortalTravel.Destination home = home(player);
        ServerLevel from = (ServerLevel) player.level();
        ModSounds.play(from, player.position(), ModSounds.PORTAL_TRAVEL, 1.2F, 0.8F);
        PortalTravel.loadChunk(home.level(), home.pos().x, home.pos().z);
        Vec3 spot = PortalTravel.safeSpot(home.level(), home.pos(), player.getBbWidth(), player.getBbHeight());
        player.stopRiding();
        player.teleport(new TeleportTransition(home.level(), spot, Vec3.ZERO, player.getYRot(), 0.0F, TeleportTransition.PLACE_PORTAL_TICKET));
        landSoftly(player);
        player.clearFire();
        keepAlive(player, 100);
        player.setHealth(Math.max(player.getHealth(), player.getMaxHealth() * 0.5F));
        StarPortal.openOnTheGround(home.level(), spot.add(0.0, 0.05, 0.0), 1.2F, 40);
        player.setDeltaMovement(new Vec3(0.0, 0.55, 0.0));
        player.hurtMarked = true;
    }

    private static void lose(ServerPlayer player) {
        set(player, "Fought", 0);
        setStage(player, BEATEN);
        ModAdvancements.giveTo(player, ModAdvancements.NEED_HELP);
    }

    // ------------------------------------------------------------------ he only wants to show you how weak you are

    /** For so many ticks nothing can kill this player: he always keeps half a heart. */
    public static void keepAlive(ServerPlayer player, int ticks) {
        CANT_DIE.put(player.getUUID(), player.level().getServer().getTickCount() + ticks);
    }

    /** Forge asks us how much damage a hit does. */
    public static void onHurt(LivingHurtEvent event) {
        if (CANT_DIE.isEmpty() || !(event.getEntity() instanceof ServerPlayer player)) return;
        Integer until = CANT_DIE.get(player.getUUID());
        if (until == null) return;
        int left = until - player.level().getServer().getTickCount();
        if (left < 0 || left > 20000) CANT_DIE.remove(player.getUUID());
        else event.setAmount(Math.min(event.getAmount(), Math.max(0.0F, player.getHealth() - 1.0F)));
    }

    // ------------------------------------------------------------------ helpers

    /** Straight into his inventory (or on the ground if it is full). */
    public static void give(ServerPlayer player, ItemStack stack) {
        player.level().addFreshEntity(new ItemEntity(player.level(), player.getX(), player.getY() + 0.3, player.getZ(), stack));
    }

    public static AABB around(Vec3 place, double range) { return new AABB(place, place).inflate(range); }
}
