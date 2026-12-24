package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModSounds;
import com.cosmicwizard.story.FinalFight;
import com.cosmicwizard.story.KingRealm;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The King Wizard in the last fight, and the six strongest Wizards he calls. All of them can do what The Cosmic Soul
 * Wizard can do (except for the Power and the Space Wizard, who fight in their own way), and more:
 *
 *  KING       shockwaves, a rain of fireballs, a storm of stars
 *  UNIVERSAL  the same, much stronger, and also turning beams and a black hole
 *  SOUL       calls stone Wizards
 *  POWER      no magic, he can't even fly. But his punch does 100 damage
 *  TIME       turns back time: brings you back to where you were, and the others back to life (see story/FinalFight)
 *  MAGIC      all of the magic, with almost no pause
 *  REALITY    takes your armor away for two seconds. And when he glows, your hits hurt you and not him
 *  SPACE      is somewhere else every 0.1 seconds, and hits you
 *
 * Nobody here is saved with the world. {@link FinalFight} calls them and decides what comes next.
 */
public class RoyalWizard extends CosmicWizard {
    public enum Kind {
        KING(1.4, 0.45, 0xE3A8FF, BossEvent.BossBarColor.PURPLE),
        UNIVERSAL(2.1, 0.3, 0xFFFFFF, BossEvent.BossBarColor.WHITE),
        SOUL(1.3, 1.2, 0xFFD85A, BossEvent.BossBarColor.YELLOW),
        POWER(1.7, 1.0, 0xFF5040, BossEvent.BossBarColor.RED),
        TIME(1.25, 1.5, 0x50E8B0, BossEvent.BossBarColor.GREEN),
        MAGIC(1.25, 0.6, 0x6080FF, BossEvent.BossBarColor.BLUE),
        REALITY(1.25, 1.5, 0xFF70D0, BossEvent.BossBarColor.PINK),
        SPACE(1.2, 1.0, 0x9060FF, BossEvent.BossBarColor.PURPLE);

        final double size, pause;
        /** The color of his dust and of his name. */
        public final int color;
        final BossEvent.BossBarColor bar;

        Kind(double size, double pause, int color, BossEvent.BossBarColor bar) {
            this.size = size;
            this.pause = pause;
            this.color = color;
            this.bar = bar;
        }

        public String key() { return this.name().toLowerCase(java.util.Locale.ROOT); }
    }

    private enum Own { WAVES, METEORS, STORM, BEAMS, HOLE, REWIND, STRIP, CALL }

    private static final EntityDataAccessor<Integer> DATA_KIND = SynchedEntityData.defineId(RoyalWizard.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_MIRROR = SynchedEntityData.defineId(RoyalWizard.class, EntityDataSerializers.BOOLEAN);
    /** One hit never does more than this. */
    private static final float MOST_DAMAGE = 60.0F;

    private double limit;            // his health can't go below this part of it. Then FinalFight decides
    private boolean scene;           // he only talks and watches, nobody can hurt him
    private Vec3 scenePlace;
    private LivingEntity sceneLook;  // whom he looks at, null = the nearest player
    private Own own, lastOwn;
    private Vec3 spot;
    private double angle;
    private int mirrorTime;
    private final List<Vec3> past = new ArrayList<>(); // where his target was
    // Power and Space Wizard
    private int step, rest = 40;
    private boolean leaping;
    private Vec3 aim = Vec3.ZERO;

    public RoyalWizard(EntityType<? extends RoyalWizard> type, Level level) {
        super(type, level);
        this.xpReward = 0;
        this.setPhase(PHASE_TWO);
        this.setKind(Kind.KING);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return CosmicWizard.createAttributes().add(Attributes.SCALE, 1.4).add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_KIND, 0);
        builder.define(DATA_MIRROR, false);
    }

    /** Puts one into the world. He only watches until {@link #fight}. */
    public static RoyalWizard appear(ServerLevel level, Kind kind, Vec3 place, Vec3 lookAt) {
        RoyalWizard wizard = new RoyalWizard(CosmicWizardMod.ROYAL_WIZARD.get(), level);
        wizard.setKind(kind);
        wizard.snapTo(place.x, place.y, place.z, Magic.yRotOf(lookAt.subtract(place)), 0.0F);
        wizard.yHeadRot = wizard.yBodyRot = wizard.getYRot();
        wizard.setOrigin(level, KingRealm.ARENA);
        wizard.home = KingRealm.ARENA;
        wizard.watch(place);
        level.addFreshEntity(wizard);
        wizard.cloud(level, 70);
        wizard.sound(ModSounds.PORTAL_TRAVEL, 1.6F, 0.7F);
        return wizard;
    }

    // ================================================================== who he is

    public Kind kind() { return Kind.values()[Mth.clamp(this.entityData.get(DATA_KIND), 0, Kind.values().length - 1)]; }

    public void setKind(Kind kind) {
        this.entityData.set(DATA_KIND, kind.ordinal());
        this.setBase(Attributes.SCALE, kind.size);
        this.applyStats();
        this.setNoGravity(kind != Kind.POWER);
        this.setHealth(this.getMaxHealth());
        this.styleBossBar();
        this.refreshDimensions();
    }

    /** So much stronger are his attacks. */
    public double power() {
        return switch (this.kind()) {
            case KING -> Config.KING_POWER.get();
            case UNIVERSAL -> Config.UNIVERSAL_POWER.get();
            case POWER, SPACE -> 1.0; // their hits have their own numbers
            default -> Config.SIX_POWER.get();
        };
    }

    @Override
    boolean isSoul() { return true; } // no finale, no broken staff

    @Override
    int firstPhase() { return PHASE_TWO; }

    @Override
    double healthInPhaseTwo() {
        return switch (this.kind()) {
            case KING -> Config.KING_HEALTH.get();
            case UNIVERSAL -> Config.UNIVERSAL_HEALTH.get();
            default -> Config.SIX_HEALTH.get();
        };
    }

    @Override
    BossEvent.BossBarColor barColorInPhaseTwo() { return this.kind().bar; }

    @Override
    int pauseAfter(int pause) { return (int) Math.round(super.pauseAfter(pause) * this.kind().pause); }

    @Override
    protected Component getTypeName() { return Component.translatable("entity.cosmicwizard.royal_wizard." + this.kind().key()); }

    @Override
    boolean mayPunchAway() { return false; } // nobody leaves the arena

    @Override
    boolean mayStandUpAgain() { return false; }

    @Override
    boolean usesShield() { return !this.scene && this.kind() != Kind.POWER && this.kind() != Kind.SPACE && this.kind() != Kind.REALITY && super.usesShield(); }

    @Override
    boolean isAwayFromHome(ServerLevel here) { return false; } // FinalFight looks after that

    public boolean isMirror() { return this.entityData.get(DATA_MIRROR); }

    // ================================================================== what FinalFight does with him

    /** He floats at this place and only watches. */
    public void watch(Vec3 place) {
        this.scene = true;
        this.scenePlace = place;
        this.sceneLook = null;
        if (this.level() instanceof ServerLevel level && this.attack != Attack.NONE) this.stopEverything(level);
        this.setWizardPose(this.restPose());
    }

    /** The fight begins or goes on. part = he can't lose more than this before FinalFight wants it, 0 = he can die. */
    public void fight(ServerLevel level, double part) {
        this.scene = false;
        this.limit = part;
        this.setNoGravity(this.kind() != Kind.POWER); // the Power Wizard can't fly
        ServerPlayer enemy = null;
        for (ServerPlayer player : level.players()) {
            if (canHit(player) && (enemy == null || this.distanceToSqr(player) < this.distanceToSqr(enemy))) enemy = player;
        }
        if (enemy != null) this.startFight(level, enemy);
        this.home = KingRealm.ARENA;
    }

    /** For a scene: he is exactly here now, and looks at somebody. */
    public void act(Vec3 place, int pose, LivingEntity look) {
        this.scenePlace = place;
        this.sceneLook = look;
        this.setDeltaMovement(Vec3.ZERO);
        this.setPos(place.x, place.y, place.z);
        this.setWizardPose(pose);
    }

    public boolean isWatching() { return this.scene; }

    /** His health has reached the limit. */
    public boolean isAtLimit() { return this.getHealth() <= Math.max(1.0, this.getMaxHealth() * this.limit) + 0.01; }

    public void pose(int pose) { this.setWizardPose(pose); }

    public void cloud(ServerLevel level, int count) {
        Vec3 c = this.getBoundingBox().getCenter();
        double size = this.kind().size * 0.5;
        level.sendParticles(Magic.dust(this.kind().color, 2.0F), c.x, c.y, c.z, count, size, size * 1.4, size, 0.0);
        level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, count / 2, size, size, size, 0.12);
    }

    /** He turns into the Universal King Wizard. */
    public void becomeUniversal(ServerLevel level) {
        this.setKind(Kind.UNIVERSAL);
        this.burst(level);
        this.cloud(level, 200);
        this.sound(ModSounds.TRANSFORM, 4.0F, 0.6F);
    }

    /** Whatever he has stolen goes back to its owner. */
    public void returnWeapon(ServerLevel level) { this.giveBack(level); }

    public void swirl(ServerLevel level, int time) { this.cosmicSwirl(level, time * 2, 2.4, 3.6, 7); }

    private void stopEverything(ServerLevel level) {
        this.dropEverything(level);
        this.finish(20);
        this.leaping = false;
        this.step = 0;
        this.noPhysics = false;
        this.setNoGravity(this.kind() != Kind.POWER);
    }

    // ================================================================== every tick

    @Override
    boolean tickFirst(ServerLevel level) {
        if (this.scene) {
            this.tickScene(level);
            return true;
        }
        Kind kind = this.kind();
        if (this.tickCount % 2 == 0) {
            Vec3 c = this.getBoundingBox().getCenter();
            level.sendParticles(Magic.dust(kind.color, 1.3F), c.x, c.y, c.z, kind == Kind.UNIVERSAL ? 6 : 2, 0.5, 0.8, 0.5, 0.0);
        }
        if (kind == Kind.REALITY) this.tickMirror(level);
        if (this.getTarget() != null) {
            this.past.add(this.getTarget().position());
            if (this.past.size() > 70) this.past.remove(0);
        }
        if (kind != Kind.POWER && kind != Kind.SPACE) return false;
        if (this.tickCount % 10 == 0) this.refreshBossBarPlayers(level);
        this.bossBar.setProgress(this.getHealth() / this.getMaxHealth());
        LivingEntity target = this.findTarget(level);
        this.setTarget(target);
        if (target == null) {
            this.setDeltaMovement(this.getDeltaMovement().multiply(0.5, 1.0, 0.5));
            return true;
        }
        if (kind == Kind.POWER) this.tickPower(level, target);
        else this.tickSpace(level, target);
        return true;
    }

    /** Magic, Space and Soul fight against the Dark Lord. Power, Time and Reality (and the King) come for you. */
    @Override
    LivingEntity findTarget(ServerLevel level) {
        Kind kind = this.kind();
        if (kind == Kind.MAGIC || kind == Kind.SPACE || kind == Kind.SOUL) {
            DarkLord lord = DarkLord.inTheArena(level, this.position());
            if (lord != null) {
                if (this.getTarget() != lord) this.setTarget(lord);
                return lord;
            }
        }
        return kind == Kind.POWER || kind == Kind.SPACE ? this.nearest(level) : super.findTarget(level);
    }

    private LivingEntity nearest(ServerLevel level) {
        ServerPlayer best = null;
        for (ServerPlayer player : level.players()) {
            if (canHit(player) && player.distanceTo(this) < 90.0F && (best == null || player.distanceTo(this) < best.distanceTo(this))) best = player;
        }
        return best;
    }

    private void tickScene(ServerLevel level) {
        if (this.tickCount % 10 == 0) this.refreshBossBarPlayers(level);
        this.bossBar.setProgress(Mth.clamp(this.getHealth() / this.getMaxHealth(), 0.0F, 1.0F));
        this.setNoGravity(true);
        this.flyTo(this.scenePlace.add(0.0, Math.sin(this.tickCount * 0.07) * 0.2, 0.0), 0.8);
        LivingEntity player = this.sceneLook != null && !this.sceneLook.isRemoved() ? this.sceneLook : this.nearest(level);
        if (player != null) this.face(player);
    }

    @Override
    void addTickets(Lottery lottery, ServerLevel level, LivingEntity target) {
        lottery.add(Attack.OWN, switch (this.kind()) {
            case KING -> 16;
            case UNIVERSAL -> 26;
            case MAGIC -> 24;
            case SOUL -> 6;
            default -> 14;
        }, true);
    }

    private Own pick(ServerLevel level) {
        List<Own> tickets = new ArrayList<>();
        switch (this.kind()) {
            case KING -> tickets.addAll(List.of(Own.WAVES, Own.METEORS, Own.STORM));
            case UNIVERSAL -> tickets.addAll(List.of(Own.WAVES, Own.METEORS, Own.METEORS, Own.STORM, Own.BEAMS, Own.HOLE));
            case MAGIC -> tickets.addAll(List.of(Own.WAVES, Own.METEORS, Own.STORM, Own.BEAMS, Own.HOLE));
            case TIME -> tickets.addAll(List.of(Own.REWIND, Own.REWIND, Own.STORM));
            case REALITY -> tickets.addAll(List.of(Own.STRIP, Own.STRIP, Own.WAVES));
            default -> tickets.addAll(List.of(this.statues(level) < 4 ? Own.CALL : Own.STORM, Own.STORM));
        }
        if (tickets.stream().anyMatch(o -> o != this.lastOwn)) tickets.removeIf(o -> o == this.lastOwn);
        return tickets.get(this.random.nextInt(tickets.size()));
    }

    private int statues(ServerLevel level) {
        return level.getEntitiesOfClass(StatueWizard.class, this.getBoundingBox().inflate(90.0), s -> this.getUUID().equals(s.getMaster())).size();
    }

    @Override
    void begin(Attack next) {
        if (next != Attack.OWN || !(this.level() instanceof ServerLevel level)) {
            super.begin(next);
            return;
        }
        this.own = this.lastOwn = this.pick(level);
        this.spot = null;
        this.start(Attack.OWN, switch (this.own) {
            case WAVES, CALL -> POSE_LIFT_HIGH;
            case METEORS, REWIND -> POSE_SKY;
            case STORM -> POSE_STARS;
            case BEAMS -> POSE_LAST_STAND;
            case HOLE -> POSE_GRAB;
            case STRIP -> POSE_STEAL;
        });
        this.sound(switch (this.own) {
            case METEORS -> ModSounds.FIRE_CHARGE;
            case STRIP -> ModSounds.STEAL_CHARGE;
            case CALL, REWIND -> ModSounds.SOUL_CALL;
            default -> ModSounds.PUNCH_CHARGE;
        }, 2.0F, 0.7F);
    }

    @Override
    boolean tickOwnAttack(ServerLevel level, LivingEntity target) {
        if (this.attack != Attack.OWN || this.own == null) return false;
        int t = ++this.attackTicks;
        this.setDeltaMovement(this.getDeltaMovement().scale(0.6));
        this.face(target);
        switch (this.own) {
            case WAVES -> this.tickWaves(level, t);
            case METEORS -> this.tickMeteors(level, target, t);
            case STORM -> this.tickStorm(level, target, t);
            case BEAMS -> this.tickBeams(level, t);
            case HOLE -> this.tickHole(level, target, t);
            case REWIND -> this.tickRewind(level, target, t);
            case STRIP -> this.tickStrip(level, target, t);
            case CALL -> this.tickCall(level, target, t);
        }
        return true;
    }

    // ================================================================== his own magic

    private static final double FLOOR = KingRealm.FLOOR;

    /** Three shockwaves, one after the other. Jump! */
    private void tickWaves(ServerLevel level, int t) {
        Vec3 floor = new Vec3(getX(), FLOOR, getZ());
        if (t < 24 && t % 3 == 0) Magic.ring(level, floor, 1.0 + t * 0.12, Magic.dust(this.kind().color, 1.8F), 26);
        int waves = this.kind() == Kind.UNIVERSAL ? 4 : 3;
        if (t >= 24 && (t - 24) % 15 == 0 && (t - 24) / 15 < waves) {
            this.setWizardPose(POSE_LIFT_LOW);
            Shockwave.start(level, this, floor, 34.0, Config.GROUND_SENTINEL_WAVE.get(), List.of());
            ModSounds.play(level, floor, ModSounds.SENTINEL_SLAM, 1.6F, 1.2F);
            level.sendParticles(ParticleTypes.EXPLOSION, floor.x, floor.y + 0.3, floor.z, 4, 1.0, 0.1, 1.0, 0.0);
        }
        if (t > 24 + waves * 15) this.finish(24);
    }

    /** Fireballs fall out of the sky. The rings on the ground show where. */
    private void tickMeteors(ServerLevel level, LivingEntity target, int t) {
        int step = this.kind() == Kind.KING ? 5 : 4;
        if (t >= 12 && t <= 60 && t % step == 0) {
            boolean onYou = t / step % 3 == 0;
            Vec3 at = target.position().add(onYou ? Vec3.ZERO : new Vec3(this.random.nextGaussian() * 5.0, 0.0, this.random.nextGaussian() * 5.0));
            Vec3 floor = new Vec3(at.x, FLOOR, at.z);
            Magic.ring(level, floor, 3.0, ParticleTypes.FLAME, 24);
            Magic.ring(level, floor, 1.5, Magic.dust(this.kind().color, 1.6F), 14);
            CosmicFireball.shoot(level, this, floor.add(this.random.nextGaussian() * 2.0, 26.0, this.random.nextGaussian() * 2.0), floor, 1.15F);
            if (t % (step * 2) == 0) this.sound(ModSounds.FIRE_SHOOT, 1.4F, 0.7F);
        }
        if (t > 74) this.finish(24);
    }

    /** Stars from all sides. Run, or hide behind a pillar. */
    private void tickStorm(ServerLevel level, LivingEntity target, int t) {
        if (t >= 14 && t <= 54 && t % 2 == 0) {
            double a = t * 0.7, wide = this.kind().size * 1.9;
            Vec3 side = Magic.flat(target.position().subtract(this.position())), from = this.position()
                    .add(new Vec3(-side.z, 0.0, side.x).scale(Math.cos(a) * wide)).add(0.0, 1.8 + Math.sin(a) * wide * 0.7, 0.0);
            Vec3 aim = target.getBoundingBox().getCenter().add(target.getDeltaMovement().scale(t % 4 == 0 ? 6.0 : 0.0));
            level.sendParticles(ParticleTypes.END_ROD, from.x, from.y, from.z, 3, 0.1, 0.1, 0.1, 0.03);
            StarBolt.shoot(level, this, from, aim, 1.4F);
            if (t % 4 == 0) this.sound(ModSounds.STAR_SHOOT, 1.0F, 1.0F + this.random.nextFloat() * 0.4F);
        }
        if (t > 62) this.finish(24);
    }

    /** Beams of light turn around him like a clock. Run with them, or jump over them at the right moment. */
    private void tickBeams(ServerLevel level, int t) {
        int beams = this.kind() == Kind.UNIVERSAL ? 5 : 3;
        Vec3 middle = new Vec3(getX(), FLOOR + 0.5, getZ());
        if (t == 1) this.angle = this.random.nextDouble() * Math.PI * 2.0;
        boolean hot = t > 26;
        if (hot) this.angle += 0.024 + (t - 26) * 0.00012;
        if (t % 2 == 0) {
            for (int i = 0; i < beams; i++) {
                double a = this.angle + Math.PI * 2.0 * i / beams;
                for (double r = 1.5; r < 32.0; r += hot ? 1.5 : 2.5) {
                    level.sendParticles(hot ? ParticleTypes.END_ROD : Magic.dust(this.kind().color, 1.2F), middle.x + Math.cos(a) * r, middle.y, middle.z + Math.sin(a) * r, 1, 0.03, 0.03, 0.03, 0.0);
                }
            }
        }
        if (hot && t % 20 == 7) this.sound(ModSounds.LAST_STAND, 1.2F, 1.4F);
        if (hot) {
            for (LivingEntity e : Magic.near(level, middle, 32.0, 6.0)) {
                if (e.getY() > FLOOR + 0.9 || e.invulnerableTime > 10) continue;
                Vec3 way = e.position().subtract(middle);
                double r = Math.sqrt(way.x * way.x + way.z * way.z), own = Math.atan2(way.z, way.x);
                for (int i = 0; i < beams; i++) {
                    double off = Mth.wrapDegrees((own - this.angle - Math.PI * 2.0 * i / beams) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
                    if (r > 1.0 && Math.abs(off) * r < 0.6) {
                        this.strike(level, e, 18.0F, way, 0.5, 0.35);
                        break;
                    }
                }
            }
        }
        if (t > 150) this.finish(24);
    }

    /** A black hole pulls everybody in, and then it bursts. */
    private void tickHole(ServerLevel level, LivingEntity target, int t) {
        if (this.spot == null) {
            Vec3 way = target.position().subtract(this.position());
            this.spot = new Vec3(getX() + way.x * 0.6, FLOOR + 1.5, getZ() + way.z * 0.6);
            ModSounds.play(level, this.spot, ModSounds.PORTAL_OPEN, 2.0F, 0.5F);
        }
        double size = Math.min(2.2, t * 0.06);
        level.sendParticles(Magic.dust(0x08000F, 3.5F), this.spot.x, this.spot.y, this.spot.z, 26, size * 0.35, size * 0.35, size * 0.35, 0.0);
        for (int i = 0; i < 6; i++) {
            double a = t * 0.35 + i * Math.PI / 3.0, r = 7.0 - (t * 0.35 + i) % 6.0;
            level.sendParticles(Magic.dust(this.kind().color, 1.5F), this.spot.x + Math.cos(a) * r, this.spot.y + 0.2, this.spot.z + Math.sin(a) * r, 1, 0.0, 0.0, 0.0, 0.0);
        }
        if (t < 80) {
            if (t > 12 && t % 4 == 0) {
                for (LivingEntity e : Magic.near(level, this.spot, 20.0, 12.0)) {
                    Vec3 way = this.spot.subtract(e.position());
                    if (!canBeMoved(e) || way.length() < 1.0) continue;
                    e.setDeltaMovement(e.getDeltaMovement().scale(0.4).add(way.normalize().scale(0.55)));
                    e.hurtMarked = true;
                }
            }
            return;
        }
        if (t == 80) {
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.spot.x, this.spot.y, this.spot.z, 3, 1.5, 0.5, 1.5, 0.0);
            level.sendParticles(ParticleTypes.END_ROD, this.spot.x, this.spot.y, this.spot.z, 150, 0.4, 0.4, 0.4, 0.5);
            ModSounds.play(level, this.spot, ModSounds.FIRE_EXPLODE, 3.0F, 0.5F);
            for (LivingEntity e : Magic.near(level, this.spot, 7.0, 6.0)) {
                double near = 1.0 - Magic.flatDistance(e.position(), this.spot) / 14.0;
                this.strike(level, e, (float) (32.0 * near), e.position().subtract(this.spot), 1.4, 0.6);
            }
        }
        if (t > 90) this.finish(24);
    }

    /** Time Wizard: you are back where you were three seconds ago, and there something is waiting for you. */
    private void tickRewind(ServerLevel level, LivingEntity target, int t) {
        if (t == 1) this.spot = this.past.isEmpty() ? target.position() : this.past.get(0);
        if (this.spot.distanceTo(KingRealm.ARENA) > 40.0) this.spot = KingRealm.ARENA;
        if (t % 2 == 0) { // a clock on the ground
            Magic.ring(level, this.spot, 2.4, Magic.dust(Kind.TIME.color, 1.8F), 24);
            double a = -t * 0.3;
            for (double r = 0.3; r < 2.2; r += 0.4) level.sendParticles(ParticleTypes.END_ROD, this.spot.x + Math.cos(a) * r, this.spot.y + 0.2, this.spot.z + Math.sin(a) * r, 1, 0.0, 0.0, 0.0, 0.0);
        }
        if (t == 24) {
            Vec3 c = target.getBoundingBox().getCenter();
            level.sendParticles(Magic.dust(Kind.TIME.color, 1.6F), c.x, c.y, c.z, 50, 0.4, 0.8, 0.4, 0.0);
            if (canBeMoved(target)) {
                if (target.isPassenger()) target.stopRiding();
                target.teleportTo(this.spot.x, this.spot.y, this.spot.z);
            }
            target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 2));
            ModSounds.play(level, this.spot, ModSounds.PORTAL_TRAVEL, 1.6F, 1.6F);
        }
        if (t == 40) {
            level.sendParticles(ParticleTypes.EXPLOSION, this.spot.x, this.spot.y + 0.5, this.spot.z, 5, 1.0, 0.3, 1.0, 0.0);
            level.sendParticles(ParticleTypes.END_ROD, this.spot.x, this.spot.y + 0.5, this.spot.z, 60, 0.6, 0.6, 0.6, 0.25);
            ModSounds.play(level, this.spot, ModSounds.FIRE_EXPLODE, 1.6F, 1.5F);
            for (LivingEntity e : Magic.near(level, this.spot, 2.6, 4.0)) this.strike(level, e, 24.0F, e.position().subtract(this.spot), 0.8, 0.5);
        }
        if (t > 50) this.finish(24);
    }

    /** Reality Wizard: your armor doesn't exist for two seconds, and that is when his fireballs come. */
    private void tickStrip(ServerLevel level, LivingEntity target, int t) {
        if (t < 18) {
            Magic.beam(level, this.leftHand(), target.getBoundingBox().getCenter(), t / 18.0F, t);
            return;
        }
        if (t == 18 && target instanceof ServerPlayer player && this.hasLineOfSight(target)) {
            LostArmor.take(player, 40);
            player.sendOverlayMessage(Component.translatable("message.cosmicwizard.reality.armor").withStyle(s -> s.withColor(Kind.REALITY.color)));
            this.sound(ModSounds.STEAL_STAB, 1.6F, 0.6F);
        }
        if (t >= 24 && t <= 48 && t % 8 == 0) {
            this.setWizardPose(POSE_FIRE);
            StarBolt.shoot(level, this, this.castingPoint(), target.getBoundingBox().getCenter(), 1.6F);
            this.sound(ModSounds.STAR_SHOOT, 1.2F, 0.9F);
        }
        if (t > 58) this.finish(24);
    }

    private void tickCall(ServerLevel level, LivingEntity target, int t) {
        if (t % 2 == 0) Magic.ring(level, new Vec3(getX(), FLOOR, getZ()), 0.6 + t * 0.2, Magic.dust(Magic.GOLD, 1.6F), 24);
        if (t >= 16 && t < 40 && t % 6 == 4) {
            Vec3 spot = StatueWizard.findSpot(level, target.position(), 4.0, 11.0);
            CosmicEnergy.send(level, this.getBoundingBox().getCenter(), StatueWizard.call(level, spot, target.position(), this), 26, 10);
        }
        if (t > 46) this.finish(24);
    }

    // ================================================================== Reality Wizard: the mirror

    private void tickMirror(ServerLevel level) {
        int half = Config.ticks(Config.MIRROR_SECONDS), t = this.mirrorTime++ % (half * 2);
        boolean on = t < half;
        if (on != this.isMirror()) {
            this.entityData.set(DATA_MIRROR, on);
            this.sound(on ? ModSounds.SHIELD_UP : ModSounds.SHIELD_SHATTER, 1.6F, on ? 0.6F : 1.4F);
            for (ServerPlayer player : level.players()) {
                if (player.distanceTo(this) < 60.0F) player.sendOverlayMessage(Component.translatable("message.cosmicwizard.reality." + (on ? "on" : "off")).withStyle(s -> s.withColor(Kind.REALITY.color)));
            }
        }
        if (on && t % 2 == 0) { // a big glass ball around him
            Vec3 c = this.getBoundingBox().getCenter();
            for (int i = 0; i < 10; i++) {
                double up = this.random.nextDouble() * 2.0 - 1.0, a = this.random.nextDouble() * Math.PI * 2.0, flat = Math.sqrt(1.0 - up * up) * 1.9;
                level.sendParticles(Magic.dust(i % 2 == 0 ? Kind.REALITY.color : Magic.WHITE, 1.4F), c.x + Math.cos(a) * flat, c.y + up * 1.9, c.z + Math.sin(a) * flat, 1, 0.0, 0.0, 0.0, 0.0);
            }
        }
    }

    // ================================================================== Power Wizard

    private void tickPower(ServerLevel level, LivingEntity target) {
        double distance = Magic.flatDistance(this.position(), target.position());
        if (this.leaping) {
            this.step++;
            if (this.step == 1) return;
            if (!this.onGround() && this.step < 40) return;
            this.leaping = false;
            this.step = 0;
            this.rest = 16;
            Vec3 at = this.position();
            level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.3, at.z, 8, 1.8, 0.2, 1.8, 0.0);
            Magic.ring(level, at, 4.5, Magic.dust(Kind.POWER.color, 2.2F), 50);
            this.sound(ModSounds.SENTINEL_SLAM, 1.8F, 1.1F);
            for (LivingEntity e : Magic.near(level, at, 4.5, 2.5)) this.strike(level, e, Config.POWER_PUNCH.get().floatValue() * 0.5F, e.position().subtract(at), 1.2, 0.7);
            this.setWizardPose(POSE_FIST_LEFT);
            return;
        }
        if (this.step == 0) {
            this.face(target);
            this.setWizardPose(this.rest > 0 ? POSE_IDLE : POSE_FISTS_READY);
            if (this.rest > 0) {
                this.rest--;
                this.getNavigation().stop();
                return;
            }
            if (distance > 3.4) {
                if (this.tickCount % 4 == 0) this.getNavigation().moveTo(target, 1.5);
                if (distance > 8.0 && this.onGround() && this.tickCount % 50 == 0) { // too far away? Not for him
                    this.getNavigation().stop();
                    Vec3 way = target.position().subtract(this.position());
                    this.setDeltaMovement(way.x / 20.0, 0.95, way.z / 20.0);
                    this.setWizardPose(POSE_FISTS_READY);
                    this.sound(ModSounds.FIST_CHARGE, 1.8F, 0.6F);
                    this.leaping = true;
                }
                return;
            }
            this.getNavigation().stop();
            this.step = 1;
            this.sound(ModSounds.PUNCH_CHARGE, 1.6F, 1.1F);
            return;
        }
        // he pulls his fist back. This is your moment to get away
        this.step++;
        this.setDeltaMovement(this.getDeltaMovement().multiply(0.4, 1.0, 0.4));
        if (this.step <= 15) {
            this.setWizardPose(POSE_PUNCH_READY);
            if (this.step < 10) {
                this.face(target);
                this.aim = Magic.flat(target.position().subtract(this.position()));
            }
            Vec3 fist = this.position().add(this.aim.scale(1.2)).add(0.0, 1.8, 0.0);
            level.sendParticles(Magic.dust(Kind.POWER.color, 1.8F), fist.x, fist.y, fist.z, 4, 0.2, 0.2, 0.2, 0.0);
            return;
        }
        if (this.step == 16) {
            this.setWizardPose(POSE_PUNCH);
            this.setDeltaMovement(this.aim.x * 0.7, 0.0, this.aim.z * 0.7);
            this.sound(ModSounds.PUNCH_HIT, 2.0F, 0.6F);
            Vec3 at = this.position().add(this.aim.scale(2.2));
            level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 1.5, at.z, 3, 0.4, 0.4, 0.4, 0.0);
            for (LivingEntity e : Magic.near(level, at, 1.9, 2.8)) this.strike(level, e, Config.POWER_PUNCH.get().floatValue(), this.aim, 2.4, 0.6);
        }
        if (this.step > 24) {
            this.step = 0;
            this.rest = 18;
        }
    }

    // ================================================================== Space Wizard

    private static final int JUMPS = 70, TIRED = 50;

    private void tickSpace(ServerLevel level, LivingEntity target) {
        this.setDeltaMovement(Vec3.ZERO);
        this.step = (this.step + 1) % (JUMPS + TIRED);
        this.face(target);
        if (this.step < JUMPS) {
            if (this.step % 2 != 0) return;
            Vec3 c = this.getBoundingBox().getCenter();
            level.sendParticles(Magic.dust(Kind.SPACE.color, 1.8F), c.x, c.y, c.z, 6, 0.3, 0.6, 0.3, 0.0);
            boolean hits = this.step % 10 == 0;
            double a = this.random.nextDouble() * Math.PI * 2.0, r = hits ? 1.6 : 2.0 + this.random.nextDouble() * 4.0;
            Vec3 at = target.position().add(Math.cos(a) * r, hits ? 0.1 : this.random.nextDouble() * 1.8, Math.sin(a) * r);
            this.teleportTo(at.x, Math.max(FLOOR, at.y), at.z);
            this.face(target);
            this.setWizardPose(hits ? (this.step % 20 == 0 ? POSE_FIST_RIGHT : POSE_FIST_LEFT) : POSE_DASH);
            if (this.step % 6 == 0) this.sound(ModSounds.FLY, 0.7F, 1.7F);
            if (hits && this.distanceTo(target) < 3.0F) {
                target.invulnerableTime = 0;
                this.strike(level, target, Config.SPACE_HIT.get().floatValue(), target.position().subtract(this.position()), 0.35, 0.2);
                this.sound(ModSounds.PUNCH_HIT, 1.0F, 1.5F);
            }
            return;
        }
        // that was a lot, even for him
        this.setWizardPose(POSE_STAGGER);
        if (this.step == JUMPS) {
            Vec3 way = Magic.flat(this.position().subtract(target.position())), at = target.position().add(way.scale(2.6));
            this.teleportTo(at.x, FLOOR + 0.1, at.z);
            this.sound(ModSounds.SHIELD_BREAK, 1.0F, 1.4F);
        }
    }

    // ================================================================== getting hurt

    @Override
    boolean isUntouchable() { return this.scene || super.isUntouchable(); }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, amount);
        if (this.isMirror() && !this.scene && source.getEntity() instanceof LivingEntity attacker && !isCosmic(attacker)) {
            attacker.invulnerableTime = 0;
            this.strike(level, attacker, Math.min(amount, 20.0F), attacker.position().subtract(this.position()), 0.6, 0.3);
            this.sound(ModSounds.SHIELD_HIT, 1.4F, 1.5F);
            return false;
        }
        return super.hurtServer(level, source, Math.min(amount, MOST_DAMAGE));
    }

    @Override
    void afterHit(ServerLevel level) {
        if (this.limit > 0.0 && this.getHealth() < this.getMaxHealth() * this.limit) this.setHealth((float) (this.getMaxHealth() * this.limit));
    }

    /** The King can't die before FinalFight says so. */
    @Override
    public void die(DamageSource source) {
        if (this.limit > 0.0 && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            this.setHealth((float) Math.max(1.0, this.getMaxHealth() * this.limit));
            return;
        }
        super.die(source);
    }

    @Override
    protected void dropAllDeathLoot(ServerLevel level, DamageSource source) {} // FinalFight has the reward

    @Override
    protected void tickDeath() {
        this.deathTime++;
        this.setDeltaMovement(0.0, 0.01, 0.0);
        if (!(this.level() instanceof ServerLevel level)) return;
        this.cosmicSwirl(level, this.deathTime * 2, 2.6 * (1.0 - this.deathTime / (double) DEATH_TICKS) + 0.2, 2.8, 6);
        if (this.deathTime % 12 == 0) this.sound(ModSounds.RISE, 1.2F, 1.0F + this.deathTime / (float) DEATH_TICKS);
        if (this.deathTime < DEATH_TICKS || this.isRemoved()) return;
        this.cloud(level, 200);
        Vec3 c = this.getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 2, 0.5, 0.5, 0.5, 0.0);
        this.sound(ModSounds.SOUL_DEATH, 2.0F, 0.9F);
        this.remove(Entity.RemovalReason.KILLED);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.SOUL_HURT.get(); }
}
