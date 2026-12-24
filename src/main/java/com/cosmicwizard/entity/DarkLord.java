package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModDamage;
import com.cosmicwizard.ModSounds;
import com.cosmicwizard.network.AnswerPacket;
import com.cosmicwizard.network.DialogPacket;
import com.cosmicwizard.network.Network;
import com.cosmicwizard.story.KingRealm;
import com.cosmicwizard.story.Story;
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
 *  FIGHTING   sword combo, fire punch, fire breath, and lava that shoots out of the ground
 *  DEFEATED   he is on his knee: he helps you, or he asks why you are doing this ({@link #DIALOG_WHY})
 *  AWAY       he is with somebody at the King's castle. He comes back when a player needs him
 *  COMPANION  the one who walks with you in the King's empire. {@link Story} calls him, and he is never saved
 */
public class DarkLord extends StoryMob {
    public static final int POSE_IDLE = 0, POSE_SLASH_READY = 1, POSE_SLASH = 2, POSE_PUNCH_READY = 3, POSE_PUNCH = 4,
            POSE_RAISE = 5, POSE_BREATH = 6, POSE_KNEEL = 7, POSE_TALK = 8, POSE_POINT = 9;
    /** "Who are you and what do you want?" and "Why are you doing this?" */
    public static final int DIALOG_WHO = 1, DIALOG_WHY = 2;

    private static final int WAITING = 0, FIGHTING = 1, DEFEATED = 2, AWAY = 3, COMPANION = 4;
    private static final int NONE = 0, SLASH = 1, PUNCH = 2, BREATH = 3, LAVA = 4;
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

    public DarkLord(EntityType<? extends DarkLord> type, Level level) {
        super(type, level);
        this.bossBar = new ServerBossEvent(Mth.createInsecureUUID(this.random), Component.translatable("entity.cosmicwizard.dark_lord"),
                BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 400.0).add(Attributes.ARMOR, 10.0).add(Attributes.ATTACK_DAMAGE, 15.0)
                .add(Attributes.MOVEMENT_SPEED, 0.31).add(Attributes.FOLLOW_RANGE, 48.0).add(Attributes.KNOCKBACK_RESISTANCE, 0.9)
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
        if (this.time % 10 != 0) return;
        this.asked.removeIf(id -> !(level.getEntity(id) instanceof ServerPlayer p) || p.distanceTo(this) > 26.0F);
        if (near != null && near.distanceTo(this) < 10.0F && !this.asked.contains(near.getUUID()) && this.hasLineOfSight(near)) this.greet(near);
    }

    private void greet(ServerPlayer player) {
        this.asked.add(player.getUUID());
        if (Story.stage(player) >= Story.ALLIED) {
            this.say("lord.ready", 80);
            this.giveCompass(player);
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

    private void giveCompass(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).is(CosmicWizardMod.KING_COMPASS.get())) return; // he still has one
        }
        Story.give(player, new ItemStack(CosmicWizardMod.KING_COMPASS.get()));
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

    private ServerPlayer findEnemy(ServerLevel level) {
        if (this.partner != null && level.getEntity(this.partner) instanceof ServerPlayer p && CosmicWizard.canHit(p) && p.distanceTo(this) < 40.0F) return p;
        ServerPlayer best = null;
        for (ServerPlayer p : level.players()) {
            if (CosmicWizard.canHit(p) && p.distanceTo(this) < 30.0F && (best == null || p.distanceTo(this) < best.distanceTo(this))) best = p;
        }
        return best;
    }

    private void tickFight(ServerLevel level) {
        if (this.time % 10 == 0) {
            for (ServerPlayer p : level.players()) {
                if (p.distanceTo(this) < 48.0F) this.bossBar.addPlayer(p);
                else this.bossBar.removePlayer(p);
            }
        }
        this.bossBar.setProgress(this.getHealth() / this.getMaxHealth());
        this.tickLava(level);
        ServerPlayer enemy = this.findEnemy(level);
        this.setTarget(enemy);
        if (enemy == null) {
            this.setStoryPose(POSE_IDLE);
            this.attack = NONE;
            this.getNavigation().stop();
            if (++this.lonely > 100) { // you are dead, or far away
                this.say("lord.weak", 80);
                this.asked.clear();
                this.calmDown();
            }
            return;
        }
        this.lonely = 0;
        double distance = this.distanceTo(enemy);
        if (this.attack == NONE) {
            this.turnTo(enemy.getEyePosition(), 14.0F);
            this.setStoryPose(POSE_IDLE);
            if (distance > 2.4) {
                if (this.time % 4 == 0) this.getNavigation().moveTo(enemy, 1.15);
            } else {
                this.getNavigation().stop();
            }
            if (--this.pause <= 0) this.pickAttack(distance);
            return;
        }
        this.attackTime++;
        switch (this.attack) {
            case SLASH -> this.tickSlash(level, enemy);
            case PUNCH -> this.tickPunch(level, enemy);
            case BREATH -> this.tickBreath(level, enemy);
            default -> this.tickRaise(level, enemy);
        }
    }

    private void pickAttack(double distance) {
        int dice = this.random.nextInt(100);
        if (distance < 4.0) this.attack = dice < 60 ? SLASH : dice < 80 ? BREATH : LAVA;
        else if (distance < 14.0) this.attack = dice < 45 ? PUNCH : dice < 75 ? LAVA : BREATH;
        else this.attack = dice < 60 ? LAVA : PUNCH;
        if (this.attack == BREATH && distance > 8.0) this.attack = PUNCH;
        this.attackTime = 0;
        this.combo = 0;
        this.hit.clear();
        this.getNavigation().stop();
    }

    private void endAttack(int pause) {
        this.attack = NONE;
        this.setStoryPose(POSE_IDLE);
        this.pause = this.getHealth() < this.getMaxHealth() * 0.5F ? pause * 2 / 3 : pause; // faster when he gets angry
    }

    /** Three hits with the sword. A shield blocks them. */
    private void tickSlash(ServerLevel level, ServerPlayer enemy) {
        int t = this.attackTime % 16;
        if (t < 9) {
            this.setStoryPose(POSE_SLASH_READY);
            this.turnTo(enemy.getEyePosition(), 12.0F);
            if (this.distanceTo(enemy) > 2.2F) this.getNavigation().moveTo(enemy, 1.35);
            if (t == 5) this.play(ModSounds.FIST_CHARGE, 0.8F, 0.7F);
            return;
        }
        if (t == 9) {
            this.getNavigation().stop();
            this.setStoryPose(POSE_SLASH);
            this.play(ModSounds.STEAL_STAB, 1.2F, 0.7F);
            Vec3 look = Vec3.directionFromRotation(0.0F, this.getYRot()), c = this.position().add(look.scale(1.8)).add(0.0, 1.4, 0.0);
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 2, 0.4, 0.2, 0.4, 0.0);
            level.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 14, 0.7, 0.2, 0.7, 0.03);
            for (LivingEntity e : Magic.near(level, this.position(), 3.9, 3.0)) {
                if (e == this || Magic.flat(e.position().subtract(this.position())).dot(look) < 0.3) continue;
                if (Magic.hitAgain(level, e, this.damageSources().mobAttack(this), Config.LORD_SWORD_DAMAGE.get())) Magic.knockAway(e, look, 0.7, 0.25);
            }
        }
        if (t == 15 && (++this.combo >= 3 || this.distanceTo(enemy) > 7.0F)) this.endAttack(35);
    }

    /** A line of fire shows where he will go, then he flies at you with his burning fist. */
    private void tickPunch(ServerLevel level, ServerPlayer enemy) {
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
            for (LivingEntity e : Magic.near(level, this.position().add(this.aim), 2.0, 2.6)) {
                if (e == this || !this.hit.add(e.getUUID())) continue;
                if (Magic.hitAgain(level, e, ModDamage.source(level, ModDamage.LAVA, this, this), Config.LORD_FIRE_DAMAGE.get())) e.igniteForSeconds(4.0F);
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
    private void tickBreath(ServerLevel level, ServerPlayer enemy) {
        this.setStoryPose(POSE_BREATH);
        this.turnTo(enemy.getEyePosition(), this.attackTime < 14 ? 15.0F : 2.6F);
        if (this.attackTime == 1) this.play(ModSounds.FIRE_CHARGE, 1.4F, 0.9F);
        if (this.attackTime < 14) return;
        Vec3 look = Vec3.directionFromRotation(this.getXRot() * 0.6F, this.getYRot()), from = this.position().add(look.scale(1.2)).add(0.0, 1.5, 0.0);
        for (int i = 0; i < 12; i++) {
            Vec3 way = look.add(this.random.nextGaussian() * 0.13, this.random.nextGaussian() * 0.09, this.random.nextGaussian() * 0.13);
            level.sendParticles(ParticleTypes.FLAME, from.x, from.y, from.z, 0, way.x, way.y, way.z, 0.55); // count 0: it flies in this direction
        }
        if (this.attackTime % 6 == 2) this.play(ModSounds.FIRE_SHOOT, 0.7F, 1.4F);
        if (this.attackTime % 8 == 4) {
            for (LivingEntity e : Magic.near(level, this.position(), 8.0, 4.0)) {
                Vec3 to = e.getBoundingBox().getCenter().subtract(from);
                if (e == this || to.normalize().dot(look) < 0.86 && to.length() > 1.5 || !this.hasLineOfSight(e)) continue;
                if (Magic.hitAgain(level, e, ModDamage.source(level, ModDamage.LAVA, this, this), Config.LORD_FIRE_DAMAGE.get() / 3.0)) e.igniteForSeconds(3.0F);
            }
        }
        if (this.attackTime > 54) this.endAttack(40);
    }

    /** He lifts his fire arm, and lava shoots out of the ground where you stand, five times. */
    private void tickRaise(ServerLevel level, ServerPlayer enemy) {
        this.setStoryPose(POSE_RAISE);
        this.turnTo(enemy.getEyePosition(), 10.0F);
        if (this.attackTime == 1) this.play(ModSounds.SENTINEL_CHARGE, 1.0F, 1.3F);
        if (this.attackTime >= 12 && this.attackTime % 9 == 3 && this.combo < 5) {
            this.combo++;
            Vec3 at = enemy.position().add(this.combo % 2 == 0 ? Magic.flat(enemy.getDeltaMovement()).scale(2.0) : Vec3.ZERO);
            this.marks.add(Magic.floorUnder(level, at, 6));
            this.marks.add(new Vec3(this.time, 0.0, 0.0)); // when it was made
        }
        if (this.attackTime > 62) this.endAttack(35);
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
            for (LivingEntity e : Magic.near(level, at, 2.3, 4.0)) {
                if (e == this) continue;
                if (Magic.hitAgain(level, e, ModDamage.source(level, ModDamage.LAVA, this, this), Config.LORD_FIRE_DAMAGE.get())) e.igniteForSeconds(4.0F);
                Magic.knockAway(e, Vec3.ZERO, 0.0, 0.75);
            }
            this.marks.remove(i + 1);
            this.marks.remove(i);
            i -= 2;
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
        if (this.part != FIGHTING || !(source.getEntity() instanceof LivingEntity)) return false;
        boolean hurt = super.hurtServer(level, source, Math.min(amount, MOST_DAMAGE)); // one lucky hit isn't a fight
        if (this.part == FIGHTING && this.isAlive() && this.getHealth() <= this.getMaxHealth() * 0.2F) this.giveUp(level);
        return hurt;
    }

    /** Even the hardest hit doesn't kill him: he is needed later. */
    @Override
    public void die(DamageSource source) {
        if (this.part == FIGHTING && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && this.level() instanceof ServerLevel level) {
            this.setHealth(1.0F);
            this.giveUp(level);
            return;
        }
        super.die(source);
    }

    private void giveUp(ServerLevel level) {
        if (this.part == DEFEATED) return;
        this.setPart(DEFEATED);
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
            this.giveCompass(player);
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
        if (near == null) return;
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
        if (Story.stage(player) >= Story.MET && player.position().distanceTo(KingRealm.THRONE) < 26.0) { // the two stare at each other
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
        if (this.home != null) {
            out.putDouble("LordHomeX", this.home.x);
            out.putDouble("LordHomeY", this.home.y);
            out.putDouble("LordHomeZ", this.home.z);
        }
    }

    @Override
    public void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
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
