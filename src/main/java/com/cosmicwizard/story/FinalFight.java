package com.cosmicwizard.story;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModAdvancements;
import com.cosmicwizard.ModSounds;
import com.cosmicwizard.entity.CosmicWizard;
import com.cosmicwizard.entity.DarkSoldier;
import com.cosmicwizard.entity.LostArmor;
import com.cosmicwizard.entity.RoyalWizard;
import com.cosmicwizard.entity.SentinelKing;
import com.cosmicwizard.entity.StarPortal;
import com.cosmicwizard.entity.StatueMob;
import com.cosmicwizard.portal.PortalTravel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * The last fight, in the arena behind the King's castle. You, the Dark Lord and his army against:
 *
 *  KING       the King Wizard. When he has lost half of his health, he calls...
 *  SENTINEL   ...the Sentinel King, and watches
 *  KING_2     the other half
 *  CHANGE     he turns into The Universal King Wizard
 *  UNIVERSAL  when he has lost a quarter, he calls...
 *  SIX        ...his six strongest Wizards. As long as The Cosmic Time Wizard lives, he brings the others back
 *  LAST       the rest of him
 *  END        you have won
 *
 * If you die, you are thrown out of the empire with all of your things, and the King waits for you. What you have already
 * done counts: after the Sentinel King, the first form and the six Wizards the fight goes on from there.
 */
public final class FinalFight {
    private FinalFight() {}

    private static final int NOTHING = 0, HELLO = 1, KING = 2, SENTINEL = 3, KING_2 = 4, CHANGE = 5, UNIVERSAL = 6, SIX = 7, LAST = 8, END = 9;
    private static final RoyalWizard.Kind[] KINDS = {RoyalWizard.Kind.SOUL, RoyalWizard.Kind.POWER, RoyalWizard.Kind.TIME,
            RoyalWizard.Kind.MAGIC, RoyalWizard.Kind.REALITY, RoyalWizard.Kind.SPACE};
    private static final int TIME_WIZARD = 2;
    private static final Vec3 ABOVE = KingRealm.ARENA.add(0.0, 5.0, -8.0);
    private static final int LORD = 0xFF8A3A;

    private static MinecraftServer server;
    private static int phase, time, wait, empty;
    private static RoyalWizard king;
    private static SentinelKing sentinel;
    private static final RoyalWizard[] SIX_WIZARDS = new RoyalWizard[6];
    private static final int[] REWIND = new int[6];       // > 0: ticks until he is back, -1 = he stays dead

    private static Component line;
    private static int lineLeft;

    // ------------------------------------------------------------------ what others want to know

    public static boolean isRunning() { return phase != NOTHING; }

    /** Not only talking. */
    public static boolean isBattle() { return phase == KING || phase == SENTINEL || phase >= KING_2 && phase != CHANGE && phase != END; }

    /** Everybody the Dark Lord and his army should fight against right now. */
    public static List<LivingEntity> enemies(ServerLevel level) {
        List<LivingEntity> found = new ArrayList<>();
        if (!isBattle()) return found;
        if (king != null && king.isAlive() && !king.isWatching()) found.add(king);
        if (sentinel != null && sentinel.canBeFought()) found.add(sentinel);
        for (RoyalWizard wizard : SIX_WIZARDS) {
            if (wizard != null && wizard.isAlive() && !wizard.isWatching() && !wizard.isMirror()) found.add(wizard);
        }
        found.removeIf(e -> e.level() != level);
        return found;
    }

    public static LivingEntity nearestEnemy(ServerLevel level, Vec3 place) {
        LivingEntity best = null;
        for (LivingEntity e : enemies(level)) {
            if (best == null || e.position().distanceTo(place) < best.position().distanceTo(place)) best = e;
        }
        return best;
    }

    // ------------------------------------------------------------------ every tick

    public static void tick(MinecraftServer now) {
        if (server != now) { // another world
            server = now;
            forget();
        }
        ServerLevel level = KingRealm.get(now);
        if (level == null) return;
        List<ServerPlayer> players = players(level);
        if (phase == NOTHING) {
            if (players.isEmpty()) wait = 0;
            else if (++wait > 50) begin(level, players);
            return;
        }
        if (players.isEmpty()) {
            if (++empty > 60) stop(level); // everybody is dead or gone
            return;
        }
        empty = 0;
        time++;
        if (lineLeft > 0 && --lineLeft % 20 == 0 && lineLeft > 0) show(players);
        switch (phase) {
            case HELLO -> tickHello(level, players);
            case KING -> {
                if (isGone(king)) change(level);
                else if (king.isAtLimit()) callSentinel();
            }
            case SENTINEL -> tickSentinel(level, players);
            case KING_2 -> {
                if (isGone(king) || king.isAtLimit()) change(level);
            }
            case CHANGE -> tickChange(level, players);
            case UNIVERSAL -> {
                if (isGone(king)) end(level);
                else if (king.isAtLimit()) callTheSix();
            }
            case SIX -> tickSix(level, players);
            case LAST -> {
                if (isGone(king)) end(level);
            }
            default -> tickEnd(level, players);
        }
        keepInside(king);
        keepInside(sentinel);
        for (RoyalWizard wizard : SIX_WIZARDS) keepInside(wizard);
    }

    private static List<ServerPlayer> players(ServerLevel level) {
        List<ServerPlayer> found = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (player.isAlive() && !player.isSpectator() && KingRealm.isInArena(player.position()) && (Story.stage(player) == Story.MET || phase == END)) found.add(player);
        }
        return found;
    }

    private static boolean isGone(Entity e) { return e == null || e.isRemoved() || !e.isAlive(); }

    private static void next(int newPhase) {
        phase = newPhase;
        time = 0;
    }

    private static void keepInside(LivingEntity e) {
        if (isGone(e)) return;
        Vec3 way = e.position().subtract(KingRealm.ARENA);
        double far = Math.sqrt(way.x * way.x + way.z * way.z), most = KingRealm.ARENA_SIZE - 3.0;
        if (far > most) e.setPos(KingRealm.ARENA.x + way.x / far * most, e.getY(), KingRealm.ARENA.z + way.z / far * most);
        if (e instanceof RoyalWizard && e.getY() < KingRealm.FLOOR - 2) e.setPos(e.getX(), KingRealm.FLOOR + 0.5, e.getZ());
    }

    // ------------------------------------------------------------------ what they say

    private static void say(List<ServerPlayer> players, String key, int color, int ticks) {
        line = Component.translatable("story.cosmicwizard.final." + key).withStyle(s -> s.withColor(color));
        lineLeft = ticks;
        show(players);
    }

    private static void show(List<ServerPlayer> players) {
        for (ServerPlayer player : players) player.sendOverlayMessage(line);
    }

    /** It counts for everybody who is here. */
    private static void remember(List<ServerPlayer> players, int step) {
        for (ServerPlayer player : players) Story.setFinalStep(player, Math.max(step, Story.finalStep(player)));
    }

    // ------------------------------------------------------------------ the beginning

    private static int start;
    private static boolean heard; // they were here before, so he doesn't say everything again

    private static void begin(ServerLevel level, List<ServerPlayer> players) {
        wait = 0;
        empty = 0;
        start = 0;
        heard = true;
        for (ServerPlayer player : players) {
            start = Math.max(start, Story.finalStep(player));
            heard &= Story.hasHeard(player);
        }
        KingRealm.finishArena(level);
        clean(level);
        king = RoyalWizard.appear(level, start >= 2 ? RoyalWizard.Kind.UNIVERSAL : RoyalWizard.Kind.KING, ABOVE, KingRealm.ARENA_START);
        if (start == 1) king.setHealth(king.getMaxHealth() * 0.5F);
        if (start == 3) king.setHealth(king.getMaxHealth() * 0.75F);
        next(HELLO);
    }

    private static void tickHello(ServerLevel level, List<ServerPlayer> players) {
        int color = king.kind().color;
        if (start > 0 || heard) {
            if (time == 10) say(players, "again", color, 60);
            if (time < 80) return;
            next(start == 0 ? KING : start == 1 ? KING_2 : start == 2 ? UNIVERSAL : LAST);
            king.fight(level, start == 0 ? 0.5 : start == 1 ? 0.002 : start == 2 ? 0.75 : 0.0);
            return;
        }
        if (time == 20) say(players, "1", color, 75);
        if (time == 100) say(players, "2", LORD, 75);
        if (time == 180) say(players, "3", color, 60);
        if (time == 235) king.pose(CosmicWizard.POSE_LAST_STAND);
        if (time < 250) return;
        for (ServerPlayer player : players) Story.setHeard(player);
        next(KING);
        king.fight(level, 0.5);
    }

    // ------------------------------------------------------------------ the Sentinel King

    private static void callSentinel() {
        king.watch(ABOVE.add(0.0, 9.0, -18.0));
        next(SENTINEL);
    }

    private static void tickSentinel(ServerLevel level, List<ServerPlayer> players) {
        if (time == 15) {
            king.pose(CosmicWizard.POSE_LIFT_LOW);
            say(players, "sentinel", king.kind().color, 100);
        }
        if (time == 85) {
            king.pose(CosmicWizard.POSE_LIFT_HIGH);
            sentinel = SentinelKing.rise(level, KingRealm.ARENA, players.get(0).position());
            ModSounds.play(level, KingRealm.ARENA, ModSounds.SENTINEL_ROAR, 5.0F, 0.4F);
        }
        if (time == 180) king.pose(CosmicWizard.POSE_FLOAT);
        if (time < 90 || !isGone(sentinel)) return;
        sentinel = null;
        remember(players, 1);
        say(players, "4", king.kind().color, 70);
        next(KING_2);
        if (!isGone(king)) king.fight(level, 0.002); // he doesn't die, see change
    }

    // ------------------------------------------------------------------ The Universal King Wizard

    private static void change(ServerLevel level) {
        if (isGone(king)) king = RoyalWizard.appear(level, RoyalWizard.Kind.KING, ABOVE, KingRealm.ARENA_START); // somebody has used /kill
        king.setHealth(1.0F);
        king.watch(KingRealm.ARENA.add(0.0, 1.0, 0.0));
        king.pose(CosmicWizard.POSE_STAGGER);
        next(CHANGE);
    }

    private static void tickChange(ServerLevel level, List<ServerPlayer> players) {
        if (time == 20) say(players, "5", king.kind().color, 75);
        if (time == 100) {
            say(players, "6", king.kind().color, 70);
            king.pose(CosmicWizard.POSE_LAST_STAND);
            king.watch(KingRealm.ARENA.add(0.0, 4.0, 0.0));
            king.pose(CosmicWizard.POSE_LAST_STAND);
            ModSounds.play(level, KingRealm.ARENA, ModSounds.LAST_STAND, 4.0F, 0.5F);
        }
        if (time > 100 && time < 180) king.swirl(level, time);
        if (time == 180) {
            king.becomeUniversal(level);
            king.setHealth(1.0F);
            for (ServerPlayer player : players) { // the wind of a whole universe
                Vec3 way = player.position().subtract(KingRealm.ARENA);
                player.setDeltaMovement(new Vec3(way.x, 0.0, way.z).normalize().scale(1.1).add(0.0, 0.5, 0.0));
                player.hurtMarked = true;
            }
        }
        if (time > 180 && time <= 240) king.setHealth(king.getMaxHealth() * (time - 180) / 60.0F);
        if (time == 195) say(players, "7", king.kind().color, 75);
        if (time < 270) return;
        remember(players, 2);
        next(UNIVERSAL);
        king.fight(level, 0.75);
    }

    // ------------------------------------------------------------------ the six Wizards

    private static void callTheSix() {
        king.watch(ABOVE.add(0.0, 9.0, -18.0));
        for (int i = 0; i < 6; i++) {
            SIX_WIZARDS[i] = null;
            REWIND[i] = 0;
        }
        next(SIX);
    }

    private static void appear(ServerLevel level, int i) {
        double a = Math.PI * 2.0 * i / 6.0 + 0.5;
        Vec3 place = KingRealm.ARENA.add(Math.cos(a) * 14.0, 1.0, Math.sin(a) * 14.0);
        SIX_WIZARDS[i] = RoyalWizard.appear(level, KINDS[i], place, KingRealm.ARENA);
    }

    private static final int SIX_START = 60, SIX_FIGHT = SIX_START + 6 * 18 + 30;

    private static void tickSix(ServerLevel level, List<ServerPlayer> players) {
        if (time == 15) {
            say(players, "six", king.kind().color, 90);
            king.pose(CosmicWizard.POSE_LIFT_HIGH);
        }
        if (time >= SIX_START && time < SIX_START + 6 * 18 && (time - SIX_START) % 18 == 0) {
            int i = (time - SIX_START) / 18;
            appear(level, i);
            Component name = Component.translatable("entity.cosmicwizard.royal_wizard." + KINDS[i].key()).withStyle(s -> s.withColor(KINDS[i].color));
            for (ServerPlayer player : players) player.sendOverlayMessage(name);
        }
        if (time == SIX_FIGHT) {
            king.pose(CosmicWizard.POSE_FLOAT);
            for (RoyalWizard wizard : SIX_WIZARDS) {
                if (!isGone(wizard)) wizard.fight(level, 0.0);
            }
        }
        if (time <= SIX_FIGHT) return;
        boolean timeWizard = !isGone(SIX_WIZARDS[TIME_WIZARD]);
        int left = 0;
        for (int i = 0; i < 6; i++) {
            if (!isGone(SIX_WIZARDS[i])) {
                left++;
                continue;
            }
            if (!timeWizard) REWIND[i] = -1;
            if (REWIND[i] < 0) continue;
            if (REWIND[i] == 0) {
                REWIND[i] = Config.ticks(Config.REWIND_SECONDS);
                say(players, "rewind", RoyalWizard.Kind.TIME.color, 60);
            }
            left++;
            if (--REWIND[i] > 0) continue;
            appear(level, i);
            SIX_WIZARDS[i].fight(level, 0.0);
            SIX_WIZARDS[TIME_WIZARD].cloud(level, 80);
            ModSounds.play(level, KingRealm.ARENA, ModSounds.SOUL_APPEAR, 4.0F, 1.5F);
            say(players, "rewound", RoyalWizard.Kind.TIME.color, 60);
        }
        if (left > 0) return;
        clean(level, false);
        remember(players, 3);
        say(players, "8", king.kind().color, 70);
        next(LAST);
        if (!isGone(king)) king.fight(level, 0.0);
    }

    // ------------------------------------------------------------------ you have won

    private static void end(ServerLevel level) {
        next(END);
        clean(level, false);
    }

    private static void tickEnd(ServerLevel level, List<ServerPlayer> players) {
        if (time == 1) {
            for (ServerPlayer player : players) Story.setStage(player, Story.WON);
        }
        if (time == 90) say(players, "won.1", LORD, 75);
        if (time == 175) say(players, "won.2", LORD, 90);
        if (time == 275) say(players, "won.3", LORD, 90);
        if (time == 120) {
            for (ServerPlayer player : players) {
                ModAdvancements.giveTo(player, ModAdvancements.UNIVERSAL);
                ModSounds.play(level, player.position(), ModSounds.VICTORY, 2.0F, 0.8F);
                level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(), 120, 1.5, 1.5, 1.5, 0.2);
                ExperienceOrb.award(level, player.position(), 10000);
                Story.give(player, new ItemStack(CosmicWizardMod.COSMIC_DUST_ITEM.get(), 16));
            }
        }
        if (time == 300) {
            PortalTravel.Destination home = Story.home(players.get(0));
            StarPortal.open(level, KingRealm.ARENA.add(0.0, 0.0, 6.0), 0.0F, 1.3F, home.level(), home.pos(), 0.0F, 20 * 300);
        }
        if (time > 320) {
            clean(level);
            next(NOTHING);
        }
    }

    // ------------------------------------------------------------------ cleaning up

    private static void forget() {
        phase = NOTHING;
        time = wait = empty = lineLeft = 0;
        king = null;
        sentinel = null;
        for (int i = 0; i < 6; i++) {
            SIX_WIZARDS[i] = null;
            REWIND[i] = 0;
        }
    }

    /** Everybody is dead or gone: the arena is empty again until you come back. */
    private static void stop(ServerLevel level) {
        clean(level);
        forget();
    }

    private static void clean(ServerLevel level) { clean(level, true); }

    private static void clean(ServerLevel level, boolean all) {
        for (RoyalWizard wizard : level.getEntitiesOfClass(RoyalWizard.class, Story.around(KingRealm.ARENA, 90.0), w -> w != king || all)) wizard.discard();
        for (StatueMob statue : level.getEntitiesOfClass(StatueMob.class, Story.around(KingRealm.ARENA, 90.0), s -> !s.isFriend())) statue.discard();
        if (!all) return;
        for (DarkSoldier soldier : level.getEntitiesOfClass(DarkSoldier.class, Story.around(KingRealm.ARENA, 90.0))) soldier.leave(level);
    }

    // ------------------------------------------------------------------ hits and deaths

    /** The King and his Wizards are stronger than a normal one. */
    public static void onHurt(LivingHurtEvent event) {
        if (event.getSource().getEntity() instanceof RoyalWizard wizard) event.setAmount((float) (event.getAmount() * wizard.power()));
    }

    /** Nobody really dies in the last fight: you are thrown out, with all of your things. True = he doesn't die. */
    public static boolean onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !KingRealm.isHere(player.level()) || Story.stage(player) != Story.MET) return false;
        player.setHealth(player.getMaxHealth());
        Story.throwOutSoon(player); // not in the middle of a hit
        return true;
    }

    /** Somebody leaves the game: his armor and his weapon stay with him. */
    public static void onLeave(ServerPlayer player) {
        LostArmor.giveBack(player);
        ServerLevel level = KingRealm.isHere(player.level()) && player.level() instanceof ServerLevel here ? here : null;
        if (level == null || !isRunning()) return;
        for (RoyalWizard wizard : level.getEntitiesOfClass(RoyalWizard.class, Story.around(KingRealm.ARENA, 90.0))) wizard.returnWeapon(level);
    }

    /** For testing: starts at this part of the fight. */
    public static void jumpTo(ServerPlayer player, int step) {
        ServerLevel level = KingRealm.get(player.level().getServer());
        if (level == null) return;
        stop(level);
        Story.setStage(player, Story.MET);
        Story.setFinalStep(player, step);
        Story.toTheArena(player);
    }

    /** For testing: hurts whoever is the most important enemy right now. */
    public static void skip(ServerLevel level) {
        for (LivingEntity e : enemies(level)) {
            if (e instanceof RoyalWizard wizard && wizard == king) wizard.setHealth(phase == KING ? wizard.getMaxHealth() * 0.5F : phase == UNIVERSAL ? wizard.getMaxHealth() * 0.75F : 1.0F);
            else e.setHealth(1.0F);
        }
    }
}
