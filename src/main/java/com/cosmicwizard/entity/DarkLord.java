package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModDamage;
import com.cosmicwizard.ModSounds;
import com.cosmicwizard.network.AnswerPacket;
import com.cosmicwizard.network.DialogPacket;
import com.cosmicwizard.network.Network;
import com.cosmicwizard.story.FinalFight;
import com.cosmicwizard.story.KingRealm;
import com.cosmicwizard.story.Story;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The Dark Lord. Half of him is fire and lava, because the King Wizard threw him into the lava of the Nether.
 *
 *  WAITING    in his castle. He asks who you are ({@link #DIALOG_WHO}), and both answers end in a fight
 *  FIGHTING   fifteen attacks, a fire shield, and his army ({@link DarkSoldier}). See also {@link DarkFire}
 *  DEFEATED   he is on his knee: he helps you, or he asks why you are doing this ({@link #DIALOG_WHY})
 *  AWAY       he is with somebody at the King's castle. He comes back when a player needs him
 *  COMPANION  the one who walks with you in the King's empire, and fights for you in the arena. {@link Story} calls him, and he is never saved
 */
public class DarkLord extends StoryMob {
    public static final int POSE_IDLE = 0, POSE_SLASH_READY = 1, POSE_SLASH = 2, POSE_PUNCH_READY = 3, POSE_PUNCH = 4,
            POSE_RAISE = 5, POSE_BREATH = 6, POSE_KNEEL = 7, POSE_TALK = 8, POSE_POINT = 9,
            POSE_GRAB = 10, POSE_STAB_READY = 11, POSE_STAB = 12, POSE_SPIN = 13, POSE_SHIELD = 14, POSE_LEAP = 15;
    /** "Who are you and what do you want?" and "Why are you doing this?" */
    public static final int DIALOG_WHO = 1, DIALOG_WHY = 2;

    private static final int WAITING = 0, FIGHTING = 1, DEFEATED = 2, AWAY = 3, COMPANION = 4;
    private static final int NONE = 0, SLASH = 1, PUNCH = 2, BREATH = 3, LAVA = 4, STAB = 5, LEASH = 6, SPIN = 7, LEAP = 8, FLASH = 9,
            METEORS = 10, WAVES = 11, TORNADO = 12, BLADES = 13, CAGE = 14, HELLFIRE = 15;
    /** The last line he tells you on the way to the castle, see "way" in the language file. */
    private static final int WAY_LINES = 7;

    private final ServerBossEvent bossBar;
    private int part = WAITING, time;
    private Vec3 home;                              // the place where he waits
    private UUID partner;                           // the player he talks to, fights with, or walks with
    private boolean wantsHelp;                      // what this player has answered
    private int dialog;                             // the question that is open right now, 0 = none
    private final Set<UUID> asked = new HashSet<>(); // they have already seen the first question
    private int lonely;                             // FIGHTING: ticks without an enemy
    private boolean leftOver;                       // a companion that was saved by accident

    private int attack, attackTime, pause = 30, combo;
    private Vec3 aim = Vec3.ZERO;
    private final Set<UUID> hit = new HashSet<>();
    private final List<Vec3> marks = new ArrayList<>();
    private boolean meeting;
    private final List<DarkFire> fires = new ArrayList<>(); // tornados, meteors... that go on by themselves
    private int lastAttack, hellfirePause;
    private int shieldTime, shieldPause = 200;      // the fire shield
    private float hurtWhileHolding;
    private Vec3 leapFrom = Vec3.ZERO;
    private int armies;                             // how many times he has called his soldiers in this fight
    private int cleaned;                            // how many layers of his castle are free of basalt
    private boolean acting;                         // COMPANION in his last scene
    private int down, nextSoldiers;                 // COMPANION in the last fight

    public DarkLord(EntityType<? extends DarkLord> type, Level level) {
        super(type, level);
        this.bossBar = new ServerBossEvent(Mth.createInsecureUUID(this.random), Component.translatable("entity.cosmicwizard.dark_lord"),
                BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 800.0).add(Attributes.ARMOR, 14.0).add(Attributes.ATTACK_DAMAGE, 15.0)
                .add(Attributes.MOVEMENT_SPEED, 0.33).add(Attributes.FOLLOW_RANGE, 48.0).add(Attributes.KNOCKBACK_RESISTANCE, 0.9)
                .add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.SCALE, 1.3);
    }

    @Override
    protected int voice() { return 0xFF8A3A; }

    /** Is he somebody you can fight against right now? */
    public boolean isFighting() { return this.part == FIGHTING; }

    // ------------------------------------------------------------------ every tick

    @Override
    protected void tickStory(ServerLevel level) {
        if (this.leftOver) {
            this.discard();
            return;
        }
        if (this.home == null) {
            this.home = this.position();
            this.setHealthTo(Config.LORD_HEALTH.get());
        }
        this.time++;
        if ((this.part == WAITING || this.part == DEFEATED) && this.time % 20 == 0 && this.isDeadForThem(level)) this.setPart(AWAY);
        if (this.isInvisible() != (this.part == AWAY)) this.setInvisible(this.part == AWAY);
        switch (this.part) {
            case WAITING -> this.tickWaiting(level);
            case FIGHTING -> this.tickFight(level);
            case DEFEATED -> this.tickDefeated(level);
            case AWAY -> this.tickAway(level);
            default -> this.tickCompanion(level);
        }
        if (this.part != AWAY && this.time % 3 == 0) { // his right side burns
            Vec3 arm = this.fireHand();
            level.sendParticles(ParticleTypes.FLAME, arm.x, arm.y, arm.z, 2, 0.15, 0.25, 0.15, 0.01);
            if (this.time % 9 == 0) level.sendParticles(ParticleTypes.LAVA, arm.x, arm.y, arm.z, 1, 0.1, 0.2, 0.1, 0.0);
        }
    }

    private void setPart(int part) {
        this.part = part;
        this.time = 0;
        this.attack = NONE;
        this.marks.clear();
        this.fires.clear();
        this.shieldTime = 0;
        this.armies = 0;
        this.setNoGravity(false);
        this.getNavigation().stop();
        if (part != FIGHTING) this.bossBar.removeAllPlayers();
    }

    private void setHealthTo(double health) {
        AttributeInstance max = this.getAttribute(Attributes.MAX_HEALTH);
        if (max != null) max.setBaseValue(health);
        this.setHealth(this.getMaxHealth());
    }

    private Vec3 fireHand() {
        Vec3 right = Vec3.directionFromRotation(0.0F, this.getYRot() + 90.0F);
        return this.position().add(right.scale(0.62)).add(0.0, 1.35, 0.0);
    }

    // ------------------------------------------------------------------ waiting in his castle

    private void tickWaiting(ServerLevel level) {
        this.setStoryPose(this.isTalking() ? POSE_TALK : POSE_IDLE);
        ServerPlayer near = this.nearest(level, 24.0);
        if (near != null) this.turnTo(near.getEyePosition(), 7.0F);
        if (this.position().distanceTo(this.home) > 1.5) {
            if (this.time % 10 == 0) this.getNavigation().moveTo(this.home.x, this.home.y, this.home.z, 0.8);
            if (this.time > 300) this.setPos(this.home.x, this.home.y, this.home.z);
        }
        if (this.cleaned < CLEAN_HEIGHT && near != null) this.cleanUp(level);
        if (this.time % 10 != 0) return;
        if (this.time % 100 == 0 && near != null) { // his guards
            int missing = Config.LORD_SOLDIERS.get() - DarkSoldier.around(level, this.home, 40.0).size();
            if (missing > 0) DarkSoldier.call(level, this.home, missing, 4.0, 14.0);
        }
        this.asked.removeIf(id -> !(level.getEntity(id) instanceof ServerPlayer p) || p.distanceTo(this) > 26.0F);
        if (near != null && near.distanceTo(this) < 10.0F && !this.asked.contains(near.getUUID()) && this.hasLineOfSight(near)) this.greet(near);
    }

    private void greet(ServerPlayer player) {
        this.asked.add(player.getUUID());
        if (Story.stage(player) >= Story.ALLIED) {
            this.say("lord.ready", 80);
            Story.giveCompass(player);
            return;
        }
        this.ask(player, DIALOG_WHO);
    }

    private void ask(ServerPlayer player, int question) {
        this.partner = player.getUUID();
        this.dialog = question;
        this.play(ModSounds.STATUE_WAKE, 0.8F, 0.6F);
        Network.sendToPlayer(player, new DialogPacket(this.getId(), question));
    }

    /** Right-click: talk to him again (if you have closed the question). */
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer p && hand == InteractionHand.MAIN_HAND) {
            if (this.part == WAITING) this.greet(p);
            else if (this.part == DEFEATED && this.dialog == DIALOG_WHY && p.getUUID().equals(this.partner)) this.ask(p, DIALOG_WHY);
        }
        return this.part == FIGHTING ? InteractionResult.PASS : InteractionResult.SUCCESS;
    }

    /** The answer from the player's computer. A cheating client could send anything, so everything is checked. */
    public static void onAnswer(ServerPlayer player, AnswerPacket answer) {
        if (!player.isAlive() || player.isSpectator() || !(player.level() instanceof ServerLevel level)) return;
        if (!(level.getEntity(answer.entity()) instanceof DarkLord lord) || lord.distanceTo(player) > 24.0F) return;
        if (lord.dialog != answer.dialog() || !player.getUUID().equals(lord.partner)) return;
        boolean first = answer.option() == 1;
        lord.dialog = 0;
        if (answer.dialog() == DIALOG_WHO && lord.part == WAITING) {
            if (!first && Story.stage(player) < Story.BEATEN) {
                lord.say("lord.never_met", 90);
                return;
            }
            lord.startFight(level, player, !first);
        } else if (answer.dialog() == DIALOG_WHY && lord.part == DEFEATED) {
            lord.say(first ? "lord.sword" : "lord.want", 80);
            if (first) Story.give(player, new ItemStack(CosmicWizardMod.DARK_LORD_SWORD.get()));
            else ExperienceOrb.award(level, player.position(), 300);
            lord.calmDown();
        }
    }

    /** The fight is over, he goes back to his place. */
    private void calmDown() {
        this.setPart(WAITING);
        this.setTarget(null);
        this.partner = null;
        this.dialog = 0;
        this.setHealth(this.getMaxHealth());
    }

    // ------------------------------------------------------------------ the fight

    private void startFight(ServerLevel level, ServerPlayer player, boolean wantsHelp) {
        this.partner = player.getUUID();
        this.wantsHelp = wantsHelp;
        this.dialog = 0;
        this.setHealthTo(Config.LORD_HEALTH.get());
        this.setPart(FIGHTING);
        this.pause = 45;
        this.lonely = 0;
        this.say(wantsHelp ? "lord.fight_help" : "lord.fight", 60);
        this.play(ModSounds.SENTINEL_ROAR, 1.2F, 1.3F);
        Vec3 c = this.position().add(0.0, 1.2, 0.0);
        level.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 120, 0.4, 0.8, 0.4, 0.2);
    }

    /** Whom he fights with: a player, or in the arena the King Wizard and everybody who belongs to him. */
    private LivingEntity findEnemy(ServerLevel level) {
        if (this.part == COMPANION) return FinalFight.nearestEnemy(level, this.position());
        if (this.partner != null && level.getEntity(this.partner) instanceof ServerPlayer p && CosmicWizard.canHit(p) && p.distanceTo(this) < 40.0F) return p;
        ServerPlayer best = null;
        for (ServerPlayer p : level.players()) {
            if (CosmicWizard.canHit(p) && p.distanceTo(this) < 30.0F && (best == null || p.distanceTo(this) < best.distanceTo(this))) best = p;
        }
        return best;
    }

    LivingEntity enemy() { return this.getTarget(); }

    /** Everybody he may hurt, in a round area. Never his friends. */
    List<LivingEntity> enemies(ServerLevel level, Vec3 middle, double radius, double height) {
        List<LivingEntity> found = new ArrayList<>();
        if (this.part == COMPANION) {
            for (LivingEntity e : FinalFight.enemies(level)) {
                if (Magic.flatDistance(e.position(), middle) <= radius + e.getBbWidth() * 0.5 && e.getY() < middle.y + height + 1.0 && e.getY() + e.getBbHeight() > middle.y - height) found.add(e);
            }
            return found;
        }
        for (LivingEntity e : Magic.near(level, middle, radius, height)) {
            if (!(e instanceof StoryMob)) found.add(e);
        }
        return found;
    }

    /** As your friend he does less damage, or there would be nothing left for you. */
    private double strength() { return this.part == COMPANION ? Config.LORD_FRIEND_FACTOR.get() : 1.0; }

    boolean mayPull(LivingEntity e) { return this.part != COMPANION && CosmicWizard.canBeMoved(e); }

    boolean burn(ServerLevel level, LivingEntity e, double damage, float seconds) {
        if (!Magic.hitAgain(level, e, ModDamage.source(level, ModDamage.LAVA, this, this), damage * this.strength())) return false;
        e.igniteForSeconds(seconds);
        return true;
    }

    private boolean cut(ServerLevel level, LivingEntity e, double damage) {
        return Magic.hitAgain(level, e, this.damageSources().mobAttack(this), damage * this.strength());
    }

    private void tickFight(ServerLevel level) {
        if (this.time % 10 == 0) {
            for (ServerPlayer p : level.players()) {
                if (p.distanceTo(this) < 48.0F) this.bossBar.addPlayer(p);
                else this.bossBar.removePlayer(p);
            }
        }
        this.bossBar.setProgress(Mth.clamp(this.getHealth() / this.getMaxHealth(), 0.0F, 1.0F));
        if (Magic.flatDistance(this.position(), this.home) > 27.0 || this.getY() < this.home.y - 5.0) { // he doesn't leave his castle
            Vec3 c = this.position().add(0.0, 1.2, 0.0);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 40, 0.4, 0.8, 0.4, 0.02);
            this.attack = NONE;
            this.setNoGravity(false);
            this.setDeltaMovement(Vec3.ZERO);
            this.teleportTo(this.home.x, this.home.y + 0.1, this.home.z);
            level.sendParticles(ParticleTypes.FLAME, this.home.x, this.home.y + 1.2, this.home.z, 60, 0.4, 0.9, 0.4, 0.06);
            this.play(ModSounds.PORTAL_TRAVEL, 0.9F, 0.6F);
        }
        if (this.battle(level)) {
            this.lonely = 0;
            float left = this.getHealth() / this.getMaxHealth();
            if (left < 0.8F - this.armies * 0.2F && this.armies < 3) { // at 80, 60 and 40 percent
                this.armies++;
                this.say("lord.army", 50);
                this.play(ModSounds.SOUL_CALL, 1.6F, 0.6F);
                DarkSoldier.call(level, this.home, Config.LORD_SOLDIERS.get(), 3.0, 13.0);
            }
            return;
        }
        if (++this.lonely > 100) { // you are dead, or far away
            this.say("lord.weak", 80);
            this.asked.clear();
            this.calmDown();
        }
    }

    /** One tick of the fight. False if there is nobody to fight with. */
    private boolean battle(ServerLevel level) {
        this.tickLava(level);
        this.fires.removeIf(fire -> fire.tick(this, level));
        if (this.shieldTime > 0) this.tickFireShield(level);
        if (this.shieldPause > 0) this.shieldPause--;
        LivingEntity enemy = this.findEnemy(level);
        this.setTarget(enemy);
        if (enemy == null) {
            this.setStoryPose(POSE_IDLE);
            this.attack = NONE;
            this.setNoGravity(false);
            this.getNavigation().stop();
            return false;
        }
        double distance = this.distanceTo(enemy) - enemy.getBbWidth() * 0.5 + 0.3;
        if (this.attack == NONE) {
            this.turnTo(enemy.getEyePosition(), 14.0F);
            this.setStoryPose(this.shieldTime > 0 ? POSE_SHIELD : POSE_IDLE);
            if (distance > 2.4) {
                if (this.time % 4 == 0) this.getNavigation().moveTo(enemy, 1.25);
            } else {
                this.getNavigation().stop();
            }
            if (--this.pause <= 0) this.pickAttack(distance, enemy);
            return true;
        }
        this.attackTime++;
        switch (this.attack) {
            case SLASH -> this.tickSlash(level, enemy);
            case PUNCH -> this.tickPunch(level, enemy);
            case BREATH -> this.tickBreath(level, enemy);
            case LAVA -> this.tickRaise(level, enemy);
            case STAB -> this.tickStab(level, enemy);
            case LEASH -> this.tickLeash(level, enemy);
            case SPIN -> this.tickSpin(level, enemy);
            case LEAP -> this.tickLeap(level, enemy);
            case FLASH -> this.tickFlash(level, enemy);
            case HELLFIRE -> this.tickHellfire(level);
            default -> this.tickMagic(level, enemy);
        }
        return true;
    }

    private void pickAttack(double distance, LivingEntity enemy) {
        List<Integer> tickets = new ArrayList<>();
        boolean near = distance < 4.5, middle = distance < 14.0, player = this.mayPull(enemy), angry = this.getHealth() < this.getMaxHealth() * 0.6F;
        add(tickets, SLASH, near ? 8 : 0);
        add(tickets, STAB, near && player ? 7 : 0);
        add(tickets, SPIN, distance < 8.0 ? 5 : 0);
        add(tickets, BREATH, distance < 8.0 ? 4 : 0);
        add(tickets, PUNCH, !near && middle ? 6 : 0);
        add(tickets, LEASH, !near && distance < 22.0 && player ? 8 : 0);
        add(tickets, LEAP, distance > 5.0 && distance < 20.0 ? 6 : 0);
        add(tickets, FLASH, 6);
        add(tickets, LAVA, 4);
        add(tickets, METEORS, 5);
        add(tickets, WAVES, distance < 16.0 ? 5 : 0);
        add(tickets, TORNADO, 4);
        add(tickets, BLADES, 6);
        add(tickets, CAGE, player ? 4 : 0);
        add(tickets, HELLFIRE, angry && this.hellfirePause <= 0 ? 6 : 0);
        int last = this.lastAttack;
        if (tickets.stream().anyMatch(a -> a != last)) tickets.removeIf(a -> a == last);
        this.attack = tickets.get(this.random.nextInt(tickets.size()));
        this.hellfirePause--;
        if (this.shieldTime <= 0 && this.shieldPause <= 0 && this.random.nextInt(3) == 0) this.raiseFireShield();
        this.beginAttack();
    }

    private static void add(List<Integer> tickets, int attack, int count) {
        for (int i = 0; i < count; i++) tickets.add(attack);
    }

    private void beginAttack() {
        this.lastAttack = this.attack;
        this.attackTime = 0;
        this.combo = 0;
        this.hurtWhileHolding = 0.0F;
        this.hit.clear();
        this.getNavigation().stop();
    }

    private void endAttack(int pause) {
        this.attack = NONE;
        this.setNoGravity(false);
        this.setStoryPose(POSE_IDLE);
        pause = (int) (pause * Config.LORD_PAUSE.get());
        this.pause = this.getHealth() < this.getMaxHealth() * 0.5F ? pause * 2 / 3 : pause; // faster when he gets angry
    }

    /** Three hits with the sword. A shield blocks them. */
    private void tickSlash(ServerLevel level, LivingEntity enemy) {
        int t = this.attackTime % 16;
        if (t < 9) {
            this.setStoryPose(POSE_SLASH_READY);
            this.turnTo(enemy.getEyePosition(), 12.0F);
            if (this.distanceTo(enemy) > 2.2F + enemy.getBbWidth() * 0.4F) this.getNavigation().moveTo(enemy, 1.45);
            if (t == 5) this.play(ModSounds.FIST_CHARGE, 0.8F, 0.7F);
            return;
        }
        if (t == 9) {
            this.getNavigation().stop();
            this.slash(level, 3.9, Config.LORD_SWORD_DAMAGE.get());
        }
        if (t == 15 && (++this.combo >= 3 || this.distanceTo(enemy) > 7.0F + enemy.getBbWidth())) this.endAttack(35);
    }

    /** One cut in front of him. */
    private void slash(ServerLevel level, double reach, double damage) {
        this.setStoryPose(POSE_SLASH);
        this.play(ModSounds.STEAL_STAB, 1.2F, 0.7F);
        Vec3 look = Vec3.directionFromRotation(0.0F, this.getYRot()), c = this.position().add(look.scale(1.8)).add(0.0, 1.4, 0.0);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 2, 0.4, 0.2, 0.4, 0.0);
        level.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 14, 0.7, 0.2, 0.7, 0.03);
        for (LivingEntity e : this.enemies(level, this.position(), reach, 3.0)) {
            if (Magic.flat(e.position().subtract(this.position())).dot(look) < 0.3) continue;
            if (this.cut(level, e, damage)) Magic.knockAway(e, look, 0.7, 0.25);
        }
    }

    /** A line of fire shows where he will go, then he flies at you with his burning fist. */
    private void tickPunch(ServerLevel level, LivingEntity enemy) {
        if (this.attackTime < 18) {
            this.setStoryPose(POSE_PUNCH_READY);
            if (this.attackTime < 13) {
                this.turnTo(enemy.getEyePosition(), 20.0F);
                this.aim = Magic.flat(enemy.position().subtract(this.position()));
            }
            if (this.attackTime % 3 == 1) Magic.dottedLine(level, this.position().add(0.0, 0.3, 0.0), this.aim, 13.0, 0xFF6A10);
            if (this.attackTime == 1) this.play(ModSounds.FIRE_CHARGE, 1.4F, 0.7F);
            return;
        }
        if (this.attackTime < 28) {
            this.setStoryPose(POSE_PUNCH);
            Vec3 speed = this.aim.scale(1.25);
            this.setDeltaMovement(speed.x, Math.min(0.0, this.getDeltaMovement().y), speed.z);
            Vec3 c = this.position().add(0.0, 1.3, 0.0);
            level.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 16, 0.4, 0.5, 0.4, 0.05);
            if (this.attackTime == 18) this.play(ModSounds.FIRE_SHOOT, 1.6F, 0.7F);
            for (LivingEntity e : this.enemies(level, this.position().add(this.aim), 2.0, 2.6)) {
                if (!this.hit.add(e.getUUID())) continue;
                this.burn(level, e, Config.LORD_FIRE_DAMAGE.get() * 1.2, 4.0F);
                Magic.knockAway(e, this.aim, 1.3, 0.45);
                this.play(ModSounds.PUNCH_HIT, 1.2F, 0.9F);
            }
            if (this.horizontalCollision) this.attackTime = 28;
            return;
        }
        this.setDeltaMovement(this.getDeltaMovement().scale(0.4));
        if (this.attackTime > 40) this.endAttack(35);
    }

    /** Fire comes out of his arm. Run around him: he turns slowly. */
    private void tickBreath(ServerLevel level, LivingEntity enemy) {
        this.setStoryPose(POSE_BREATH);
        this.turnTo(enemy.getEyePosition(), this.attackTime < 14 ? 15.0F : 2.8F);
        if (this.attackTime == 1) this.play(ModSounds.FIRE_CHARGE, 1.4F, 0.9F);
        if (this.attackTime < 14) return;
        Vec3 look = Vec3.directionFromRotation(this.getXRot() * 0.6F, this.getYRot()), from = this.position().add(look.scale(1.2)).add(0.0, 1.5, 0.0);
        for (int i = 0; i < 12; i++) {
            Vec3 way = look.add(this.random.nextGaussian() * 0.13, this.random.nextGaussian() * 0.09, this.random.nextGaussian() * 0.13);
            level.sendParticles(ParticleTypes.FLAME, from.x, from.y, from.z, 0, way.x, way.y, way.z, 0.55); // count 0: it flies in this direction
        }
        if (this.attackTime % 6 == 2) this.play(ModSounds.FIRE_SHOOT, 0.7F, 1.4F);
        if (this.attackTime % 8 == 4) {
            for (LivingEntity e : this.enemies(level, this.position(), 8.0, 4.0)) {
                Vec3 to = e.getBoundingBox().getCenter().subtract(from);
                if (to.normalize().dot(look) < 0.86 && to.length() > 1.5 + e.getBbWidth() || !this.hasLineOfSight(e)) continue;
                this.burn(level, e, Config.LORD_FIRE_DAMAGE.get() * 0.4, 3.0F);
            }
        }
        if (this.attackTime > 54) this.endAttack(40);
    }

    /** He lifts his fire arm, and lava shoots out of the ground where you stand, five times. */
    private void tickRaise(ServerLevel level, LivingEntity enemy) {
        this.setStoryPose(POSE_RAISE);
        this.turnTo(enemy.getEyePosition(), 10.0F);
        if (this.attackTime == 1) this.play(ModSounds.SENTINEL_CHARGE, 1.0F, 1.3F);
        if (this.attackTime >= 12 && this.attackTime % 9 == 3 && this.combo < 5) {
            this.combo++;
            this.mark(level, enemy.position().add(this.combo % 2 == 0 ? Magic.flat(enemy.getDeltaMovement()).scale(2.0) : Vec3.ZERO));
        }
        if (this.attackTime > 62) this.endAttack(35);
    }

    private void mark(ServerLevel level, Vec3 at) {
        this.marks.add(Magic.floorUnder(level, at, 6));
        this.marks.add(new Vec3(this.time, 0.0, 0.0)); // when it was made
    }

    // ------------------------------------------------------------------ he holds you

    /** His fire hand grabs you, and then comes the sword. Hit him hard enough while he holds you, and he lets go. */
    private void tickStab(ServerLevel level, LivingEntity enemy) {
        int t = this.attackTime;
        if (t < 12) {
            this.setStoryPose(POSE_PUNCH_READY);
            this.turnTo(enemy.getEyePosition(), 16.0F);
            if (t == 1) this.play(ModSounds.GRAB_CATCH, 1.0F, 0.6F);
            if (this.distanceTo(enemy) > 2.0F) this.getNavigation().moveTo(enemy, 1.5);
            return;
        }
        if (t == 12) {
            this.getNavigation().stop();
            this.setStoryPose(POSE_GRAB);
            if (this.distanceTo(enemy) > 4.0F || !this.hasLineOfSight(enemy)) { // you got away
                this.endAttack(20);
                return;
            }
            if (enemy.isPassenger()) enemy.stopRiding();
            this.play(ModSounds.GRAB_CATCH, 1.6F, 0.8F);
            this.play(ModSounds.FIRE_SHOOT, 1.0F, 0.8F);
        }
        if (this.hurtWhileHolding >= Config.LORD_ESCAPE.get()) {
            this.play(ModSounds.STATUE_CRACK, 1.0F, 1.2F);
            Magic.knockAway(enemy, Magic.flat(enemy.position().subtract(this.position())), 0.6, 0.3);
            this.endAttack(45);
            return;
        }
        Vec3 look = Vec3.directionFromRotation(0.0F, this.getYRot());
        if (t < 48) {
            Vec3 place = this.position().add(look.scale(1.75)).add(0.0, 0.8, 0.0), way = place.subtract(enemy.position());
            Magic.drag(enemy, way.length() > 0.6 ? way.normalize().scale(0.6) : way);
            Vec3 neck = enemy.getEyePosition().subtract(0.0, 0.4, 0.0);
            level.sendParticles(ParticleTypes.FLAME, neck.x, neck.y, neck.z, 3, 0.2, 0.15, 0.2, 0.01);
            if (t % 12 == 0) this.burn(level, enemy, Config.LORD_FIRE_DAMAGE.get() * 0.1, 1.0F);
            if (t == 38) {
                this.setStoryPose(POSE_STAB_READY);
                this.play(ModSounds.FIST_CHARGE, 1.4F, 0.6F);
            }
            return;
        }
        if (t == 48) {
            this.setStoryPose(POSE_STAB);
            this.play(ModSounds.STEAL_STAB, 2.0F, 0.5F);
            if (this.distanceTo(enemy) < 4.5F) {
                Vec3 c = enemy.getBoundingBox().getCenter();
                level.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 40, 0.3, 0.4, 0.3, 0.4);
                level.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 40, 0.2, 0.3, 0.2, 0.12);
                this.cut(level, enemy, Config.LORD_STAB_DAMAGE.get());
                Magic.knockAway(enemy, look, 1.1, 0.4);
            }
        }
        if (t > 60) this.endAttack(40);
    }

    /** A rope of fire flies out of his hand. If it catches you, he pulls you to him, and he already holds the sword. */
    private void tickLeash(ServerLevel level, LivingEntity enemy) {
        int t = this.attackTime;
        Vec3 hand = this.fireHand().add(Vec3.directionFromRotation(0.0F, this.getYRot()).scale(0.8)), body = enemy.getBoundingBox().getCenter();
        this.turnTo(enemy.getEyePosition(), 14.0F);
        if (t < 16) {
            this.setStoryPose(POSE_PUNCH_READY);
            if (t == 1) this.play(ModSounds.FIRE_CHARGE, 1.4F, 1.3F);
            if (t % 3 == 0) Magic.dottedLine(level, hand, body.subtract(hand).normalize(), Math.min(22.0, body.distanceTo(hand)), 0xFF6A10);
            return;
        }
        if (t == 16) {
            this.setStoryPose(POSE_GRAB);
            this.play(ModSounds.STEAL_CHARGE, 1.6F, 0.7F);
            if (!this.hasLineOfSight(enemy) || this.distanceTo(enemy) > 24.0F) { // quickly behind a pillar
                this.endAttack(20);
                return;
            }
        }
        Vec3 way = body.subtract(hand);
        for (double d = 0.0; d < way.length(); d += 0.45) {
            Vec3 p = hand.add(way.normalize().scale(d)).add(0.0, Math.sin(d * 1.4 + t * 0.8) * 0.12, 0.0);
            level.sendParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
        if (this.hurtWhileHolding >= Config.LORD_ESCAPE.get()) {
            this.endAttack(40);
            return;
        }
        double distance = this.distanceTo(enemy);
        if (distance > 2.6) {
            Vec3 pull = this.position().subtract(enemy.position());
            Magic.drag(enemy, pull.normalize().scale(Math.min(0.95, 0.35 + (t - 16) * 0.05)).add(0.0, 0.06, 0.0));
            if (t % 10 == 0) this.burn(level, enemy, Config.LORD_FIRE_DAMAGE.get() * 0.1, 1.0F);
            if (t > 70) this.endAttack(20); // something is in the way
            return;
        }
        this.attack = STAB; // and now he has you
        this.beginAttack();
        this.attackTime = 11;
    }

    // ------------------------------------------------------------------ the fire shield

    /** Nothing gets through, and it burns everybody who comes close. At the end it bursts into a wave. */
    private void raiseFireShield() {
        this.shieldTime = Config.ticks(Config.LORD_SHIELD_SECONDS);
        this.shieldPause = this.shieldTime + 320;
        this.play(ModSounds.SHIELD_UP, 1.6F, 0.5F);
        this.play(ModSounds.FIRE_CHARGE, 1.4F, 0.6F);
    }

    private void tickFireShield(ServerLevel level) {
        this.shieldTime--;
        Vec3 c = this.position().add(0.0, 1.35, 0.0);
        for (int i = 0; i < 14; i++) { // a turning ball of fire
            double up = Math.sin(this.time * 0.13 + i * 0.9), a = this.time * 0.35 + i * Math.PI * 2.0 / 14.0, flat = Math.sqrt(1.0 - up * up) * 2.1;
            level.sendParticles(ParticleTypes.FLAME, c.x + Math.cos(a) * flat, c.y + up * 1.9, c.z + Math.sin(a) * flat, 1, 0.02, 0.02, 0.02, 0.0);
        }
        if (this.shieldTime % 10 == 0 && this.attack != STAB && this.attack != LEASH) {
            for (LivingEntity e : this.enemies(level, this.position(), 2.4, 3.0)) this.burn(level, e, Config.LORD_FIRE_DAMAGE.get() * 0.3, 2.0F);
        }
        if (this.shieldTime > 0) return;
        this.fires.add(new DarkFire.Wave(Magic.floorUnder(level, this.position()), 10.0));
        this.play(ModSounds.FIRE_EXPLODE, 1.6F, 0.8F);
    }

    // ------------------------------------------------------------------ sword and speed

    /** He turns like a storm and runs after you. */
    private void tickSpin(ServerLevel level, LivingEntity enemy) {
        int t = this.attackTime;
        if (t < 12) {
            this.setStoryPose(POSE_SLASH_READY);
            this.turnTo(enemy.getEyePosition(), 12.0F);
            if (t == 1) this.play(ModSounds.FIST_CHARGE, 1.4F, 0.5F);
            return;
        }
        this.setStoryPose(POSE_SPIN);
        Vec3 way = Magic.flat(enemy.position().subtract(this.position()));
        if (this.distanceTo(enemy) > 1.6F) this.setDeltaMovement(way.x * 0.36, this.getDeltaMovement().y, way.z * 0.36);
        this.setYRot(this.getYRot() + 52.0F);
        this.yHeadRot = this.getYRot();
        for (int i = 0; i < 4; i++) {
            double a = -t * 0.9 - i * 0.3, r = 3.0;
            level.sendParticles(ParticleTypes.FLAME, getX() + Math.cos(a) * r, getY() + 1.2, getZ() + Math.sin(a) * r, 1, 0.05, 0.05, 0.05, 0.0);
        }
        if (t % 4 == 0) this.play(ModSounds.STEAL_STAB, 0.8F, 0.9F);
        if (t % 9 == 0) {
            for (LivingEntity e : this.enemies(level, this.position(), 3.4, 2.6)) {
                if (this.cut(level, e, Config.LORD_SWORD_DAMAGE.get() * 0.7)) Magic.knockAway(e, Magic.flat(e.position().subtract(this.position())), 0.45, 0.25);
            }
        }
        if (t > 66) this.endAttack(45);
    }

    /** A jump high into the air. Where he lands, the ground breaks open. */
    private void tickLeap(ServerLevel level, LivingEntity enemy) {
        int t = this.attackTime;
        if (t < 12) {
            this.setStoryPose(POSE_KNEEL);
            this.turnTo(enemy.getEyePosition(), 16.0F);
            if (t == 1) this.play(ModSounds.SENTINEL_CHARGE, 1.0F, 1.2F);
            this.aim = Magic.floorUnder(level, enemy.position(), 14);
            if (this.aim.y > this.getY() + 5.0) this.aim = new Vec3(this.aim.x, this.getY(), this.aim.z);
            this.leapFrom = this.position();
            return;
        }
        if (t <= 30) {
            this.setStoryPose(POSE_LEAP);
            this.setNoGravity(true);
            double p = (t - 11) / 19.0;
            Vec3 next = this.leapFrom.add(this.aim.subtract(this.leapFrom).scale(p)).add(0.0, 4.0 * p * (1.0 - p) * 4.0, 0.0);
            this.setDeltaMovement(next.subtract(this.position()));
            this.resetFallDistance();
            if (t % 3 == 0) Magic.ring(level, this.aim, 4.0, ParticleTypes.FLAME, 30);
            level.sendParticles(ParticleTypes.FLAME, getX(), getY() + 0.8, getZ(), 8, 0.3, 0.4, 0.3, 0.02);
            return;
        }
        if (t == 31) {
            this.setNoGravity(false);
            this.setStoryPose(POSE_STAB);
            this.setDeltaMovement(0.0, -0.8, 0.0);
            Vec3 at = Magic.floorUnder(level, this.position(), 5);
            level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.4, at.z, 7, 1.6, 0.2, 1.6, 0.0);
            level.sendParticles(ParticleTypes.LAVA, at.x, at.y + 0.4, at.z, 40, 2.0, 0.2, 2.0, 0.0);
            this.play(ModSounds.SENTINEL_SLAM, 1.6F, 0.9F);
            for (LivingEntity e : this.enemies(level, at, 4.0, 2.5)) {
                this.burn(level, e, Config.LORD_FIRE_DAMAGE.get() * 1.5, 4.0F);
                Magic.knockAway(e, Magic.flat(e.position().subtract(at)), 0.9, 0.6);
            }
            this.fires.add(new DarkFire.Wave(at, 11.0));
            for (int i = 0; i < 5; i++) {
                double a = i * Math.PI * 0.4 + this.random.nextDouble();
                this.mark(level, at.add(Math.cos(a) * 6.0, 1.0, Math.sin(a) * 6.0));
            }
        }
        this.setDeltaMovement(this.getDeltaMovement().multiply(0.5, 1.0, 0.5));
        if (t > 48) this.endAttack(40);
    }

    /** Smoke, and he is behind you. Three times. */
    private void tickFlash(ServerLevel level, LivingEntity enemy) {
        int t = (this.attackTime - 1) % 20;
        if (t == 0) {
            Vec3 c = this.position().add(0.0, 1.2, 0.0);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 30, 0.4, 0.8, 0.4, 0.02);
            level.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 20, 0.4, 0.8, 0.4, 0.04);
            Vec3 behind = Magic.flat(enemy.getLookAngle()).scale(-(2.0 + enemy.getBbWidth() * 0.5));
            Vec3 at = Magic.floorUnder(level, enemy.position().add(behind).add(0.0, 0.3, 0.0), 5);
            if (Magic.isClear(level, enemy.getEyePosition(), at.add(0.0, 1.2, 0.0), this)) this.teleportTo(at.x, at.y, at.z);
            this.play(ModSounds.PORTAL_TRAVEL, 0.9F, 0.6F);
            this.setStoryPose(POSE_SLASH_READY);
        }
        if (t < 9) this.turnTo(enemy.getEyePosition(), 40.0F);
        if (t == 11) this.slash(level, 3.6, Config.LORD_SWORD_DAMAGE.get());
        if (t == 19 && ++this.combo >= 3) this.endAttack(35);
    }

    // ------------------------------------------------------------------ fire magic

    /** Meteors, waves, tornados, flying cuts, and the cage. See DarkFire. */
    private void tickMagic(ServerLevel level, LivingEntity enemy) {
        int t = this.attackTime;
        this.turnTo(enemy.getEyePosition(), 12.0F);
        Vec3 floor = Magic.floorUnder(level, this.position(), 4);
        if (t == 1) this.play(this.attack == BLADES ? ModSounds.FIST_CHARGE : ModSounds.FIRE_CHARGE, 1.5F, 0.6F);
        switch (this.attack) {
            case METEORS -> {
                this.setStoryPose(POSE_RAISE);
                if (t >= 12 && t <= 66 && t % 5 == 0) {
                    boolean onYou = t % 15 == 0;
                    Vec3 at = enemy.position().add(onYou ? Vec3.ZERO : new Vec3(this.random.nextGaussian() * 4.0, 1.0, this.random.nextGaussian() * 4.0));
                    this.fires.add(new DarkFire.Meteor(Magic.floorUnder(level, at, 7)));
                }
                if (t > 74) this.endAttack(30);
            }
            case WAVES -> {
                this.setStoryPose(t % 14 < 9 ? POSE_STAB_READY : POSE_STAB);
                if (t > 14 && t % 14 == 9) {
                    this.fires.add(new DarkFire.Wave(floor, 15.0));
                    this.play(ModSounds.SENTINEL_SLAM, 1.2F, 1.2F);
                    level.sendParticles(ParticleTypes.LAVA, floor.x, floor.y + 0.3, floor.z, 20, 0.8, 0.1, 0.8, 0.0);
                    if (++this.combo >= 4) this.endAttack(35);
                }
            }
            case TORNADO -> {
                this.setStoryPose(POSE_RAISE);
                if (t == 18) {
                    Vec3 side = Vec3.directionFromRotation(0.0F, this.getYRot() + 90.0F);
                    for (int i = -1; i <= 1; i += 2) this.fires.add(new DarkFire.Tornado(floor.add(side.scale(i * 2.5))));
                    this.play(ModSounds.FIRE_EXPLODE, 1.4F, 0.6F);
                }
                if (t > 28) this.endAttack(20); // and he goes on fighting while they are there
            }
            case BLADES -> {
                int step = t % 15;
                this.setStoryPose(step < 9 ? POSE_SLASH_READY : POSE_SLASH);
                if (step == 10) {
                    this.combo++;
                    float to = Magic.yRotOf(enemy.position().subtract(this.position()));
                    for (int i = -this.combo; i <= this.combo; i += 2) {
                        this.fires.add(new DarkFire.Blade(this.position().add(0.0, 1.2, 0.0), Vec3.directionFromRotation(0.0F, to + i * 9.0F)));
                    }
                    this.play(ModSounds.FIRE_SHOOT, 1.5F, 1.1F);
                }
                if (step == 14 && this.combo >= 4) this.endAttack(35);
            }
            default -> {
                this.setStoryPose(POSE_GRAB);
                if (t == 14) {
                    this.fires.add(new DarkFire.Cage(Magic.floorUnder(level, enemy.position(), 5)));
                    this.play(ModSounds.FIRE_SHOOT, 1.6F, 0.5F);
                }
                if (t > 34) this.endAttack(25);
            }
        }
    }

    /** Everything he has. Hide behind something, or run away as far as you can. */
    private void tickHellfire(ServerLevel level) {
        int t = this.attackTime;
        double reach = 17.0;
        Vec3 c = this.position().add(0.0, 1.6, 0.0);
        this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
        this.setStoryPose(t < 80 ? POSE_SHIELD : POSE_LEAP);
        if (t == 1) {
            this.say("lord.hellfire", 70);
            this.play(ModSounds.LAST_STAND, 1.8F, 0.5F);
        }
        if (t < 80) {
            if (t % 5 == 0) Magic.ring(level, Magic.floorUnder(level, this.position()), reach, ParticleTypes.FLAME, 90);
            for (int i = 0; i < 8; i++) { // all the fire around him flies into him
                double a = this.random.nextDouble() * Math.PI * 2.0, r = 5.0 * (1.0 - t % 20 / 20.0) + 0.6;
                level.sendParticles(ParticleTypes.FLAME, c.x + Math.cos(a) * r, c.y + this.random.nextGaussian() * 0.8, c.z + Math.sin(a) * r, 1, 0.0, 0.0, 0.0, 0.0);
            }
            if (t % 16 == 0) this.play(ModSounds.SENTINEL_CHARGE, 1.4F, 0.6F + t * 0.01F);
            return;
        }
        if (t == 80) {
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 6, 3.0, 1.0, 3.0, 0.0);
            level.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 500, 1.0, 0.8, 1.0, 0.9);
            for (double r = 3.0; r < reach; r += 3.0) Magic.ring(level, Magic.floorUnder(level, this.position()), r, ParticleTypes.EXPLOSION, (int) r);
            this.play(ModSounds.FIRE_EXPLODE, 4.0F, 0.4F);
            for (LivingEntity e : this.enemies(level, this.position(), reach, 9.0)) {
                if (!this.hasLineOfSight(e)) continue;
                this.burn(level, e, Config.LORD_HELLFIRE_DAMAGE.get(), 8.0F);
                Magic.knockAway(e, Magic.flat(e.position().subtract(this.position())), 1.6, 0.7);
            }
            this.hellfirePause = 6;
        }
        if (t > 100) this.endAttack(50);
    }

    /** One hit never does more than this. */
    private static final float MOST_DAMAGE = 50.0F;
    private static final int LAVA_WARNING = 22;

    private void tickLava(ServerLevel level) {
        for (int i = 0; i + 1 < this.marks.size(); i += 2) {
            Vec3 at = this.marks.get(i);
            int age = this.time - (int) this.marks.get(i + 1).x;
            if (age < LAVA_WARNING) {
                if (age % 4 == 0) Magic.ring(level, at, 2.2, ParticleTypes.FLAME, 22);
                if (age % 6 == 0) level.sendParticles(ParticleTypes.LAVA, at.x, at.y + 0.1, at.z, 4, 0.8, 0.0, 0.8, 0.0);
                continue;
            }
            for (int y = 0; y < 5; y++) level.sendParticles(ParticleTypes.FLAME, at.x, at.y + y * 0.8, at.z, 16, 0.6, 0.4, 0.6, 0.06);
            level.sendParticles(ParticleTypes.LAVA, at.x, at.y + 1.0, at.z, 24, 0.8, 1.0, 0.8, 0.0);
            ModSounds.play(level, at, ModSounds.FIRE_EXPLODE, 1.0F, 1.2F);
            for (LivingEntity e : this.enemies(level, at, 2.3, 4.0)) {
                this.burn(level, e, Config.LORD_FIRE_DAMAGE.get(), 4.0F);
                Magic.knockAway(e, Vec3.ZERO, 0.0, 0.75);
            }
            this.marks.remove(i + 1);
            this.marks.remove(i);
            i -= 2;
        }
    }

    // ------------------------------------------------------------------ he fights for you

    /** The nearest one who fights for a player in the arena, or null. */
    public static DarkLord inTheArena(ServerLevel level, Vec3 near) {
        DarkLord best = null;
        for (DarkLord lord : level.getEntitiesOfClass(DarkLord.class, Story.around(KingRealm.ARENA, 60.0), l -> l.part == COMPANION && l.isAlive())) {
            if (best == null || lord.position().distanceTo(near) < best.position().distanceTo(near)) best = lord;
        }
        return best;
    }

    /** His last scene, see FinalFight: he is exactly here now, does nothing by himself, and looks at this place. */
    public void act(Vec3 place, int pose, Vec3 look) {
        if (!this.acting) {
            this.acting = true;
            this.down = 0;
            this.attack = NONE;
            this.fires.clear();
            this.marks.clear();
            this.shieldTime = 0;
            this.getNavigation().stop();
            this.setNoGravity(true);
        }
        this.setDeltaMovement(Vec3.ZERO);
        this.setPos(place.x, place.y, place.z);
        this.resetFallDistance();
        this.turnTo(look, 60.0F);
        this.setStoryPose(pose);
    }

    /** The end of the Dark Lord. */
    public void fallInBattle(ServerLevel level) {
        Vec3 c = this.position().add(0.0, 1.2, 0.0);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 2, 0.5, 0.5, 0.5, 0.0);
        level.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 250, 0.4, 0.9, 0.4, 0.25);
        level.sendParticles(ParticleTypes.LAVA, c.x, c.y, c.z, 60, 0.5, 0.8, 0.5, 0.0);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 80, 0.5, 0.9, 0.5, 0.03);
        this.play(ModSounds.COLLAPSE, 3.0F, 0.6F);
        this.discard();
    }

    /** He has died in the last fight of the player who is here: his castle stays empty. */
    private boolean isDeadForThem(ServerLevel level) {
        ServerPlayer near = this.nearest(level, 60.0);
        return near != null && Story.isLordDead(near);
    }

    /** True if he is somebody's friend right now. */
    public boolean isFriend() { return this.part == COMPANION; }

    /** The last fight: he and his army are on your side. */
    private void tickFriendInBattle(ServerLevel level) {
        Vec3 way = this.position().subtract(KingRealm.ARENA); // he stays inside, no matter who has hit him
        double far = Math.sqrt(way.x * way.x + way.z * way.z), most = KingRealm.ARENA_SIZE - 2.0;
        if (far > most) this.setPos(KingRealm.ARENA.x + way.x / far * most, Math.max(this.getY(), KingRealm.FLOOR), KingRealm.ARENA.z + way.z / far * most);
        else if (this.getY() < KingRealm.FLOOR - 1) this.setPos(this.getX(), KingRealm.FLOOR, this.getZ());
        if (this.down > 0) { // even he needs a moment
            this.down--;
            this.setStoryPose(POSE_KNEEL);
            this.getNavigation().stop();
            this.setHealth(this.getHealth() + this.getMaxHealth() * 0.6F / 200.0F);
            return;
        }
        if (this.time % 20 == 0 && FinalFight.isBattle() && Config.LORD_SOLDIERS.get() > 0) {
            this.nextSoldiers -= 20;
            int missing = Config.LORD_SOLDIERS.get() - DarkSoldier.around(level, KingRealm.ARENA, 60.0).size();
            if (this.nextSoldiers <= 0 && missing > 0) {
                this.nextSoldiers = 500;
                this.say("lord.army_friend", 50);
                DarkSoldier.call(level, this.position(), missing, 2.0, 7.0);
            }
        }
        if (this.battle(level)) return;
        ServerPlayer near = this.nearest(level, 60.0);
        if (near != null) this.turnTo(near.getEyePosition(), 5.0F);
    }

    // ------------------------------------------------------------------ his castle

    private static final int CLEAN_HEIGHT = 36;

    /**
     * Some castles stand in basalt deltas, and the Nether has filled them with basalt and glowstone after they were built.
     * He throws all of it out, one layer per tick. (His castle has polished basalt, and normal basalt only below the floor.)
     */
    private void cleanUp(ServerLevel level) {
        int y = Mth.floor(this.home.y) + this.cleaned++;
        for (int x = Mth.floor(this.home.x) - 30; x <= this.home.x + 30; x++) {
            for (int z = Mth.floor(this.home.z) - 30; z <= this.home.z + 30; z++) {
                BlockPos pos = new BlockPos(x, y, z);
                BlockState state = level.getBlockState(pos);
                if (state.is(Blocks.BASALT) || state.is(Blocks.GLOWSTONE)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    // ------------------------------------------------------------------ he gives up

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, amount); // /kill and the void
        if (this.part == WAITING && source.getEntity() instanceof ServerPlayer player && CosmicWizard.canHit(player)) {
            this.asked.add(player.getUUID());
            this.startFight(level, player, false); // that is an answer too
        }
        if (this.acting) return false;
        if (this.part == COMPANION) { // only the King and his Wizards can hurt him, and he never dies here
            if (this.down > 0 || this.shieldTime > 0 || source.getEntity() == null || !CosmicWizard.isCosmic(source.getEntity())) return false;
            boolean hurt = super.hurtServer(level, source, Math.min(amount, MOST_DAMAGE * 0.5F));
            if (this.isAlive() && this.getHealth() < this.getMaxHealth() * 0.1F) this.fallDown();
            return hurt;
        }
        if (this.part != FIGHTING || !(source.getEntity() instanceof LivingEntity)) return false;
        if (this.shieldTime > 0) {
            if (source.getEntity() instanceof LivingEntity attacker && attacker.distanceTo(this) < 6.0F && attacker instanceof Player) this.burn(level, attacker, Config.LORD_FIRE_DAMAGE.get() * 0.3, 3.0F);
            this.play(ModSounds.SHIELD_HIT, 1.0F, 0.6F);
            return false;
        }
        boolean hurt = super.hurtServer(level, source, Math.min(amount, MOST_DAMAGE)); // one lucky hit isn't a fight
        if (hurt && (this.attack == STAB || this.attack == LEASH)) this.hurtWhileHolding += amount;
        if (this.part == FIGHTING && this.isAlive() && this.getHealth() <= this.getMaxHealth() * 0.2F) this.giveUp(level);
        return hurt;
    }

    /** Even the hardest hit doesn't kill him: he is needed later. */
    @Override
    public void die(DamageSource source) {
        if (this.part == COMPANION && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            this.setHealth(1.0F);
            this.fallDown();
            return;
        }
        if (this.part == FIGHTING && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && this.level() instanceof ServerLevel level) {
            this.setHealth(1.0F);
            this.giveUp(level);
            return;
        }
        super.die(source);
    }

    private void fallDown() {
        this.down = 200;
        this.attack = NONE;
        this.setNoGravity(false);
        this.play(ModSounds.COLLAPSE, 1.0F, 0.8F);
    }

    private void giveUp(ServerLevel level) {
        if (this.part == DEFEATED) return;
        this.setPart(DEFEATED);
        List<DarkSoldier> army = DarkSoldier.around(level, this.home, 50.0);
        for (int i = Config.LORD_SOLDIERS.get(); i < army.size(); i++) army.get(i).leave(level); // only his guards stay
        this.setTarget(null);
        this.setDeltaMovement(Vec3.ZERO);
        this.setStoryPose(POSE_KNEEL);
        this.say("lord.enough", 45);
        this.play(ModSounds.COLLAPSE, 1.2F, 0.7F);
        Vec3 c = this.position().add(0.0, 1.0, 0.0);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 40, 0.5, 0.7, 0.5, 0.03);
    }

    private void tickDefeated(ServerLevel level) {
        ServerPlayer player = this.partner != null && level.getEntity(this.partner) instanceof ServerPlayer p ? p : null;
        if (player != null) this.turnTo(player.getEyePosition(), 6.0F);
        if (this.time > 1200 || player == null && this.time > 200) { // nobody answers
            this.calmDown();
            return;
        }
        if (player == null || !player.isAlive()) return;
        if (!this.wantsHelp) {
            if (this.time == 50) this.ask(player, DIALOG_WHY);
            return;
        }
        if (this.time == 60) {
            this.setStoryPose(POSE_TALK);
            this.say("lord.help", 60);
        }
        if (this.time == 125) this.say("lord.compass", 100);
        if (this.time == 140) {
            Story.setStage(player, Math.max(Story.ALLIED, Story.stage(player)));
            Story.giveCompass(player);
            ModSounds.play(level, player.position(), ModSounds.VICTORY, 1.0F, 1.0F);
        }
        if (this.time == 230) {
            this.asked.add(player.getUUID());
            this.calmDown();
        }
    }

    // ------------------------------------------------------------------ away

    /** The compass was used next to him: he goes too. */
    public static void leaveWith(ServerLevel level, ServerPlayer player) {
        for (DarkLord lord : level.getEntitiesOfClass(DarkLord.class, Story.around(player.position(), 40.0), l -> l.part == WAITING)) {
            Vec3 c = lord.position().add(0.0, 1.2, 0.0);
            level.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 80, 0.4, 0.9, 0.4, 0.08);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 30, 0.4, 0.9, 0.4, 0.03);
            lord.play(ModSounds.PORTAL_TRAVEL, 1.0F, 0.7F);
            lord.setPart(AWAY);
        }
    }

    /** Somebody who still needs him is here, or his friend is back: he has returned. */
    private void tickAway(ServerLevel level) {
        if (this.time < 200 || this.time % 20 != 0) return;
        ServerPlayer near = this.nearest(level, 40.0);
        if (near == null || this.isDeadForThem(level)) return;
        Vec3 c = this.position().add(0.0, 1.2, 0.0);
        level.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 80, 0.4, 0.9, 0.4, 0.08);
        this.calmDown();
    }

    // ------------------------------------------------------------------ on the way to the King

    public static DarkLord companionOf(ServerLevel level, ServerPlayer player) {
        List<DarkLord> found = level.getEntitiesOfClass(DarkLord.class, Story.around(player.position(), 96.0), l -> l.part == COMPANION && player.getUUID().equals(l.partner));
        return found.isEmpty() ? null : found.get(0);
    }

    /** Called twice a second as long as this player is in the empire: the Dark Lord is with him. */
    public static void accompany(ServerLevel level, ServerPlayer player) {
        if (companionOf(level, player) != null) return;
        DarkLord lord = new DarkLord(CosmicWizardMod.DARK_LORD.get(), level);
        Vec3 side = Vec3.directionFromRotation(0.0F, player.getYRot() + 90.0F);
        Vec3 at = Magic.floorUnder(level, player.position().add(side.scale(1.8)), 4);
        lord.snapTo(at.x, at.y, at.z, player.getYRot(), 0.0F);
        lord.part = COMPANION;
        lord.partner = player.getUUID();
        lord.home = at;
        lord.setHealthTo(Config.LORD_HEALTH.get());
        lord.lonely = -40; // he waits a moment before he starts to talk
        level.addFreshEntity(lord);
        level.sendParticles(ParticleTypes.FLAME, at.x, at.y + 1.2, at.z, 60, 0.4, 0.9, 0.4, 0.06);
    }

    void meetTheKing() {
        this.meeting = true;
        this.time = 0;
    }

    void threaten() { this.setStoryPose(POSE_POINT); }

    private void tickCompanion(ServerLevel level) {
        if (!(this.partner != null && level.getEntity(this.partner) instanceof ServerPlayer player) || player.isSpectator()) {
            if (++this.lonely > 60) this.discard(); // he goes when you go
            return;
        }
        if (this.lonely > 0) this.lonely = 0;
        if (this.acting) {
            if (!FinalFight.isRunning()) this.discard(); // the scene was interrupted, a new one comes with the player
            return;
        }
        if (KingRealm.isInArena(this.position()) && FinalFight.isRunning()) {
            this.meeting = false;
            this.tickFriendInBattle(level);
            return;
        }
        if (this.meeting) {
            List<KingWizard> kings = KingWizard.near(level, KingRealm.THRONE, 16.0);
            if (kings.isEmpty() || Story.stage(player) == Story.ALLIED && player.distanceTo(this) > 70.0F) {
                this.meeting = false;
                return;
            }
            Vec3 place = KingRealm.THRONE.add(-2.0, -4.0, 9.0);
            if (this.position().distanceTo(place) > 1.2 && this.time < 120) {
                if (this.time % 5 == 1) this.getNavigation().moveTo(place.x, place.y, place.z, 1.0);
                if (this.time == 119) this.setPos(place.x, place.y, place.z);
            } else {
                this.getNavigation().stop();
                this.turnTo(kings.get(0).getEyePosition(), 10.0F);
            }
            return;
        }
        if (Story.stage(player) == Story.MET && player.position().distanceTo(KingRealm.THRONE) < 26.0) { // the two stare at each other
            this.meeting = true;
            this.time = 0;
            this.setStoryPose(POSE_POINT);
            return;
        }
        this.setStoryPose(this.isTalking() ? POSE_TALK : POSE_IDLE);
        double distance = this.distanceTo(player);
        if (distance > 22.0) { // you are faster than him, or you have jumped down somewhere
            if (player.onGround()) {
                Vec3 back = player.position().subtract(Magic.flat(player.getLookAngle()).scale(2.0));
                Vec3 at = Magic.floorUnder(level, back, 3);
                this.setPos(at.x, at.y, at.z);
                if (!level.noCollision(this)) this.setPos(player.getX(), player.getY(), player.getZ());
            }
        } else if (distance > 3.5) {
            if (this.time % 5 == 0) this.getNavigation().moveTo(player, distance > 8.0 ? 1.5 : 1.1);
        } else {
            this.getNavigation().stop();
            this.turnTo(player.getEyePosition(), 8.0F);
        }
        this.talkOnTheWay(player);
    }

    /** What the King Wizard has done to him. Every player hears it once, even if he takes a break. */
    private void talkOnTheWay(ServerPlayer player) {
        if (this.lonely < 0) {
            this.lonely++;
            return;
        }
        if (this.isTalking() || Story.stage(player) != Story.ALLIED) return;
        int line = Story.wayLine(player) + 1;
        if (line > WAY_LINES) return;
        Story.setWayLine(player, line);
        this.say("way." + line, 100);
        this.lonely = -110; // a short break after every line
    }

    // ------------------------------------------------------------------ basics

    @Override
    public void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("LordPart", this.part);
        out.putInt("LordCleaned", this.cleaned);
        if (this.home != null) {
            out.putDouble("LordHomeX", this.home.x);
            out.putDouble("LordHomeY", this.home.y);
            out.putDouble("LordHomeZ", this.home.z);
        }
    }

    @Override
    public void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        this.cleaned = in.getIntOr("LordCleaned", 0);
        AttributeInstance armor = this.getAttribute(Attributes.ARMOR), speed = this.getAttribute(Attributes.MOVEMENT_SPEED); // from version 2.0.0
        if (armor != null) armor.setBaseValue(14.0);
        if (speed != null) speed.setBaseValue(0.33);
        this.setHealthTo(Config.LORD_HEALTH.get());
        int saved = in.getIntOr("LordPart", WAITING);
        this.leftOver = saved == COMPANION; // Story calls a new one
        this.part = saved == AWAY ? AWAY : WAITING; // a fight starts from the beginning
        double y = in.getDoubleOr("LordHomeY", -9999.0);
        if (y > -9000.0) {
            this.home = new Vec3(in.getDoubleOr("LordHomeX", 0.0), y, in.getDoubleOr("LordHomeZ", 0.0));
            if (this.part == WAITING) this.setHealth(this.getMaxHealth());
        }
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossBar.removePlayer(player);
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        this.bossBar.removeAllPlayers();
        super.remove(reason);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.STATUE_HURT.get(); }

    @Override
    protected SoundEvent getDeathSound() { return ModSounds.SENTINEL_DEATH.get(); }
}
