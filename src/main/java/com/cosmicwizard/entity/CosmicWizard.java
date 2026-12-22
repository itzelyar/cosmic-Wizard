package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.ModSounds;
import com.cosmicwizard.portal.PortalTravel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * The boss.
 *
 * PHASE 1, "The Wizard" (diamond armor + cosmic staff)
 *  - Golden shield: always up, always between him and you. It blocks everything. A hit breaks it for 5 seconds:
 *    that is your chance to hurt him.
 *  - Ice prison + fireball: a ring of snow follows you and then stops. Still inside when it freezes? You are
 *    stuck in ice and a big fireball comes. Run out of the ring in time and nothing happens.
 *  - Lightning: spark rings on the ground show where the bolts strike.
 *  - Staff burst: only if you stand right next to him for a while.
 *
 * AT 0 HEALTH he falls over like he is dead... then his staff breaks, cosmic dust swirls around him, he rises,
 * his armor bursts and he turns into:
 *
 * PHASE 2, "The Cosmic Wizard" (flies, no shield)
 *  - Portal punch: charges, dashes at you, and a blue star portal opens right behind you: you land somewhere else in
 *    this dimension or in another dimension. A way back always opens next to you. Block it with a shield!
 *  - Portal step: he steps through a pair of linked star portals (you can use them too).
 *  - Star barrage: small portals around him shoot stars.
 *  - Lightning, with more strikes.
 *
 * All numbers are in {@link Config}. How he looks: client/WizardModel, client/WizardRenderer.
 */
public class CosmicWizard extends Monster {
    // ------------------------------------------------------------------ phases and poses (used by the model too)

    public static final int PHASE_ONE = 1;
    public static final int PHASE_CHANGING = 2;
    public static final int PHASE_TWO = 3;

    public static final int POSE_IDLE = 0;
    public static final int POSE_ICE = 1;
    public static final int POSE_FIRE = 2;
    public static final int POSE_SKY = 3;
    public static final int POSE_BURST = 4;
    public static final int POSE_LYING = 5;
    public static final int POSE_RISING = 6;
    public static final int POSE_FLOAT = 7;
    public static final int POSE_PUNCH_READY = 8;
    public static final int POSE_PUNCH = 9;
    public static final int POSE_STARS = 10;

    // the transformation: what happens at which tick
    public static final int CHANGE_FALLEN = 16;
    public static final int CHANGE_STAFF_BREAKS = 56;
    public static final int CHANGE_RISE = 68;
    public static final int CHANGE_ARMOR_BREAKS = 116;
    public static final int CHANGE_END = 160;

    public static final int DEATH_TICKS = 60;
    /** Middle of the shield: how high above his feet, and how far in front of him. The disc is 3 blocks wide. */
    public static final double SHIELD_HEIGHT = 1.35, SHIELD_DISTANCE = 1.25;

    private static final int GOLD = 0xFFC83C;
    private static final int[] COSMIC_COLORS = {0x3FA9FF, 0x7A5CFF, 0xC04DFF, 0xFFFFFF, 0x2A3CFF};
    private static final byte EVENT_SHIELD_BREAK = 101;
    private static final byte EVENT_SHIELD_HIT = 100;

    private static final EntityDataAccessor<Integer> DATA_PHASE = SynchedEntityData.defineId(CosmicWizard.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_WIZARD_POSE = SynchedEntityData.defineId(CosmicWizard.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_CHANGE = SynchedEntityData.defineId(CosmicWizard.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_SHIELD = SynchedEntityData.defineId(CosmicWizard.class, EntityDataSerializers.BOOLEAN);
    /** Entity id of the one the shield points at (-1 = nobody). */
    private static final EntityDataAccessor<Integer> DATA_FOCUS = SynchedEntityData.defineId(CosmicWizard.class, EntityDataSerializers.INT);

    // ------------------------------------------------------------------ server: the fight

    private enum Attack { NONE, ICE, LIGHTNING, BURST, PUNCH, STEP, STARS }

    /** A lightning strike that is about to happen. */
    private record Strike(Vec3 pos, int atTick) {}

    private final ServerBossEvent bossBar;
    private boolean fighting;
    private Vec3 home;               // where the fight started
    private int lonelyTicks;         // how long there has been nobody to fight

    private Attack attack = Attack.NONE;
    private Attack lastAttack = Attack.NONE;
    private int attackTicks;
    private int attackPause = 40;

    private int shieldHits;
    private int shieldDownTicks;     // > 0: broken, ticks until it is back
    private int focusTicks;          // keep the shield on the last attacker for a moment
    private int closeTicks;          // how long somebody has been standing right next to him
    private int burstPause;
    private Vec3 iceSpot;
    private UUID frozen;
    private final List<Strike> strikes = new ArrayList<>();
    private int strikesLeft;
    private int strafeSide = 1;
    private int strafeTicks;

    private double orbit;            // phase 2: the angle at which he circles around you
    private int orbitSide = 1;
    private int unseenTicks;
    private int punchPause = 60;
    private Vec3 dash = Vec3.ZERO;
    private Vec3 stepTo;
    private final List<Vec3> starSpots = new ArrayList<>();

    // ------------------------------------------------------------------ client: smooth animations

    public float shieldSize, shieldSizeO;    // 0 = gone, 1 = full
    public int shieldFlash;
    public int poseFrom = POSE_IDLE, poseTo = POSE_IDLE;
    public float poseBlend = 1.0F, poseBlendO = 1.0F;

    public CosmicWizard(EntityType<? extends CosmicWizard> type, Level level) {
        super(type, level);
        this.bossBar = new ServerBossEvent(Mth.createInsecureUUID(this.random),
                Component.translatable("entity.cosmicwizard.cosmic_wizard"),
                BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_10);
        this.setPersistenceRequired();
        this.xpReward = 500;
        this.setBase(Attributes.MAX_HEALTH, Config.PHASE1_HEALTH.get());
        this.setHealth(this.getMaxHealth());
        this.wearArmor();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 120.0)            // the real values come from the config
                .add(Attributes.ATTACK_DAMAGE, 6.0)
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.FOLLOW_RANGE, 48.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.9)
                .add(Attributes.STEP_HEIGHT, 1.0)
                .add(Attributes.SCALE, 1.15);
    }

    @Override
    protected void registerGoals() {
        // everything else happens in customServerAiStep
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 12.0F));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PHASE, PHASE_ONE);
        builder.define(DATA_WIZARD_POSE, POSE_IDLE);
        builder.define(DATA_CHANGE, 0);
        builder.define(DATA_SHIELD, false);
        builder.define(DATA_FOCUS, -1);
    }

    // ================================================================== who is who

    /** The Wizard and everything he conjures: they never hurt each other. */
    public static boolean isCosmic(Entity e) {
        return e instanceof CosmicWizard || e instanceof StarPortal || e instanceof IcePrison
                || e instanceof CosmicFireball || e instanceof StarBolt;
    }

    /** Something his attacks can hit: survival players and other mobs. */
    public static boolean canHit(LivingEntity e) {
        if (!e.isAlive() || isCosmic(e) || e instanceof ArmorStand) return false;
        if (e instanceof Player p) return !p.isSpectator() && !p.isCreative();
        return true;
    }

    public int getPhase() { return this.entityData.get(DATA_PHASE); }

    public int getWizardPose() { return this.entityData.get(DATA_WIZARD_POSE); }

    /** Ticks since the transformation started (only counts in PHASE_CHANGING). */
    public int getChangeTicks() { return this.entityData.get(DATA_CHANGE); }

    public boolean isShieldUp() { return this.entityData.get(DATA_SHIELD); }

    private void setWizardPose(int pose) {
        if (this.getWizardPose() != pose) this.entityData.set(DATA_WIZARD_POSE, pose);
    }

    private int restPose() {
        return this.getPhase() == PHASE_TWO ? POSE_FLOAT : POSE_IDLE;
    }

    private void setFocus(Entity e) {
        int id = e == null ? -1 : e.getId();
        if (this.entityData.get(DATA_FOCUS) != id) this.entityData.set(DATA_FOCUS, id);
    }

    /** The name in the boss bar, on name tags and in death messages. */
    @Override
    protected Component getTypeName() {
        return Component.translatable(this.getPhase() == PHASE_TWO
                ? "entity.cosmicwizard.cosmic_wizard.phase2" : "entity.cosmicwizard.cosmic_wizard");
    }

    // ================================================================== the main loop (server)

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (this.home == null) this.home = this.position();
        int phase = this.getPhase();
        if (phase == PHASE_CHANGING) {
            this.tickChange(level);
            return;
        }
        if (phase == PHASE_ONE && this.tickCount % 20 == 1) this.wearArmor();
        if (!this.fighting) {
            if (this.tickCount % 5 == 0) this.lookForPlayers(level);
            return;
        }

        if (this.tickCount % 10 == 0) this.refreshBossBarPlayers(level);
        this.bossBar.setProgress(this.getHealth() / this.getMaxHealth());
        if (this.burstPause > 0) this.burstPause--;
        if (this.punchPause > 0) this.punchPause--;
        this.tickStrikes(level);

        LivingEntity target = this.findTarget(level);
        this.tickShield(level, target);
        if (target == null) {
            this.tickLonely(level);
        } else {
            this.lonelyTicks = 0;
            if (phase == PHASE_ONE) this.tickPhaseOne(level, target);
            else this.tickPhaseTwo(level, target);
        }
    }

    /** Waiting in his hall: watches the nearest survival player. The fight starts when that player comes close enough. */
    private void lookForPlayers(ServerLevel level) {
        ServerPlayer nearest = null;
        double best = 32.0 * 32.0;
        for (ServerPlayer player : level.players()) {
            double d = this.distanceToSqr(player);
            if (d < best && canHit(player)) {
                nearest = player;
                best = d;
            }
        }
        this.setFocus(nearest); // if he gets hit now, the shield already knows where to go
        double range = Config.START_DISTANCE.get();
        if (nearest != null && best <= range * range && this.hasLineOfSight(nearest)) this.startFight(level, nearest);
    }

    private void startFight(ServerLevel level, LivingEntity enemy) {
        this.fighting = true;
        this.lonelyTicks = 0;
        this.attackPause = 40;
        this.home = this.position();
        if (canHit(enemy)) this.setTarget(enemy);
        this.setFocus(enemy);
        if (this.getPhase() == PHASE_ONE) this.raiseShield(level);
        this.sound(ModSounds.FIGHT_START, 2.0F, 1.0F);
        this.refreshBossBarPlayers(level);
    }

    /** Keeps the current target while it is valid; otherwise (and every 5 seconds) takes the nearest player. */
    private LivingEntity findTarget(ServerLevel level) {
        LivingEntity current = this.getTarget();
        if (current != null && !this.isGoodTarget(current)) current = null;
        if (current != null && (this.attack != Attack.NONE || this.tickCount % 100 != 0)) return current;
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (ServerPlayer player : level.players()) {
            double d = this.distanceToSqr(player);
            if (d < bestDistance && this.isGoodTarget(player)) {
                best = player;
                bestDistance = d;
            }
        }
        if (best == null) best = current;
        if (best != this.getTarget()) this.setTarget(best);
        return best;
    }

    private boolean isGoodTarget(LivingEntity e) {
        return e.level() == this.level() && canHit(e) && this.distanceToSqr(e) < 50.0 * 50.0;
    }

    /** Nobody here (dead, ran away, or sent through a portal): go home and wait. After a long time, heal and reset. */
    private void tickLonely(ServerLevel level) {
        this.lonelyTicks++;
        if (this.attack != Attack.NONE) this.finish(30);
        if (this.getPhase() == PHASE_TWO) {
            this.flyTo(this.home.add(0.0, 1.5, 0.0), 0.3);
        } else if (this.position().distanceToSqr(this.home) > 4.0 && this.tickCount % 20 == 0) {
            this.getNavigation().moveTo(this.home.x, this.home.y, this.home.z, 1.0);
        }
        int reset = Config.RESET_SECONDS.get() * 20;
        if (reset > 0 && this.lonelyTicks >= reset) this.resetFight();
    }

    private void resetFight() {
        this.fighting = false;
        this.lonelyTicks = 0;
        this.strikes.clear();
        this.entityData.set(DATA_SHIELD, false);
        this.shieldDownTicks = 0;
        this.setFocus(null);
        this.setTarget(null);
        this.entityData.set(DATA_PHASE, PHASE_ONE);
        this.setWizardPose(POSE_IDLE);
        this.setNoGravity(false);
        this.applyStats();
        this.setHealth(this.getMaxHealth());
        this.wearArmor();
        this.styleBossBar();
        this.bossBar.removeAllPlayers();
    }

    // ================================================================== getting hurt

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurtServer(level, source, amount); // /kill and the void
        }
        Entity attacker = source.getEntity();
        if (attacker == null || isCosmic(attacker) || this.getPhase() == PHASE_CHANGING) {
            return false; // fire, cactus, falling... do nothing to him, and nobody can touch him while he transforms
        }
        if (!this.fighting && attacker instanceof LivingEntity enemy) this.startFight(level, enemy);
        if (this.getTarget() == null && attacker instanceof LivingEntity enemy && this.isGoodTarget(enemy)) this.setTarget(enemy);

        if (this.getPhase() == PHASE_ONE && this.isShieldUp()) {
            this.blockWithShield(level, attacker);
            return false;
        }
        return super.hurtServer(level, source, amount);
    }

    /** The shield jumps between him and the attacker in the same tick and takes the hit. */
    private void blockWithShield(ServerLevel level, Entity attacker) {
        this.setFocus(attacker);
        this.focusTicks = 30;
        this.shieldHits++;
        if (this.shieldHits < Config.SHIELD_HITS.get()) {
            level.broadcastEntityEvent(this, EVENT_SHIELD_HIT);
            this.sound(ModSounds.SHIELD_HIT, 1.2F, 1.0F);
            return;
        }
        this.shieldHits = 0;
        this.shieldDownTicks = Config.ticks(Config.SHIELD_COOLDOWN);
        this.entityData.set(DATA_SHIELD, false);
        level.broadcastEntityEvent(this, EVENT_SHIELD_BREAK); // golden pieces fly around (see handleEntityEvent)
        this.sound(ModSounds.SHIELD_HIT, 1.2F, 0.8F);
        this.sound(ModSounds.SHIELD_SHATTER, 1.4F, 0.8F);
        this.sound(ModSounds.SHIELD_BREAK, 1.6F, 1.2F);
    }

    private void raiseShield(ServerLevel level) {
        this.shieldHits = 0;
        this.shieldDownTicks = 0;
        this.entityData.set(DATA_SHIELD, true);
        this.sound(ModSounds.SHIELD_UP, 1.2F, 1.0F);
        Vec3 c = this.shieldCenter(1.0F);
        level.sendParticles(new DustParticleOptions(GOLD, 1.2F), c.x, c.y, c.z, 25, 0.7, 0.7, 0.7, 0.0);
    }

    private void tickShield(ServerLevel level, LivingEntity target) {
        if (this.focusTicks > 0) this.focusTicks--;
        else this.setFocus(target);
        if (this.getPhase() != PHASE_ONE || this.isShieldUp()) return;
        this.shieldDownTicks--;
        if (this.shieldDownTicks > 0 && this.shieldDownTicks < 20 && this.shieldDownTicks % 3 == 0) {
            Vec3 c = this.shieldCenter(1.0F); // golden sparks: the shield is coming back
            level.sendParticles(new DustParticleOptions(GOLD, 0.8F), c.x, c.y, c.z, 6, 0.6, 0.6, 0.6, 0.0);
        }
        if (this.shieldDownTicks <= 0) this.raiseShield(level);
    }

    // ================================================================== phase 1

    private void tickPhaseOne(ServerLevel level, LivingEntity target) {
        switch (this.attack) {
            case ICE -> this.tickIce(level, target);
            case LIGHTNING -> this.tickLightning(level, target);
            case BURST -> this.tickBurst(level);
            default -> {
                this.walkAround(target);
                this.closeTicks = this.distanceTo(target) < 3.4F ? this.closeTicks + 1 : Math.max(0, this.closeTicks - 2);
                if (this.attackPause > 0) {
                    this.attackPause--;
                    return;
                }
                boolean sees = this.hasLineOfSight(target);
                if (this.closeTicks > 40 && this.burstPause <= 0) {
                    this.start(Attack.BURST, POSE_BURST);
                } else if (sees && this.lastAttack != Attack.ICE && this.random.nextFloat() < 0.65F) {
                    this.start(Attack.ICE, POSE_ICE);
                    this.iceSpot = null;
                    this.sound(ModSounds.ICE_CHARGE, 1.6F, 1.0F);
                } else if (sees || this.distanceTo(target) < 24.0F) {
                    this.startLightning();
                }
            }
        }
    }

    private void start(Attack next, int pose) {
        this.attack = next;
        this.attackTicks = 0;
        this.setWizardPose(pose);
    }

    private void finish(int pause) {
        this.lastAttack = this.attack;
        this.attack = Attack.NONE;
        this.attackTicks = 0;
        this.attackPause = this.isLowHealth() ? pause * 2 / 3 : pause;
        this.setWizardPose(this.restPose());
    }

    private boolean isLowHealth() {
        return this.getHealth() < this.getMaxHealth() * 0.5F;
    }

    /** Keeps his distance: walks to you when you are far, otherwise circles around you, always facing you. */
    private void walkAround(LivingEntity target) {
        double distance = this.distanceTo(target);
        if (this.position().distanceTo(this.home) > Config.LEASH_DISTANCE.get()) {
            if (this.tickCount % 10 == 0) this.getNavigation().moveTo(this.home.x, this.home.y, this.home.z, 1.1);
            return;
        }
        if (distance > 13.0 || !this.hasLineOfSight(target)) {
            if (this.tickCount % 10 == 0) this.getNavigation().moveTo(target, 1.0);
            return;
        }
        this.getNavigation().stop();
        if (--this.strafeTicks <= 0) {
            this.strafeTicks = 30 + this.random.nextInt(50);
            this.strafeSide = this.random.nextBoolean() ? 1 : -1;
        }
        float forward = distance < 5.5 ? -0.55F : distance > 9.0 ? 0.45F : 0.0F;
        this.getMoveControl().strafe(forward, 0.45F * this.strafeSide);
        this.face(target);
    }

    private void standStill() {
        this.getNavigation().stop();
        Vec3 v = this.getDeltaMovement();
        this.setDeltaMovement(0.0, this.getPhase() == PHASE_TWO ? v.y * 0.6 : v.y, 0.0);
    }

    private void face(LivingEntity target) {
        this.lookAt(target, 40.0F, 40.0F);
        this.yBodyRot = this.getYRot();
        this.yHeadRot = this.getYRot();
    }

    // ------------------------------------------------------------------ ice prison + fireball

    private void tickIce(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.standStill();
        int warning = Config.ICE_WARNING.get();
        if (this.attackTicks <= warning) {
            this.face(target);
            boolean locked = this.attackTicks > warning - 8;
            if (!locked || this.iceSpot == null) this.iceSpot = floorUnder(level, target.position()); // the ring follows you...
            if (this.attackTicks == warning - 7) this.playAt(level, this.iceSpot, ModSounds.ICE_CHARGE, 1.2F, 1.8F); // ...and stops: move!
            if (this.attackTicks % 2 == 0) {
                ring(level, this.iceSpot, 1.5, ParticleTypes.SNOWFLAKE, 14);
                if (locked) ring(level, this.iceSpot, 1.5, new DustParticleOptions(0x7FE0FF, 1.3F), 18);
            }
            Vec3 tip = this.staffTip();
            level.sendParticles(ParticleTypes.SNOWFLAKE, tip.x, tip.y, tip.z, 2, 0.15, 0.15, 0.15, 0.01);
            return;
        }
        if (this.attackTicks == warning + 1) {
            LivingEntity caught = null;
            for (LivingEntity e : this.near(level, this.iceSpot, 1.45, 2.2)) {
                if (caught == null || e == target) caught = e;
            }
            IcePrison.spawn(level, this.iceSpot, caught, Config.ticks(Config.ICE_SECONDS));
            if (caught == null) { // you got out in time
                this.frozen = null;
                this.finish(35);
                return;
            }
            this.frozen = caught.getUUID();
            this.setWizardPose(POSE_FIRE);
            this.sound(ModSounds.FIRE_CHARGE, 1.6F, 0.9F);
            return;
        }
        LivingEntity victim = this.frozen != null && level.getEntity(this.frozen) instanceof LivingEntity e && e.isAlive() ? e : null;
        if (victim == null) {
            this.finish(40);
            return;
        }
        this.face(victim);
        int charge = this.attackTicks - warning;
        Vec3 tip = this.staffTip();
        if (charge < 24) {
            level.sendParticles(ParticleTypes.FLAME, tip.x, tip.y, tip.z, 2 + charge / 4, 0.08 + charge * 0.012, 0.08 + charge * 0.012, 0.08 + charge * 0.012, 0.01);
            return;
        }
        CosmicFireball.shoot(level, this, tip, victim.getBoundingBox().getCenter(), 1.15F);
        this.sound(ModSounds.FIRE_SHOOT, 2.0F, 0.8F);
        this.finish(55);
    }

    // ------------------------------------------------------------------ lightning (both phases)

    private void startLightning() {
        this.start(Attack.LIGHTNING, POSE_SKY);
        boolean more = this.getPhase() == PHASE_TWO || this.isLowHealth();
        this.strikesLeft = Config.LIGHTNING_STRIKES.get() + (more ? 2 : 0);
        this.sound(ModSounds.LIGHTNING_WARNING, 2.0F, 0.7F);
    }

    private void tickLightning(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.standStill();
        this.face(target);
        Vec3 top = this.position().add(0.0, 3.1, 0.0);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, top.x, top.y, top.z, 2, 0.25, 0.25, 0.25, 0.05);
        if (this.attackTicks >= 12 && this.attackTicks % 9 == 3 && this.strikesLeft > 0) {
            this.strikesLeft--;
            Vec3 pos = target.position();
            if (this.strikesLeft % 2 == 1) { // every second one lands next to you, so running in a straight line isn't always safe
                pos = pos.add(this.random.nextDouble() * 4.0 - 2.0, 0.0, this.random.nextDouble() * 4.0 - 2.0);
            }
            pos = floorUnder(level, pos);
            this.strikes.add(new Strike(pos, this.tickCount + Config.LIGHTNING_WARNING.get()));
            this.playAt(level, pos, ModSounds.LIGHTNING_WARNING, 0.9F, 1.6F);
        }
        if (this.strikesLeft <= 0) this.finish(60);
    }

    /** Marks on the ground, then the bolt. Runs on its own, so he can already do something else. */
    private void tickStrikes(ServerLevel level) {
        for (Iterator<Strike> it = this.strikes.iterator(); it.hasNext(); ) {
            Strike strike = it.next();
            int left = strike.atTick() - this.tickCount;
            Vec3 p = strike.pos();
            if (left > 0) {
                if (left % 2 == 0) {
                    ring(level, p, 1.8, ParticleTypes.ELECTRIC_SPARK, 14);
                    level.sendParticles(ParticleTypes.END_ROD, p.x, p.y + 0.2, p.z, 1, 0.05, 0.6, 0.05, 0.02);
                }
                continue;
            }
            it.remove();
            LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (bolt != null) {
                bolt.setVisualOnly(true); // no fire, no extra damage: we do the damage ourselves
                bolt.setPos(p.x, p.y, p.z);
                level.addFreshEntity(bolt);
            }
            this.playAt(level, p, ModSounds.LIGHTNING_STRIKE, 1.2F, 1.2F);
            for (LivingEntity e : this.near(level, p, 1.9, 3.0)) {
                this.strike(level, e, Config.LIGHTNING_DAMAGE.get().floatValue(), e.position().subtract(p), 0.25, 0.25);
            }
        }
    }

    // ------------------------------------------------------------------ staff burst

    private void tickBurst(ServerLevel level) {
        this.attackTicks++;
        this.standStill();
        if (this.attackTicks == 1) this.sound(ModSounds.STAFF_BURST, 1.2F, 1.6F);
        if (this.attackTicks < 15) {
            if (this.attackTicks % 2 == 0) ring(level, this.position(), 0.8 + this.attackTicks * 0.24, new DustParticleOptions(GOLD, 1.3F), 20);
            return;
        }
        this.sound(ModSounds.STAFF_BURST, 2.0F, 0.8F);
        for (double r = 1.0; r <= 4.0; r += 1.0) ring(level, this.position(), r, ParticleTypes.END_ROD, 12);
        for (LivingEntity e : this.near(level, this.position(), 4.3, 2.5)) {
            this.strike(level, e, 6.0F, e.position().subtract(this.position()), 1.3, 0.45);
        }
        this.closeTicks = 0;
        this.burstPause = 160;
        this.finish(25);
    }

    // ================================================================== the fake death and the transformation

    @Override
    public void die(DamageSource source) {
        if (this.getPhase() == PHASE_ONE && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && this.level() instanceof ServerLevel level) {
            this.setHealth(1.0F); // not today
            this.startChange(level);
            return;
        }
        this.strikes.clear();
        this.entityData.set(DATA_SHIELD, false);
        this.bossBar.removeAllPlayers();
        for (EquipmentSlot slot : EquipmentSlot.values()) this.setItemSlot(slot, ItemStack.EMPTY); // his armor never drops
        super.die(source);
    }

    /** Only The Cosmic Wizard drops the Star Portal Core. /kill in phase 1 drops nothing. */
    @Override
    protected void dropAllDeathLoot(ServerLevel level, DamageSource source) {
        if (this.getPhase() == PHASE_TWO) super.dropAllDeathLoot(level, source);
    }

    private void startChange(ServerLevel level) {
        this.entityData.set(DATA_PHASE, PHASE_CHANGING);
        this.entityData.set(DATA_CHANGE, 0);
        this.entityData.set(DATA_SHIELD, false);
        this.attack = Attack.NONE;
        this.strikes.clear();
        this.setFocus(null);
        this.setWizardPose(POSE_LYING);
        this.removeAllEffects();
        this.getNavigation().stop();
        this.bossBar.setProgress(0.0F);
        this.sound(ModSounds.COLLAPSE, 1.6F, 0.9F);
        level.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.3, getZ(), 12, 0.5, 0.1, 0.5, 0.02);
    }

    private void tickChange(ServerLevel level) {
        int t = this.getChangeTicks() + 1;
        this.entityData.set(DATA_CHANGE, t);
        this.standStill();
        if (this.tickCount % 10 == 0) this.refreshBossBarPlayers(level);

        // 1. he falls over. The boss bar disappears: is it over?
        if (t == 30) this.bossBar.setVisible(false);
        if (t > CHANGE_FALLEN && t < CHANGE_STAFF_BREAKS && t % 6 == 0) {
            level.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.3, getZ(), 3, 0.5, 0.1, 0.5, 0.01);
        }
        // 2. his staff breaks
        if (t == CHANGE_STAFF_BREAKS) {
            this.sound(ModSounds.STAFF_BREAK, 2.0F, 1.0F);
            level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, Items.AMETHYST_SHARD), getX(), getY() + 0.5, getZ(), 45, 0.4, 0.2, 0.4, 0.18);
            level.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 0.5, getZ(), 40, 0.3, 0.2, 0.3, 0.12);
        }
        // 3. cosmic dust swirls around him and lifts him up
        if (t == CHANGE_RISE) {
            this.setNoGravity(true);
            this.setWizardPose(POSE_RISING);
            this.sound(ModSounds.RISE, 2.0F, 0.8F);
            this.styleBossBar();
            this.bossBar.setName(Component.translatable("entity.cosmicwizard.cosmic_wizard.phase2"));
            this.bossBar.setColor(Config.PHASE2_BAR_COLOR.get());
            this.bossBar.setVisible(true);
        }
        if (t >= CHANGE_STAFF_BREAKS) {
            float progress = Mth.clamp((t - CHANGE_STAFF_BREAKS) / (float) (CHANGE_END - CHANGE_STAFF_BREAKS), 0.0F, 1.0F);
            this.cosmicSwirl(level, t, 2.6 - progress * 1.3, 0.6 + progress * 2.4, 5);
        }
        if (t > CHANGE_RISE) {
            this.setDeltaMovement(0.0, t < CHANGE_RISE + 56 ? 0.045 : 0.0, 0.0);
            this.bossBar.setProgress(Mth.clamp((t - CHANGE_RISE) / (float) (CHANGE_END - CHANGE_RISE), 0.0F, 1.0F));
        }
        // 4. the diamond armor bursts
        if (t == CHANGE_ARMOR_BREAKS) {
            for (EquipmentSlot slot : EquipmentSlot.values()) this.setItemSlot(slot, ItemStack.EMPTY);
            this.sound(ModSounds.STAFF_BREAK, 2.0F, 0.6F);
            level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, Items.DIAMOND), getX(), getY() + 1.2, getZ(), 70, 0.35, 0.6, 0.35, 0.25);
        }
        // 5. The Cosmic Wizard
        if (t >= CHANGE_END) this.becomeCosmic(level);
    }

    private void becomeCosmic(ServerLevel level) {
        this.entityData.set(DATA_PHASE, PHASE_TWO);
        this.setWizardPose(POSE_FLOAT);
        this.applyStats();
        this.setHealth(this.getMaxHealth());
        this.attackPause = 40;
        this.punchPause = 80;
        this.lastAttack = Attack.NONE;
        this.sound(ModSounds.TRANSFORM, 3.0F, 1.0F);
        Vec3 c = this.position().add(0.0, 1.2, 0.0);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 140, 0.4, 0.6, 0.4, 0.35);
        for (int color : COSMIC_COLORS) {
            level.sendParticles(new DustParticleOptions(color, 1.8F), c.x, c.y, c.z, 30, 1.6, 1.2, 1.6, 0.0);
        }
        // a harmless shock wave: everybody close is pushed back
        for (LivingEntity e : this.near(level, this.position(), 7.0, 5.0)) {
            Vec3 away = e.position().subtract(this.position());
            away = new Vec3(away.x, 0.0, away.z).normalize();
            e.push(away.x * 1.2, 0.4, away.z * 1.2);
            e.hurtMarked = true;
        }
    }

    /** Coloured dust that spirals around him. */
    private void cosmicSwirl(ServerLevel level, int t, double radius, double height, int arms) {
        for (int i = 0; i < arms; i++) {
            double angle = t * 0.28 + i * (Math.PI * 2.0 / arms);
            double y = this.getY() + ((t * 0.05 + i * 0.37) % 1.0) * height;
            double x = this.getX() + Math.cos(angle) * radius, z = this.getZ() + Math.sin(angle) * radius;
            level.sendParticles(new DustParticleOptions(COSMIC_COLORS[(i + t / 3) % COSMIC_COLORS.length], 1.4F), x, y, z, 1, 0.03, 0.03, 0.03, 0.0);
            if ((t + i) % 3 == 0) level.sendParticles(ParticleTypes.REVERSE_PORTAL, x, y, z, 1, 0.05, 0.05, 0.05, 0.02);
        }
    }

    // ================================================================== phase 2

    private void tickPhaseTwo(ServerLevel level, LivingEntity target) {
        if (this.tickCount % 3 == 0) {
            int color = COSMIC_COLORS[this.random.nextInt(COSMIC_COLORS.length)];
            level.sendParticles(new DustParticleOptions(color, 1.0F), getX(), getY() + 0.4, getZ(), 1, 0.35, 0.3, 0.35, 0.0);
        }
        switch (this.attack) {
            case PUNCH -> this.tickPunch(level, target);
            case STEP -> this.tickStep(level, target);
            case STARS -> this.tickStars(level, target);
            case LIGHTNING -> this.tickLightning(level, target);
            default -> {
                this.flyAround(level, target);
                boolean sees = this.hasLineOfSight(target);
                this.unseenTicks = sees ? 0 : this.unseenTicks + 1;
                if (this.attackPause > 0) {
                    this.attackPause--;
                    return;
                }
                double distance = this.distanceTo(target);
                if (this.unseenTicks > 25 || distance > 18.0) {
                    this.start(Attack.STEP, POSE_STARS);
                    return;
                }
                if (!sees) return;
                float roll = this.random.nextFloat();
                if (this.punchPause <= 0 && distance < 15.0 && roll < 0.6F) {
                    this.start(Attack.PUNCH, POSE_PUNCH_READY);
                    this.sound(ModSounds.PUNCH_CHARGE, 1.8F, 0.8F);
                } else if (roll < 0.75F && this.lastAttack != Attack.STARS) {
                    this.start(Attack.STARS, POSE_STARS);
                } else if (roll < 0.9F && this.lastAttack != Attack.LIGHTNING) {
                    this.startLightning();
                } else {
                    this.start(Attack.STEP, POSE_STARS);
                }
            }
        }
    }

    /** Hovers in a slow circle around you, a bit above the ground. */
    private void flyAround(ServerLevel level, LivingEntity target) {
        this.orbit += 0.022 * this.orbitSide;
        if (this.horizontalCollision || this.random.nextInt(160) == 0) this.orbitSide = -this.orbitSide;
        Vec3 floor = floorUnder(level, target.position());
        double bob = Math.sin(this.tickCount * 0.09) * 0.3;
        Vec3 want = new Vec3(floor.x + Math.cos(this.orbit) * 7.5, floor.y + 1.6 + bob, floor.z + Math.sin(this.orbit) * 7.5);
        Vec3 fromHome = want.subtract(this.home);
        double leash = Config.LEASH_DISTANCE.get();
        if (fromHome.length() > leash) want = this.home.add(fromHome.normalize().scale(leash));
        this.flyTo(want, this.isLowHealth() ? 0.36 : 0.28);
        this.face(target);
    }

    private void flyTo(Vec3 want, double maxSpeed) {
        Vec3 way = want.subtract(this.position());
        double distance = way.length();
        Vec3 speed = distance < 0.05 ? Vec3.ZERO : way.scale(Math.min(maxSpeed, distance * 0.14) / distance);
        this.setDeltaMovement(this.getDeltaMovement().scale(0.6).add(speed.scale(0.4)));
    }

    // ------------------------------------------------------------------ portal punch

    private void tickPunch(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.face(target);
        Vec3 mine = this.getBoundingBox().getCenter(), theirs = target.getBoundingBox().getCenter();
        Vec3 way = theirs.subtract(mine);
        int windup = this.isLowHealth() ? 15 : 20;
        if (this.attackTicks <= windup) {
            // glides down to your height while his fist lights up. The dotted line shows where he will go
            this.setDeltaMovement(0.0, Mth.clamp(way.y * 0.15, -0.2, 0.2), 0.0);
            this.dash = way.normalize();
            Vec3 fist = this.position().add(this.sideways(-0.55)).add(0.0, 1.5, 0.0);
            level.sendParticles(new DustParticleOptions(StarPortal.BLUE, 1.0F + this.attackTicks * 0.05F), fist.x, fist.y, fist.z, 3, 0.12, 0.12, 0.12, 0.0);
            if (this.attackTicks % 3 == 0) {
                double length = Math.min(way.length(), 16.0);
                for (double d = 1.2; d < length; d += 0.9) {
                    Vec3 p = mine.add(this.dash.scale(d));
                    level.sendParticles(new DustParticleOptions(StarPortal.LIGHT_BLUE, 0.7F), p.x, p.y, p.z, 1, 0.0, 0.0, 0.0, 0.0);
                }
            }
            return;
        }
        int dashTicks = this.attackTicks - windup;
        if (dashTicks == 1) this.setWizardPose(POSE_PUNCH);
        this.dash = this.dash.scale(0.86).add(way.normalize().scale(0.14)).normalize(); // steers only a little
        this.setDeltaMovement(this.dash.scale(1.05));
        level.sendParticles(new DustParticleOptions(StarPortal.BLUE, 1.5F), mine.x, mine.y, mine.z, 4, 0.25, 0.4, 0.25, 0.0);
        if (way.length() < 1.6 + target.getBbWidth() * 0.5) {
            this.punch(level, target);
        } else if (dashTicks > 18 || (dashTicks > 3 && this.horizontalCollision)) {
            this.setDeltaMovement(Vec3.ZERO); // missed
            this.punchPause = Config.ticks(Config.PUNCH_COOLDOWN) / 2;
            this.finish(50);
        }
    }

    private void punch(ServerLevel level, LivingEntity target) {
        Vec3 push = new Vec3(this.dash.x, 0.0, this.dash.z);
        push = push.lengthSqr() < 0.01 ? this.getForward() : push.normalize();
        this.setDeltaMovement(this.dash.scale(-0.25));
        this.punchPause = Config.ticks(Config.PUNCH_COOLDOWN);

        boolean hurt = target.hurtServer(level, this.damageSources().mobAttack(this), Config.PUNCH_DAMAGE.get().floatValue());
        if (!hurt && target.isBlocking()) { // well done: no portal
            this.playAt(level, target.position(), ModSounds.SHIELD_HIT, 1.5F, 0.8F);
            this.setDeltaMovement(push.scale(-0.8));
            this.finish(70);
            return;
        }
        this.playAt(level, target.position(), ModSounds.PUNCH_HIT, 2.0F, 0.8F);
        Vec3 c = target.getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 20, 0.2, 0.3, 0.2, 0.15);

        PortalTravel.Destination to = target.isAlive() ? PortalTravel.punchDestination(level, this.home, this.random) : null;
        if (to != null) {
            // the star opens right behind you, looks at you, and pulls you in
            Vec3 behind = target.position().add(push.scale(1.9));
            int seconds = Config.PUNCH_RETURN_SECONDS.get();
            StarPortal portal = StarPortal.open(level, behind, yRotOf(push.scale(-1.0)), 1.0F,
                    to.level(), to.pos(), this.random.nextFloat() * 360.0F, 60);
            portal.withWayBack(seconds == 0 ? -1 : seconds * 20);
            portal.pullIn(target);
        } else {
            target.push(push.x * 1.6, 0.5, push.z * 1.6);
            target.hurtMarked = true;
        }
        this.finish(60);
    }

    // ------------------------------------------------------------------ portal step

    private void tickStep(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.setDeltaMovement(this.getDeltaMovement().scale(0.5));
        this.face(target);
        if (this.attackTicks == 1) {
            this.stepTo = this.findStepSpot(level, target);
            if (this.stepTo == null) {
                this.finish(15);
                return;
            }
            // two linked stars: in here, out there, and the other way round
            Vec3 here = this.position();
            float lookHere = this.getYRot(), lookThere = yRotOf(target.position().subtract(this.stepTo));
            StarPortal.open(level, here.add(0.0, -0.3, 0.0), lookHere, 1.0F, level, this.stepTo.add(flat(target.position().subtract(this.stepTo)).scale(1.8)), lookThere, 70);
            StarPortal.open(level, this.stepTo.add(0.0, -0.3, 0.0), lookThere, 1.0F, level, here.add(this.getForward().scale(1.8)), lookHere, 70);
        }
        if (this.attackTicks == 12) {
            this.teleportTo(this.stepTo.x, this.stepTo.y, this.stepTo.z);
            this.setDeltaMovement(Vec3.ZERO);
            this.orbit = Math.atan2(this.getZ() - target.getZ(), this.getX() - target.getX());
            this.unseenTicks = 0;
            this.sound(ModSounds.PORTAL_TRAVEL, 1.4F, 1.0F);
        }
        if (this.attackTicks >= 18) this.finish(14);
    }

    /** A free place in the air near the target, from where he can see it. */
    private Vec3 findStepSpot(ServerLevel level, LivingEntity target) {
        for (int tries = 0; tries < 20; tries++) {
            double angle = this.random.nextDouble() * Math.PI * 2.0;
            double r = 5.0 + this.random.nextDouble() * 3.0;
            Vec3 spot = floorUnder(level, target.position().add(Math.cos(angle) * r, 0.5, Math.sin(angle) * r)).add(0.0, 1.3, 0.0);
            if (spot.distanceTo(this.home) > Config.LEASH_DISTANCE.get() + 8.0) continue;
            AABB there = this.getBoundingBox().move(spot.x - getX(), spot.y - getY(), spot.z - getZ());
            if (!level.noCollision(this, there)) continue;
            Vec3 old = this.position();
            this.setPos(spot.x, spot.y, spot.z);
            boolean sees = this.hasLineOfSight(target);
            this.setPos(old.x, old.y, old.z);
            if (sees) return spot;
        }
        return null;
    }

    // ------------------------------------------------------------------ star barrage

    private void tickStars(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.flyTo(new Vec3(getX(), floorUnder(level, target.position()).y + 2.0, getZ()), 0.2);
        this.face(target);
        int count = Config.BARRAGE_STARS.get();
        if (this.attackTicks == 1) {
            // small star portals in a half circle around him
            this.starSpots.clear();
            for (int i = 0; i < count; i++) {
                double angle = count == 1 ? Math.PI / 2.0 : Math.PI * i / (count - 1.0);
                Vec3 spot = this.position().add(this.sideways(Math.cos(angle) * 2.5)).add(0.0, 1.2 + Math.sin(angle) * 1.7, 0.0);
                this.starSpots.add(spot);
                StarPortal.open(level, spot.add(0.0, -0.6, 0.0), this.getYRot(), 0.42F, null, Vec3.ZERO, 0.0F, 26 + i * 5 + 8);
            }
            return;
        }
        int shot = (this.attackTicks - 26) / 5;
        if (this.attackTicks < 26 || (this.attackTicks - 26) % 5 != 0) return;
        if (shot < this.starSpots.size()) {
            StarBolt.shoot(level, this, this.starSpots.get(shot), target.getBoundingBox().getCenter(), 1.0F);
        } else {
            this.finish(50);
        }
    }

    // ================================================================== the real death

    @Override
    protected void tickDeath() {
        this.deathTime++;
        this.setDeltaMovement(0.0, 0.01, 0.0);
        if (!(this.level() instanceof ServerLevel level)) return;
        float progress = this.deathTime / (float) DEATH_TICKS;
        this.cosmicSwirl(level, this.deathTime * 2, 2.4 * (1.0 - progress) + 0.2, 2.6, 6);
        if (this.deathTime % 12 == 0) this.sound(ModSounds.RISE, 1.0F, 1.0F + progress);
        if (this.deathTime >= DEATH_TICKS && !this.isRemoved()) {
            Vec3 c = this.position().add(0.0, 1.2, 0.0);
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 1, 0.0, 0.0, 0.0, 0.0);
            level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 200, 0.2, 0.2, 0.2, 0.5);
            this.sound(ModSounds.TRANSFORM, 3.0F, 1.4F);
            this.remove(Entity.RemovalReason.KILLED);
        }
    }

    // ================================================================== small helpers

    private void setBase(Holder<Attribute> attribute, double value) {
        AttributeInstance instance = this.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    /** Phase 1: the diamond armor protects him. Phase 2: his cosmic body has some armor of its own. */
    private void applyStats() {
        boolean two = this.getPhase() == PHASE_TWO;
        this.setBase(Attributes.MAX_HEALTH, two ? Config.PHASE2_HEALTH.get() : Config.PHASE1_HEALTH.get());
        this.setBase(Attributes.ARMOR, two ? 10.0 : 0.0);
        this.setBase(Attributes.ARMOR_TOUGHNESS, two ? 4.0 : 0.0);
    }

    private void wearArmor() {
        this.wear(EquipmentSlot.HEAD, Items.DIAMOND_HELMET);
        this.wear(EquipmentSlot.CHEST, Items.DIAMOND_CHESTPLATE);
        this.wear(EquipmentSlot.LEGS, Items.DIAMOND_LEGGINGS);
        this.wear(EquipmentSlot.FEET, Items.DIAMOND_BOOTS);
    }

    private void wear(EquipmentSlot slot, Item item) {
        if (!this.getItemBySlot(slot).is(item)) this.setItemSlot(slot, new ItemStack(item));
    }

    /** The point where magic leaves the staff. */
    private Vec3 staffTip() {
        return this.position().add(this.getForward().scale(1.3)).add(this.sideways(-0.45)).add(0.0, 2.1, 0.0);
    }

    /** A flat vector to his left (positive) or right (negative). */
    private Vec3 sideways(double amount) {
        float angle = this.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(Mth.cos(angle) * amount, 0.0, Mth.sin(angle) * amount);
    }

    private static Vec3 flat(Vec3 v) {
        Vec3 f = new Vec3(v.x, 0.0, v.z);
        return f.lengthSqr() < 1.0E-4 ? Vec3.ZERO : f.normalize();
    }

    private static float yRotOf(Vec3 direction) {
        return (float) (Mth.atan2(direction.z, direction.x) * Mth.RAD_TO_DEG) - 90.0F;
    }

    /** The floor below this spot (at most 6 blocks down). */
    private static Vec3 floorUnder(ServerLevel level, Vec3 pos) {
        BlockPos p = BlockPos.containing(pos.x, pos.y + 0.2, pos.z);
        for (int i = 0; i < 6; i++) {
            BlockPos below = p.below();
            if (!level.getBlockState(below).getCollisionShape(level, below).isEmpty()) return new Vec3(pos.x, p.getY(), pos.z);
            p = below;
        }
        return pos;
    }

    private List<LivingEntity> near(ServerLevel level, Vec3 center, double radius, double height) {
        AABB area = new AABB(center, center).inflate(radius + 1.0, height, radius + 1.0);
        List<LivingEntity> result = new ArrayList<>();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, area, CosmicWizard::canHit)) {
            double dx = e.getX() - center.x, dz = e.getZ() - center.z;
            double reach = radius + e.getBbWidth() * 0.3;
            if (dx * dx + dz * dz <= reach * reach) result.add(e);
        }
        return result;
    }

    private void strike(ServerLevel level, LivingEntity victim, float damage, Vec3 away, double push, double up) {
        if (!victim.hurtServer(level, this.damageSources().mobAttack(this), damage)) return;
        Vec3 dir = flat(away);
        victim.push(dir.x * push, up, dir.z * push);
        victim.hurtMarked = true;
    }

    private static void ring(ServerLevel level, Vec3 center, double radius, ParticleOptions type, int count) {
        for (int i = 0; i < count; i++) {
            double a = Math.PI * 2.0 * i / count;
            level.sendParticles(type, center.x + Math.cos(a) * radius, center.y + 0.15, center.z + Math.sin(a) * radius, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    private void sound(net.minecraftforge.registries.RegistryObject<SoundEvent> sound, float volume, float pitch) {
        ModSounds.play(this.level(), this.position().add(0.0, 1.0, 0.0), sound, volume, pitch);
    }

    private void playAt(ServerLevel level, Vec3 pos, net.minecraftforge.registries.RegistryObject<SoundEvent> sound, float volume, float pitch) {
        ModSounds.play(level, pos, sound, volume, pitch);
    }

    // ================================================================== boss bar, saving, never despawning

    private void styleBossBar() {
        boolean two = this.getPhase() == PHASE_TWO;
        this.bossBar.setName(this.getTypeName());
        this.bossBar.setColor(two ? Config.PHASE2_BAR_COLOR.get() : Config.PHASE1_BAR_COLOR.get());
        this.bossBar.setVisible(true);
    }

    private void refreshBossBarPlayers(ServerLevel level) {
        if (this.getPhase() != PHASE_CHANGING) this.styleBossBar();
        List<ServerPlayer> inRange = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (player.isAlive() && player.distanceToSqr(this) <= 48.0 * 48.0) inRange.add(player);
        }
        for (ServerPlayer player : List.copyOf(this.bossBar.getPlayers())) {
            if (!inRange.contains(player)) this.bossBar.removePlayer(player);
        }
        for (ServerPlayer player : inRange) this.bossBar.addPlayer(player);
    }

    /** Somebody left (or was punched into another dimension): the boss bar must not stay on their screen. */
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
    public void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        boolean changing = this.getPhase() == PHASE_CHANGING;
        out.putInt("Phase", this.getPhase() == PHASE_ONE ? 1 : 2);
        out.putBoolean("Fighting", this.fighting);
        out.putDouble("WizardHealth", changing ? Config.PHASE2_HEALTH.get() : this.getHealth());
        if (this.home != null) {
            out.putDouble("HomeX", this.home.x);
            out.putDouble("HomeY", this.home.y);
            out.putDouble("HomeZ", this.home.z);
        }
    }

    /** /summon cosmicwizard:cosmic_wizard ~ ~ ~ {Phase:2} starts right in phase 2 (good for testing). */
    @Override
    public void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        if (in.getIntOr("Phase", 1) == 2) {
            this.entityData.set(DATA_PHASE, PHASE_TWO);
            this.setNoGravity(true);
            this.setWizardPose(POSE_FLOAT);
            for (EquipmentSlot slot : EquipmentSlot.values()) this.setItemSlot(slot, ItemStack.EMPTY);
        } else {
            this.entityData.set(DATA_PHASE, PHASE_ONE);
            this.setWizardPose(POSE_IDLE);
        }
        this.fighting = in.getBooleanOr("Fighting", false);
        this.applyStats();
        double health = in.getDoubleOr("WizardHealth", 0.0);
        this.setHealth(health > 0.0 ? (float) health : this.getMaxHealth());
        double y = in.getDoubleOr("HomeY", -10000.0);
        if (y > -9999.0) this.home = new Vec3(in.getDoubleOr("HomeX", 0.0), y, in.getDoubleOr("HomeZ", 0.0));
        this.styleBossBar();
    }

    @Override
    public void checkDespawn() {
        // bosses never despawn
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canUsePortal(boolean ignorePassenger) {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.DEATH.get();
    }

    // ================================================================== client: smooth poses, shield, sparkles

    /** The direction from him to the one he shields himself from. Same for everybody, updated every frame. */
    public Vec3 shieldDirection(float partialTick) {
        Vec3 middle = this.smoothPosition(partialTick).add(0.0, SHIELD_HEIGHT, 0.0);
        Entity focus = this.level().getEntity(this.entityData.get(DATA_FOCUS));
        if (focus != null && focus != this) {
            Vec3 way = focus.getEyePosition(partialTick).subtract(middle);
            double flat = Math.sqrt(way.x * way.x + way.z * way.z);
            if (flat > 0.05) {
                double y = Mth.clamp(way.y, -flat * 1.2, flat * 1.2); // never flat above his head
                return new Vec3(way.x, y, way.z).normalize();
            }
        }
        return Vec3.directionFromRotation(0.0F, this.getYRot());
    }

    public Vec3 shieldCenter(float partialTick) {
        return this.smoothPosition(partialTick).add(0.0, SHIELD_HEIGHT, 0.0).add(this.shieldDirection(partialTick).scale(SHIELD_DISTANCE));
    }

    private Vec3 smoothPosition(float partialTick) {
        return new Vec3(Mth.lerp(partialTick, this.xo, this.getX()), Mth.lerp(partialTick, this.yo, this.getY()), Mth.lerp(partialTick, this.zo, this.getZ()));
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide()) return;
        this.shieldSizeO = this.shieldSize;
        this.shieldSize = this.isShieldUp() ? Math.min(1.0F, this.shieldSize + 0.125F) : Math.max(0.0F, this.shieldSize - 0.15F);
        if (this.shieldFlash > 0) this.shieldFlash--;

        int pose = this.getWizardPose();
        if (pose != this.poseTo) {
            this.poseFrom = this.poseTo;
            this.poseTo = pose;
            this.poseBlend = 0.0F;
        }
        this.poseBlendO = this.poseBlend;
        float speed = pose == POSE_PUNCH ? 0.5F : pose == POSE_RISING ? 0.03F : 0.17F;
        this.poseBlend = Math.min(1.0F, this.poseBlend + speed);

        if (this.isAlive() && this.getPhase() == PHASE_TWO && this.tickCount % 2 == 0) {
            this.level().addParticle(ParticleTypes.END_ROD, this.getRandomX(0.8), this.getRandomY(), this.getRandomZ(0.8), 0.0, -0.01, 0.0);
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_SHIELD_HIT || id == EVENT_SHIELD_BREAK) {
            this.shieldFlash = 6;
            this.shieldSize = this.shieldSizeO = 1.0F; // it is there in the same moment you hit it
            if (id == EVENT_SHIELD_BREAK) this.shieldPieces();
        } else {
            super.handleEntityEvent(id);
        }
    }

    /** Golden pieces fly away from the broken shield. */
    private void shieldPieces() {
        Vec3 out = this.shieldDirection(1.0F), c = this.shieldCenter(1.0F);
        Vec3 side = new Vec3(out.z, 0.0, -out.x).normalize();
        Vec3 up = new Vec3(-side.z * out.y, side.z * out.x - side.x * out.z, side.x * out.y).normalize(); // side x out
        for (int i = 0; i < 70; i++) {
            double angle = this.random.nextDouble() * Math.PI * 2.0, r = Math.sqrt(this.random.nextDouble()) * 1.5;
            Vec3 on = side.scale(Math.cos(angle) * r).add(up.scale(Math.sin(angle) * r));
            Vec3 p = c.add(on);
            Vec3 v = on.scale(0.12).add(out.scale(0.05 + this.random.nextDouble() * 0.15));
            if (i % 3 == 0) {
                this.level().addParticle(new ItemParticleOption(ParticleTypes.ITEM, Items.GOLD_INGOT), p.x, p.y, p.z, v.x, v.y + 0.1, v.z);
            } else if (i % 3 == 1) {
                this.level().addParticle(ParticleTypes.CRIT, p.x, p.y, p.z, v.x * 3.0, v.y * 3.0, v.z * 3.0);
            } else {
                this.level().addParticle(new DustParticleOptions(GOLD, 1.2F), p.x, p.y, p.z, 0.0, 0.0, 0.0);
            }
        }
    }
}
