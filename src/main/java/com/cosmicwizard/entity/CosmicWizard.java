package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.ModDamage;
import com.cosmicwizard.ModSounds;
import com.cosmicwizard.portal.PortalTravel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * The boss.
 *
 * PHASE 1, "The Wizard" (cosmic staff, protected by diamond armor that you can't see)
 *  - Golden shield: always up, always between him and you. It blocks everything. Every hit weakens it, at least four
 *    are needed to break it. Then he is stunned for one second and takes double damage: that is your chance.
 *  - Ice prison + fireball: a ring of snow follows you and then stops. Still inside when it freezes? You are
 *    stuck in ice and a big fireball comes. Run out of the ring in time and nothing happens.
 *  - Lightning: spark rings on the ground show where the bolts strike.
 *  - Block slam: blocks rise around you and slam into the ring on the ground.
 *  - Staff burst: only if you stand right next to him for a while.
 *
 * AT 0 HEALTH he falls over like he is dead... then his staff breaks, cosmic dust swirls around him, he rises,
 * his armor bursts and he turns into:
 *
 * PHASE 2, "The Cosmic Wizard" (flies very fast, no shield)
 *  - Portal punch: charges, dashes at you, and a blue star portal opens right behind you. You land far away in this
 *    dimension or in another one, the portal closes, and he comes after you through a star of his own.
 *    Block it with a shield!
 *  - Telekinetic wall slam: a beam reaches for you, lifts you up and slams you into the nearest wall for 50 damage.
 *    Hide behind something, get far away, or hit him and he lets go.
 *  - Lunge: rams you and knocks you far away. Sometimes he throws blocks after you (combo).
 *  - Block slam, star barrage, lightning, and the portal step through a pair of linked star portals.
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
    public static final int POSE_STAGGER = 11;   // his shield just broke
    public static final int POSE_GRAB = 12;      // telekinesis: he has you
    public static final int POSE_SLAM = 13;      // telekinesis: into the wall
    public static final int POSE_DASH = 14;      // flies very fast
    public static final int POSE_THROW = 15;     // throws blocks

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
    private static final int PURPLE = 0xA45CFF;
    private static final int[] COSMIC_COLORS = {0x3FA9FF, 0x7A5CFF, 0xC04DFF, 0xFFFFFF, 0x2A3CFF};
    private static final byte EVENT_SHIELD_BREAK = 101;
    private static final byte EVENT_SHIELD_HIT = 100;

    private static final EntityDataAccessor<Integer> DATA_PHASE = SynchedEntityData.defineId(CosmicWizard.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_WIZARD_POSE = SynchedEntityData.defineId(CosmicWizard.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_CHANGE = SynchedEntityData.defineId(CosmicWizard.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_SHIELD = SynchedEntityData.defineId(CosmicWizard.class, EntityDataSerializers.BOOLEAN);
    /** How whole the shield is: 1 = new, close to 0 = the next hit breaks it (the model shows cracks). */
    private static final EntityDataAccessor<Float> DATA_SHIELD_POWER = SynchedEntityData.defineId(CosmicWizard.class, EntityDataSerializers.FLOAT);
    /** Entity id of the one the shield points at (-1 = nobody). */
    private static final EntityDataAccessor<Integer> DATA_FOCUS = SynchedEntityData.defineId(CosmicWizard.class, EntityDataSerializers.INT);

    // ------------------------------------------------------------------ server: the fight

    private enum Attack { NONE, ICE, LIGHTNING, BURST, BLOCKS, STAGGER, PUNCH, CHASE, GRAB, LUNGE, THROW, STEP, STARS }

    /** A lightning strike that is about to happen. */
    private record Strike(Vec3 pos, int atTick) {}

    private final ServerBossEvent bossBar;
    private boolean fighting;
    private Vec3 home;               // the middle of the current fight
    private Vec3 origin;             // where he lives: his mansion...
    private String originDimension = ""; // ...and its dimension
    private long lonelySince = -1L;  // game time since when nobody has been fighting him, -1 = somebody is

    private Attack attack = Attack.NONE;
    private Attack lastAttack = Attack.NONE;
    private int attackTicks;
    private int attackPause = 40;

    private float shieldDamage;      // how much the shield has taken so far
    private int shieldRest;          // ticks until it starts to repair itself
    private int lastShieldHit;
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
    private final List<CosmicBlock> blocks = new ArrayList<>(); // block slam: the blocks around you
    private Vec3 slamSpot;

    private double orbit;            // phase 2: the angle at which he circles around you
    private int orbitSide = 1;
    private double orbitRadius = 7.5, orbitHeight = 1.8;
    private int swoopTicks;          // ticks until he shoots to another side of you
    private int unseenTicks;
    private Vec3 dash = Vec3.ZERO;

    private int punchPause = 60;
    private PortalTravel.Plan trip;  // where the next portal punch leads
    private StarPortal chasePortal;  // the star he follows you through
    private UUID chased;
    private int chaseTicks;
    private Vec3 exitSpot;

    private int grabPause = 60;
    private UUID held;               // the one he holds in the air
    private Vec3 holdSpot, wallPoint, wallDirection = Vec3.ZERO;
    private int throwTicks;
    private float grabHurt;          // damage he took while he holds somebody

    private boolean combo;           // throw blocks right after this lunge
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
        builder.define(DATA_SHIELD_POWER, 1.0F);
        builder.define(DATA_FOCUS, -1);
    }

    // ================================================================== who is who

    /** The Wizard and everything he conjures: they never hurt each other. */
    public static boolean isCosmic(Entity e) {
        return e instanceof CosmicWizard || e instanceof StarPortal || e instanceof IcePrison
                || e instanceof CosmicFireball || e instanceof StarBolt || e instanceof CosmicBlock;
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

    public float getShieldPower() { return this.entityData.get(DATA_SHIELD_POWER); }

    /** Bosses like the Wither can't be pulled through portals or lifted up. */
    private static boolean canBeMoved(LivingEntity e) { return e.canUsePortal(true); }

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
        if (this.origin == null) this.setOrigin(level, this.home);

        if (this.tickCount % 10 == 0) this.refreshBossBarPlayers(level);
        this.bossBar.setProgress(this.getHealth() / this.getMaxHealth());
        if (this.burstPause > 0) this.burstPause--;
        if (this.punchPause > 0) this.punchPause--;
        if (this.grabPause > 0) this.grabPause--;
        this.tickStrikes(level);
        // far away from home the place must stay awake even if everybody leaves it, or he would never get back
        if (this.tickCount % 60 == 0 && phase == PHASE_TWO && this.isAwayFromHome(level)) PortalTravel.keepLoaded(level, this.position(), 3);
        if (this.attack == Attack.CHASE) { // his target is somewhere else right now
            this.tickChase(level);
            return;
        }

        LivingEntity target = this.findTarget(level);
        this.tickShield(level, target);
        if (target == null) {
            this.tickLonely(level);
            return;
        }
        this.lonelySince = -1L;
        if (phase == PHASE_ONE) this.tickPhaseOne(level, target);
        else this.tickPhaseTwo(level, target);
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
        this.lonelySince = -1L;
        this.attackPause = 40;
        this.home = this.position();
        if (this.origin == null) this.setOrigin(level, this.home);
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
        double range = Config.LEASH_DISTANCE.get() + 20.0;
        return e.level() == this.level() && canHit(e) && this.distanceToSqr(e) < range * range;
    }

    /** Nobody here (dead or ran away): go home and wait. After a long time, heal and reset. */
    private void tickLonely(ServerLevel level) {
        long now = level.getGameTime();
        if (this.lonelySince < 0L) this.lonelySince = now;
        long alone = now - this.lonelySince;
        if (this.attack != Attack.NONE) this.finish(30);
        if (this.isAwayFromHome(level)) {
            // portals have carried the fight away from his mansion. He waits a moment, then he goes back
            this.flyTo(this.home.add(0.0, 1.5, 0.0), 0.3);
            if (alone >= 60L) this.goHome(level);
            return;
        }
        this.home = this.origin;
        if (this.getPhase() == PHASE_TWO) {
            this.flyTo(this.home.add(0.0, 1.5, 0.0), 0.3);
        } else if (this.position().distanceToSqr(this.home) > 4.0 && this.tickCount % 20 == 0) {
            this.getNavigation().moveTo(this.home.x, this.home.y, this.home.z, 1.0);
        }
        int reset = Config.RESET_SECONDS.get() * 20;
        if (reset > 0 && alone >= reset) this.resetFight();
    }

    private void resetFight() {
        this.fighting = false;
        this.lonelySince = -1L;
        this.attack = Attack.NONE;
        this.lastAttack = Attack.NONE;
        this.held = null;
        this.strikes.clear();
        this.dropBlocks();
        this.entityData.set(DATA_SHIELD, false);
        this.shieldDownTicks = 0;
        this.shieldDamage = 0.0F;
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

    // ------------------------------------------------------------------ his mansion

    private void setOrigin(ServerLevel level, Vec3 pos) {
        this.origin = pos;
        this.originDimension = level.dimension().identifier().toString();
    }

    private ServerLevel originLevel(ServerLevel here) {
        ServerLevel level = this.originDimension.isEmpty() ? null : PortalTravel.dimension(here.getServer(), this.originDimension);
        return level == null ? here : level;
    }

    /** True if portals have carried the fight away from his mansion. */
    private boolean isAwayFromHome(ServerLevel here) {
        if (this.origin == null) return false;
        double far = Config.LEASH_DISTANCE.get() + 16.0;
        return this.originLevel(here) != here || this.position().distanceToSqr(this.origin) > far * far;
    }

    /** A star that leads back to his mansion, so nobody he carried away gets stuck. */
    private void openWayHome(ServerLevel here) {
        int seconds = Config.HOME_PORTAL_SECONDS.get();
        StarPortal.open(here, floorUnder(here, this.position()), this.getYRot(), 1.0F, this.originLevel(here), this.origin, 0.0F,
                seconds == 0 ? -1 : seconds * 20).closeAfterUse();
    }

    private void goHome(ServerLevel here) {
        ServerLevel there = this.originLevel(here);
        this.openWayHome(here);
        this.sound(ModSounds.PORTAL_TRAVEL, 1.4F, 0.8F);
        PortalTravel.loadChunk(there, this.origin.x, this.origin.z);
        Entity moved = this.teleport(new TeleportTransition(there, this.origin.add(0.0, 1.0, 0.0), Vec3.ZERO, this.getYRot(), 0.0F, TeleportTransition.PLACE_PORTAL_TICKET));
        if (moved instanceof CosmicWizard me) me.home = me.origin; // a trip to another dimension makes a new entity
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
            this.blockWithShield(level, attacker, amount);
            return false;
        }
        if (this.getPhase() == PHASE_ONE && this.shieldDownTicks > 0) {
            amount *= Config.STUNNED_DAMAGE.get().floatValue(); // stunned: you only have a second, so make it count
        }
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && this.isAlive() && this.attack == Attack.GRAB) { // hit him while he holds you and he lets go
            this.grabHurt += amount;
            if (this.grabHurt >= Config.WALL_SLAM_ESCAPE.get()) this.letGo();
        }
        return hurt;
    }

    /**
     * The shield jumps between him and the attacker in the same tick and takes the hit.
     * Every hit weakens it by its damage, but one hit can never take more than its share: at least 4 hits break it.
     */
    private void blockWithShield(ServerLevel level, Entity attacker, float amount) {
        this.setFocus(attacker);
        this.focusTicks = 30;
        this.shieldRest = 80;
        double strength = Config.SHIELD_STRENGTH.get();
        double most = strength / Config.SHIELD_MIN_HITS.get();
        if (this.tickCount - this.lastShieldHit >= 5) { // clicking like crazy doesn't help
            this.lastShieldHit = this.tickCount;
            this.shieldDamage += (float) Mth.clamp(amount, Math.min(most, strength * 0.05), most);
        }
        if (this.shieldDamage < strength - 0.01) {
            float power = this.showShieldPower();
            level.broadcastEntityEvent(this, EVENT_SHIELD_HIT);
            this.sound(ModSounds.SHIELD_HIT, 1.2F, 0.75F + power * 0.35F);
            if (power < 0.8F) this.sound(ModSounds.SHIELD_CRACK, 1.4F, 1.3F - power * 0.5F);
            return;
        }
        // broken: he is stunned until it is back
        this.shieldDamage = 0.0F;
        this.shieldDownTicks = Config.ticks(Config.SHIELD_COOLDOWN);
        this.entityData.set(DATA_SHIELD, false);
        level.broadcastEntityEvent(this, EVENT_SHIELD_BREAK); // golden pieces fly around (see handleEntityEvent)
        this.sound(ModSounds.SHIELD_HIT, 1.2F, 0.8F);
        this.sound(ModSounds.SHIELD_SHATTER, 1.4F, 0.8F);
        this.sound(ModSounds.SHIELD_BREAK, 1.6F, 1.2F);
        this.dropBlocks();
        this.start(Attack.STAGGER, POSE_STAGGER);
    }

    /** Tells the model how damaged the shield is. */
    private float showShieldPower() {
        float power = 1.0F - Mth.clamp(this.shieldDamage / Config.SHIELD_STRENGTH.get().floatValue(), 0.0F, 1.0F);
        this.entityData.set(DATA_SHIELD_POWER, power);
        return power;
    }

    private void raiseShield(ServerLevel level) {
        this.shieldDamage = 0.0F;
        this.shieldDownTicks = 0;
        this.showShieldPower();
        this.entityData.set(DATA_SHIELD, true);
        this.sound(ModSounds.SHIELD_UP, 1.2F, 1.0F);
        Vec3 c = this.shieldCenter(1.0F);
        level.sendParticles(new DustParticleOptions(GOLD, 1.2F), c.x, c.y, c.z, 25, 0.7, 0.7, 0.7, 0.0);
    }

    private void tickShield(ServerLevel level, LivingEntity target) {
        if (this.focusTicks > 0) this.focusTicks--;
        else this.setFocus(target);
        if (this.getPhase() != PHASE_ONE) return;
        if (this.isShieldUp()) {
            if (this.shieldRest > 0) {
                this.shieldRest--;
            } else if (this.shieldDamage > 0.0F) { // left alone for 4 seconds: the cracks close again
                this.shieldDamage = Math.max(0.0F, this.shieldDamage - Config.SHIELD_STRENGTH.get().floatValue() / 40.0F);
                this.showShieldPower();
            }
            return;
        }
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
            case BLOCKS -> this.tickBlocks(level, target);
            case STAGGER -> this.tickStagger();
            default -> {
                this.walkAround(target);
                this.closeTicks = this.distanceTo(target) < 3.4F ? this.closeTicks + 1 : Math.max(0, this.closeTicks - 2);
                if (this.attackPause > 0) {
                    this.attackPause--;
                    return;
                }
                if (this.closeTicks > 40 && this.burstPause <= 0) {
                    this.start(Attack.BURST, POSE_BURST);
                    return;
                }
                boolean sees = this.hasLineOfSight(target);
                Lottery lottery = new Lottery();
                lottery.add(Attack.ICE, 5, sees);
                lottery.add(Attack.LIGHTNING, 3, sees || this.distanceTo(target) < 24.0F);
                lottery.add(Attack.BLOCKS, 3, sees);
                this.begin(lottery.draw());
            }
        }
    }

    /** Picks the next attack: every attack that is possible right now gets some tickets, but never the same one twice in a row. */
    private final class Lottery {
        private final List<Attack> tickets = new ArrayList<>();

        void add(Attack next, int count, boolean possible) {
            if (!possible || next == CosmicWizard.this.lastAttack) return;
            for (int i = 0; i < count; i++) this.tickets.add(next);
        }

        Attack draw() {
            return this.tickets.isEmpty() ? Attack.NONE : this.tickets.get(CosmicWizard.this.random.nextInt(this.tickets.size()));
        }
    }

    /** The first moment of an attack: his pose and a sound to warn you. */
    private void begin(Attack next) {
        switch (next) {
            case ICE -> {
                this.start(next, POSE_ICE);
                this.iceSpot = null;
                this.sound(ModSounds.ICE_CHARGE, 1.6F, 1.0F);
            }
            case LIGHTNING -> this.startLightning();
            case BLOCKS -> {
                this.start(next, this.getPhase() == PHASE_TWO ? POSE_STARS : POSE_SKY);
                this.sound(ModSounds.BLOCK_RISE, 2.0F, 0.8F);
            }
            case PUNCH -> {
                this.start(next, POSE_PUNCH_READY);
                this.sound(ModSounds.PUNCH_CHARGE, 1.8F, 0.8F);
            }
            case GRAB -> {
                this.start(next, POSE_GRAB);
                this.held = null;
                this.grabHurt = 0.0F;
            }
            case LUNGE -> {
                this.start(next, POSE_PUNCH_READY);
                this.combo = this.random.nextDouble() < Config.COMBO_CHANCE.get();
                this.sound(ModSounds.LUNGE_CHARGE, 1.6F, this.combo ? 0.6F : 0.8F);
            }
            case STEP, STARS -> this.start(next, POSE_STARS);
            default -> { }
        }
    }

    private void start(Attack next, int pose) {
        this.attack = next;
        this.attackTicks = 0;
        this.setWizardPose(pose);
    }

    private void finish(int pause) {
        this.lastAttack = this.attack == Attack.THROW ? Attack.LUNGE : this.attack; // both belong to the combo
        this.attack = Attack.NONE;
        this.attackTicks = 0;
        this.held = null;
        this.dropBlocks();
        this.attackPause = this.isLowHealth() ? pause * 2 / 3 : pause;
        this.setWizardPose(this.restPose());
    }

    /** His shield is broken: for a moment he can't do anything. */
    private void tickStagger() {
        this.attackTicks++;
        this.standStill();
        if (this.attackTicks >= Math.min(40, Config.ticks(Config.SHIELD_COOLDOWN))) this.finish(15);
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

    // ------------------------------------------------------------------ block slam (both phases)

    private void tickBlocks(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.standStill();
        this.face(target);
        int warning = Config.SLAM_BLOCKS_WARNING.get();
        if (this.attackTicks == 1) {
            // copies of the blocks around you rise out of the ground
            this.dropBlocks();
            int count = Config.SLAM_BLOCKS.get();
            double turn = this.random.nextDouble() * Math.PI * 2.0;
            for (int i = 0; i < count; i++) {
                double angle = turn + Math.PI * 2.0 * i / count;
                Vec3 spot = floorUnder(level, target.position().add(Math.cos(angle) * 3.6, 0.5, Math.sin(angle) * 3.6));
                this.blocks.add(CosmicBlock.lift(level, this, spot, 2.6 + (i % 3) * 0.5, Config.SLAM_BLOCKS_DAMAGE.get().floatValue()));
            }
        }
        if (this.attackTicks <= warning) {
            boolean locked = this.attackTicks > warning - 8;
            if (!locked || this.slamSpot == null) this.slamSpot = floorUnder(level, target.position()); // the ring follows you...
            if (this.attackTicks == warning - 7) this.playAt(level, this.slamSpot, ModSounds.BLOCK_RISE, 1.4F, 1.6F); // ...and stops: move!
            if (this.attackTicks % 2 == 0) ring(level, this.slamSpot, 1.6, new DustParticleOptions(locked ? 0xFFFFFF : PURPLE, 1.4F), 18);
            return;
        }
        if (this.attackTicks == warning + 1) {
            for (CosmicBlock block : this.blocks) block.launch(this.slamSpot.add(0.0, 0.7, 0.0), 1.25F);
        }
        if (this.attackTicks >= warning + 8) this.finish(35);
    }

    private void dropBlocks() {
        for (CosmicBlock block : this.blocks) block.drop(); // only the ones that still float
        this.blocks.clear();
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
        this.dropBlocks();
        this.held = null;
        this.entityData.set(DATA_SHIELD, false);
        this.bossBar.removeAllPlayers();
        this.keepLootOutOfTheVoid(source);
        for (EquipmentSlot slot : EquipmentSlot.values()) this.setItemSlot(slot, ItemStack.EMPTY); // his armor never drops
        super.die(source);
    }

    /** He flies, so he could die above nothing (End, cliffs with lava...): then his loot lands next to whoever beat him. */
    private void keepLootOutOfTheVoid(DamageSource source) {
        if (!(this.level() instanceof ServerLevel level) || this.getPhase() != PHASE_TWO) return;
        Vec3 below = this.position().subtract(0.0, 24.0, 0.0);
        boolean ground = level.clip(new ClipContext(this.position(), below, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.BLOCK;
        Entity killer = source.getEntity();
        if (!ground && killer != null && killer.level() == level) this.setPos(killer.getX(), killer.getY() + 0.5, killer.getZ());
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
        this.dropBlocks();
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
        this.punchPause = 140;
        this.grabPause = 60;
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
            case GRAB -> this.tickGrab(level, target);
            case LUNGE -> this.tickLunge(level, target);
            case THROW -> this.tickThrow(level, target);
            case BLOCKS -> this.tickBlocks(level, target);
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
                if (this.unseenTicks > 25 || distance > 20.0) {
                    this.begin(Attack.STEP);
                    return;
                }
                if (!sees) return;
                Lottery lottery = new Lottery();
                lottery.add(Attack.PUNCH, 6, this.punchPause <= 0 && distance < 16.0);
                lottery.add(Attack.GRAB, 5, this.grabPause <= 0 && distance < 12.0 && canBeMoved(target));
                lottery.add(Attack.LUNGE, 4, distance < 16.0);
                lottery.add(Attack.BLOCKS, 3, true);
                lottery.add(Attack.STARS, 3, true);
                lottery.add(Attack.LIGHTNING, 2, true);
                lottery.add(Attack.STEP, 1, true);
                this.begin(lottery.draw());
            }
        }
    }

    /** Flies around you at high speed: hovers for a moment, then shoots to another side of you. */
    private void flyAround(ServerLevel level, LivingEntity target) {
        this.orbit += 0.03 * this.orbitSide;
        this.swoopTicks--;
        if (this.swoopTicks <= 0 || (this.horizontalCollision && this.swoopTicks < 20)) {
            this.swoopTicks = 24 + this.random.nextInt(26);
            this.orbitSide = this.random.nextBoolean() ? 1 : -1;
            this.orbit += this.orbitSide * (1.2 + this.random.nextDouble() * 1.7); // 70 to 170 degrees further
            this.orbitRadius = 5.5 + this.random.nextDouble() * 4.5;
            this.orbitHeight = 1.4 + this.random.nextDouble() * 2.8;
            this.sound(ModSounds.FLY, 1.0F, 0.9F + this.random.nextFloat() * 0.4F);
        }
        Vec3 floor = floorUnder(level, target.position());
        double bob = Math.sin(this.tickCount * 0.09) * 0.3;
        Vec3 want = new Vec3(floor.x + Math.cos(this.orbit) * this.orbitRadius, floor.y + this.orbitHeight + bob, floor.z + Math.sin(this.orbit) * this.orbitRadius);
        Vec3 fromHome = want.subtract(this.home);
        double leash = Config.LEASH_DISTANCE.get();
        if (fromHome.length() > leash) want = this.home.add(fromHome.normalize().scale(leash));
        this.flyTo(want, Config.FLY_SPEED.get());
        this.face(target);
        boolean fast = this.getDeltaMovement().lengthSqr() > 0.16;
        this.setWizardPose(fast ? POSE_DASH : POSE_FLOAT);
        if (fast) this.trail(level, StarPortal.BLUE);
    }

    private void flyTo(Vec3 want, double maxSpeed) {
        Vec3 way = want.subtract(this.position());
        double distance = way.length();
        Vec3 speed = distance < 0.05 ? Vec3.ZERO : way.scale(Math.min(maxSpeed, distance * 0.22) / distance);
        this.setDeltaMovement(this.getDeltaMovement().scale(0.5).add(speed.scale(0.55)));
    }

    /** A glowing trail behind him while he shoots through the air. */
    private void trail(ServerLevel level, int color) {
        Vec3 c = this.getBoundingBox().getCenter();
        level.sendParticles(new DustParticleOptions(color, 1.5F), c.x, c.y, c.z, 4, 0.25, 0.45, 0.25, 0.0);
        if (this.tickCount % 2 == 0) level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 1, 0.2, 0.4, 0.2, 0.01);
    }

    /** A dotted line that shows where he will go. */
    private static void dottedLine(ServerLevel level, Vec3 from, Vec3 direction, double length, int color) {
        for (double d = 1.2; d < length; d += 0.9) {
            Vec3 p = from.add(direction.scale(d));
            level.sendParticles(new DustParticleOptions(color, 0.8F), p.x, p.y, p.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    // ------------------------------------------------------------------ portal punch

    private void tickPunch(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.face(target);
        // the place where you will come out is already being loaded while he charges
        if (this.attackTicks == 1) this.trip = PortalTravel.plan(level, this.position(), this.originLevel(level), this.origin, this.random);
        Vec3 mine = this.getBoundingBox().getCenter(), theirs = target.getBoundingBox().getCenter();
        Vec3 way = theirs.subtract(mine);
        int windup = this.isLowHealth() ? 15 : 20;
        if (this.attackTicks <= windup) {
            // glides down to your height while his fist lights up. The blue line shows where he will go
            this.setDeltaMovement(0.0, Mth.clamp(way.y * 0.15, -0.2, 0.2), 0.0);
            this.dash = way.normalize();
            Vec3 fist = this.position().add(this.sideways(-0.55)).add(0.0, 1.5, 0.0);
            level.sendParticles(new DustParticleOptions(StarPortal.BLUE, 1.0F + this.attackTicks * 0.05F), fist.x, fist.y, fist.z, 3, 0.12, 0.12, 0.12, 0.0);
            if (this.attackTicks % 3 == 0) dottedLine(level, mine, this.dash, Math.min(way.length(), 16.0), StarPortal.LIGHT_BLUE);
            return;
        }
        int dashTicks = this.attackTicks - windup;
        if (dashTicks == 1) this.setWizardPose(POSE_PUNCH);
        this.dash = this.dash.scale(0.86).add(way.normalize().scale(0.14)).normalize(); // steers only a little
        this.setDeltaMovement(this.dash.scale(1.2));
        this.trail(level, StarPortal.BLUE);
        if (way.length() < 1.7 + target.getBbWidth() * 0.5) {
            this.punch(level, target);
        } else if (dashTicks > 16 || (dashTicks > 3 && this.horizontalCollision)) {
            this.setDeltaMovement(Vec3.ZERO); // missed
            this.punchPause = Config.ticks(Config.PUNCH_COOLDOWN) / 2;
            this.finish(45);
        }
    }

    private void punch(ServerLevel level, LivingEntity target) {
        Vec3 push = flat(this.dash);
        if (push == Vec3.ZERO) push = flat(this.getForward());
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

        PortalTravel.Destination to = target.isAlive() && canBeMoved(target) && this.trip != null ? PortalTravel.land(this.trip) : null;
        if (to == null) {
            this.knockAway(target, push, 1.6, 0.5);
            this.finish(60);
            return;
        }
        // the star opens right behind you, looks at you, and pulls you in
        Vec3 behind = target.position().add(push.scale(1.9));
        StarPortal portal = StarPortal.open(level, behind, yRotOf(push.scale(-1.0)), 1.0F, to.level(), to.pos(), this.random.nextFloat() * 360.0F, 120);
        portal.pullIn(target);
        if (Config.FOLLOW_PLAYER.get() && target instanceof ServerPlayer) {
            this.chasePortal = portal;
            this.chased = target.getUUID();
            this.chaseTicks = 0;
            this.exitSpot = null;
            PortalTravel.keepLoaded(level, this.position(), 3); // you are about to leave, but he still has to act here
            this.start(Attack.CHASE, POSE_FLOAT);
        } else {
            int seconds = Config.HOME_PORTAL_SECONDS.get();
            portal.withWayBack(seconds == 0 ? -1 : seconds * 20); // he stays here, so you need a way back
            this.finish(60);
        }
    }

    // ------------------------------------------------------------------ he comes after you

    private static final int CHASE_DELAY = 22; // you get about a second to look around

    private void tickChase(ServerLevel level) {
        this.attackTicks++;
        this.chaseTicks++;
        ServerPlayer prey = level.getServer().getPlayerList().getPlayer(this.chased);
        StarPortal star = this.chasePortal;
        if (prey == null || !canHit(prey) || star == null || star.isRemoved() || star.isClosing() || star.hasVictimEscaped()) {
            this.stopChase(); // you died, left the game or got away from the star
            return;
        }
        Vec3 way = star.center().subtract(this.getBoundingBox().getCenter());
        this.yHeadRot = this.yBodyRot = yRotOf(way);
        this.setYRot(this.yBodyRot);
        if (!star.hasVictimArrived()) {
            this.setDeltaMovement(this.getDeltaMovement().scale(0.7));
            this.chaseTicks = 0;
            if (this.attackTicks > 40) this.stopChase();
            return;
        }
        if (this.chaseTicks < CHASE_DELAY) {
            this.setDeltaMovement(this.getDeltaMovement().scale(0.8).add(0.0, way.y * 0.02, 0.0));
            return;
        }
        if (!(prey.level() instanceof ServerLevel there)) return;
        if (this.chaseTicks == CHASE_DELAY) {
            // on your side another star opens: that's where he will come out
            this.exitSpot = this.findExit(there, prey);
            StarPortal.open(there, this.exitSpot.add(0.0, -0.3, 0.0), yRotOf(prey.position().subtract(this.exitSpot)), 1.0F, null, Vec3.ZERO, 0.0F, 34);
            this.setWizardPose(POSE_DASH);
            this.sound(ModSounds.FLY, 1.4F, 0.8F);
        }
        // he dives into the star
        this.setDeltaMovement(way.length() < 0.3 ? Vec3.ZERO : way.normalize().scale(Math.min(way.length(), 0.8)));
        this.trail(level, StarPortal.BLUE);
        if (this.chaseTicks < CHASE_DELAY + 12 || (way.length() > 1.5 && this.chaseTicks < CHASE_DELAY + 30)) return;

        star.close(); // the way is closed behind him
        if (this.exitSpot == null || this.exitSpot.distanceTo(prey.position()) > 28.0) this.exitSpot = this.findExit(there, prey);
        Vec3 c = this.getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y, c.z, 50, 0.3, 0.7, 0.3, 0.1);
        this.sound(ModSounds.PORTAL_TRAVEL, 1.4F, 0.8F);
        Vec3 out = this.exitSpot;
        this.stopChase();
        Entity moved = this.teleport(new TeleportTransition(there, out, Vec3.ZERO, yRotOf(prey.position().subtract(out)), 0.0F, TeleportTransition.PLACE_PORTAL_TICKET));
        if (moved instanceof CosmicWizard me) me.arriveAt(there, prey); // a trip to another dimension makes a new entity
    }

    private void stopChase() {
        if (this.chasePortal != null) this.chasePortal.close();
        this.chasePortal = null;
        this.chased = null;
        this.finish(20);
    }

    /** He is through: the fight goes on here. */
    private void arriveAt(ServerLevel level, ServerPlayer prey) {
        this.home = floorUnder(level, prey.position());
        this.fighting = true;
        this.lonelySince = -1L;
        this.attack = Attack.NONE;
        this.lastAttack = Attack.PUNCH;
        this.attackPause = 16;
        this.punchPause = Config.ticks(Config.PUNCH_COOLDOWN);
        this.setNoGravity(true);
        this.setTarget(prey);
        this.setFocus(prey);
        this.orbit = Math.atan2(this.getZ() - prey.getZ(), this.getX() - prey.getX());
        this.swoopTicks = 20;
        this.setDeltaMovement(prey.position().subtract(this.position()).normalize().scale(0.5)); // shoots out of the star
        this.setWizardPose(POSE_DASH);
        this.sound(ModSounds.PORTAL_TRAVEL, 1.8F, 0.8F);
        this.sound(ModSounds.FIGHT_START, 1.6F, 0.8F);
        PortalTravel.keepLoaded(level, this.position(), 3);
        this.refreshBossBarPlayers(level);
    }

    /** A free place in the air 6 to 9 blocks from you, from where he can see you. In front of you, if possible. */
    private Vec3 findExit(ServerLevel level, LivingEntity prey) {
        for (int tries = 0; tries < 40; tries++) {
            float turn = (this.random.nextFloat() - 0.5F) * (tries < 14 ? 120.0F : 360.0F);
            Vec3 spot = prey.position().add(Vec3.directionFromRotation(0.0F, prey.getYRot() + turn).scale(6.0 + this.random.nextDouble() * 3.0));
            spot = floorUnder(level, spot.add(0.0, 2.0, 0.0)).add(0.0, 1.2, 0.0);
            if (this.fitsAt(level, spot) && isClear(level, spot.add(0.0, 1.8, 0.0), prey.getEyePosition(), prey)) return spot;
        }
        Vec3 above = prey.position().add(0.0, 3.2, 0.0);
        return this.fitsAt(level, above) ? above : prey.position();
    }

    private boolean fitsAt(ServerLevel level, Vec3 feet) {
        return level.noCollision(new AABB(feet.x - 0.5, feet.y, feet.z - 0.5, feet.x + 0.5, feet.y + 2.4, feet.z + 0.5));
    }

    /** Nothing solid between two points. */
    private static boolean isClear(ServerLevel level, Vec3 from, Vec3 to, Entity who) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who)).getType() == HitResult.Type.MISS;
    }

    // ------------------------------------------------------------------ telekinetic wall slam

    private static final int LIFT_TICKS = 22;
    private static final double THROW_SPEED = 1.7;

    private void tickGrab(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.setDeltaMovement(this.getDeltaMovement().scale(0.6));
        this.face(target);
        int warning = Config.WALL_SLAM_WARNING.get();
        int t = this.attackTicks - warning;
        Vec3 body = target.getBoundingBox().getCenter();
        if (t <= 0) {
            // 1. the beam reaches for you and gets stronger. Hide behind something or get far away and it breaks
            float power = this.attackTicks / (float) warning;
            if (this.attackTicks % 2 == 0) this.beam(level, body, power);
            if (this.attackTicks % 7 == 1) this.sound(ModSounds.GRAB_CHARGE, 1.4F, 0.6F + power);
            if (!this.hasLineOfSight(target) || this.distanceTo(target) > 14.0F) this.letGo();
            return;
        }
        if (t == 1) {
            // 2. got you: up in the air
            this.held = target.getUUID();
            this.holdSpot = floorUnder(level, target.position()).add(0.0, 2.8, 0.0);
            if (target.isPassenger()) target.stopRiding();
            this.playAt(level, body, ModSounds.GRAB_CATCH, 1.8F, 0.8F);
        }
        if (this.held == null || !this.held.equals(target.getUUID())) { // the one he held is gone
            this.letGo();
            return;
        }
        if (t <= LIFT_TICKS) {
            Vec3 lift = this.holdSpot.subtract(target.position()).scale(0.22);
            if (lift.length() > 0.7) lift = lift.normalize().scale(0.7);
            drag(target, lift.add(0.0, 0.06, 0.0));
            if (t % 2 == 0) {
                this.beam(level, body, 1.0F);
                ring(level, body.add(0.0, Math.sin(t * 0.5) * 0.6 - 0.15, 0.0), 0.9, new DustParticleOptions(StarPortal.BLUE, 1.2F), 10);
            }
            if (t == 8) this.findWall(level, target);
            if (t >= 8 && t % 3 == 0) { // shows where you will hit
                dottedLine(level, body, this.wallDirection, this.wallPoint.distanceTo(body), PURPLE);
                level.sendParticles(new DustParticleOptions(0xFFFFFF, 1.6F), this.wallPoint.x, this.wallPoint.y, this.wallPoint.z, 8, 0.35, 0.35, 0.35, 0.0);
            }
            return;
        }
        // 3. and into the wall
        if (t == LIFT_TICKS + 1) {
            this.setWizardPose(POSE_SLAM);
            this.sound(ModSounds.GRAB_THROW, 2.0F, 0.8F);
        }
        double left = this.wallPoint.subtract(body).dot(this.wallDirection);
        if (left > target.getBbWidth() * 0.5 + 0.8 && t - LIFT_TICKS < this.throwTicks + 6) {
            drag(target, this.wallDirection.scale(THROW_SPEED).add(0.0, 0.05, 0.0));
            level.sendParticles(new DustParticleOptions(PURPLE, 1.6F), body.x, body.y, body.z, 6, 0.3, 0.5, 0.3, 0.0);
            return;
        }
        this.hitWall(level, target, body);
    }

    /** Looks for the best wall around you: about 6 blocks away. If there is none he takes the ground. */
    private void findWall(ServerLevel level, LivingEntity victim) {
        Vec3 from = victim.getBoundingBox().getCenter();
        BlockHitResult best = level.clip(new ClipContext(from, from.add(0.0, -10.0, 0.0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, victim));
        double bestScore = 100.0;
        for (int i = 0; i < 24; i++) {
            double angle = Math.PI * 2.0 * i / 24.0;
            Vec3 to = from.add(Math.cos(angle) * 14.0, 0.0, Math.sin(angle) * 14.0);
            BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, victim));
            if (hit.getType() != HitResult.Type.BLOCK) continue;
            double score = Math.abs(hit.getLocation().distanceTo(from) - 6.0);
            if (score < bestScore) {
                best = hit;
                bestScore = score;
            }
        }
        this.wallPoint = best.getLocation();
        Vec3 way = this.wallPoint.subtract(from);
        this.wallDirection = way.length() < 0.1 ? new Vec3(0.0, -1.0, 0.0) : way.normalize();
        this.throwTicks = (int) Math.ceil(way.length() / THROW_SPEED);
    }

    private void hitWall(ServerLevel level, LivingEntity victim, Vec3 body) {
        if (body.distanceTo(this.wallPoint) > 7.0) { // got away in the last moment (ender pearl?)
            this.letGo();
            return;
        }
        victim.invulnerableTime = 0;
        victim.hurtServer(level, ModDamage.source(level, ModDamage.WALL_SLAM, this, this), Config.WALL_SLAM_DAMAGE.get().floatValue());
        drag(victim, this.wallDirection.scale(-0.25).add(0.0, 0.1, 0.0));

        Vec3 p = this.wallPoint;
        BlockState wall = level.getBlockState(BlockPos.containing(p.add(this.wallDirection.scale(0.3))));
        if (!wall.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, wall), p.x, p.y, p.z, 120, 0.7, 0.7, 0.7, 0.2);
        level.sendParticles(ParticleTypes.EXPLOSION, p.x, p.y, p.z, 3, 0.6, 0.6, 0.6, 0.0);
        level.sendParticles(new DustParticleOptions(PURPLE, 1.8F), p.x, p.y, p.z, 30, 0.9, 0.9, 0.9, 0.0);
        this.playAt(level, p, ModSounds.GRAB_SLAM, 2.4F, 0.7F);
        this.grabPause = Config.ticks(Config.WALL_SLAM_COOLDOWN);
        this.finish(45);
    }

    /** The beam breaks or he lets go: nothing happens to you. */
    private void letGo() {
        this.sound(ModSounds.GRAB_BREAK, 1.6F, 1.0F);
        this.grabPause = Config.ticks(Config.WALL_SLAM_COOLDOWN) / 2;
        this.finish(40);
    }

    /** Moves somebody with magic. Players move on their own computer, so it has to be told every tick. */
    private static void drag(LivingEntity victim, Vec3 speed) {
        victim.setDeltaMovement(speed);
        victim.hurtMarked = true;
        victim.resetFallDistance();
    }

    /** Two strands of cosmic light from his hand to you. power 0 to 1: how far it reaches and how bright it is. */
    private void beam(ServerLevel level, Vec3 to, float power) {
        Vec3 from = this.position().add(flat(this.getForward()).scale(0.9)).add(this.sideways(0.35)).add(0.0, 1.6, 0.0);
        Vec3 way = to.subtract(from);
        double length = way.length();
        Vec3 step = way.normalize(), side = flat(new Vec3(-step.z, 0.0, step.x));
        for (double d = 0.0; d < length * Math.min(1.0, power * 1.5); d += 0.6) {
            double twist = d * 1.1 - this.tickCount * 0.5;
            for (int strand = -1; strand <= 1; strand += 2) {
                double s = Math.sin(twist) * 0.22 * strand, u = Math.cos(twist) * 0.22 * strand;
                level.sendParticles(new DustParticleOptions(strand < 0 ? PURPLE : StarPortal.BLUE, 0.7F + power * 0.6F),
                        from.x + step.x * d + side.x * s, from.y + step.y * d + u, from.z + step.z * d + side.z * s, 1, 0.0, 0.0, 0.0, 0.0);
            }
        }
    }

    // ------------------------------------------------------------------ lunge, and the lunge + block throw combo

    private void tickLunge(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.face(target);
        Vec3 mine = this.getBoundingBox().getCenter(), theirs = target.getBoundingBox().getCenter();
        Vec3 way = theirs.subtract(mine);
        int windup = this.isLowHealth() ? 10 : 14;
        if (this.attackTicks <= windup) {
            // pulls back a little, then shoots forward. The purple line shows where he will go
            this.setDeltaMovement(flat(way).scale(-0.10).add(0.0, Mth.clamp(way.y * 0.18, -0.25, 0.25), 0.0));
            this.dash = way.normalize();
            if (this.attackTicks % 3 == 0) dottedLine(level, mine, this.dash, Math.min(way.length(), 16.0), PURPLE);
            level.sendParticles(new DustParticleOptions(PURPLE, 1.4F), mine.x, mine.y, mine.z, 3, 0.4, 0.6, 0.4, 0.0);
            return;
        }
        int dashTicks = this.attackTicks - windup;
        if (dashTicks == 1) {
            this.setWizardPose(POSE_DASH);
            this.sound(ModSounds.FLY, 1.6F, 0.7F);
        }
        this.dash = this.dash.scale(0.9).add(way.normalize().scale(0.1)).normalize();
        this.setDeltaMovement(this.dash.scale(1.4));
        this.trail(level, PURPLE);
        boolean hit = way.length() < 1.7 + target.getBbWidth() * 0.5;
        if (!hit && dashTicks <= 14 && !(dashTicks > 2 && this.horizontalCollision)) return;

        this.setDeltaMovement(this.dash.scale(hit ? -0.35 : 0.1));
        if (hit) this.ram(level, target);
        if (this.combo) this.start(Attack.THROW, POSE_THROW); // and right after it...
        else this.finish(40);
    }

    /** Knocks you far away. */
    private void ram(ServerLevel level, LivingEntity target) {
        Vec3 push = flat(this.dash);
        if (push == Vec3.ZERO) push = flat(this.getForward());
        boolean hurt = target.hurtServer(level, this.damageSources().mobAttack(this), Config.LUNGE_DAMAGE.get().floatValue());
        boolean blocked = !hurt && target.isBlocking();
        this.knockAway(target, push, Config.LUNGE_KNOCKBACK.get() * (blocked ? 0.4 : 1.0), blocked ? 0.25 : 0.55);
        this.playAt(level, target.position(), blocked ? ModSounds.SHIELD_HIT : ModSounds.LUNGE_HIT, 2.0F, 0.8F);
        Vec3 c = target.getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(new DustParticleOptions(PURPLE, 1.6F), c.x, c.y, c.z, 25, 0.5, 0.5, 0.5, 0.0);
    }

    private void knockAway(LivingEntity victim, Vec3 direction, double strength, double up) {
        victim.setDeltaMovement(direction.x * strength, up, direction.z * strength);
        victim.hurtMarked = true;
    }

    /** The second half of the combo: one block after the other. */
    private void tickThrow(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.face(target);
        this.setDeltaMovement(this.getDeltaMovement().scale(0.6));
        int count = Config.THROWN_BLOCKS.get();
        int number = this.attackTicks / 5; // one every 5 ticks
        if (this.attackTicks % 5 != 0) return;
        if (number <= count) {
            Vec3 hand = this.position().add(this.sideways(number % 2 == 0 ? 1.1 : -1.1)).add(flat(this.getForward()).scale(0.9)).add(0.0, 1.3, 0.0);
            // a copy of the ground below him flies out of his hand
            CosmicBlock.fling(level, this, floorUnder(level, this.position()), hand, target.getBoundingBox().getCenter(), 1.5F, Config.THROWN_BLOCKS_DAMAGE.get().floatValue());
        } else {
            this.finish(35);
        }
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
            StarPortal.open(level, here.add(0.0, -0.3, 0.0), lookHere, 1.0F, level, this.stepTo.add(flat(target.position().subtract(this.stepTo)).scale(2.0)), lookThere, 70);
            StarPortal.open(level, this.stepTo.add(0.0, -0.3, 0.0), lookThere, 1.0F, level, here.add(flat(this.getForward()).scale(2.0)), lookHere, 70);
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
        for (int tries = 0; tries < 30; tries++) {
            double angle = this.random.nextDouble() * Math.PI * 2.0;
            double r = 5.0 + this.random.nextDouble() * 3.0;
            Vec3 spot = floorUnder(level, target.position().add(Math.cos(angle) * r, 0.5, Math.sin(angle) * r)).add(0.0, 1.3, 0.0);
            if (spot.distanceTo(this.home) > Config.LEASH_DISTANCE.get() + 8.0) continue;
            if (this.fitsAt(level, spot) && isClear(level, spot.add(0.0, 1.8, 0.0), target.getEyePosition(), target)) return spot;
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
                StarPortal.open(level, spot.add(0.0, -0.54, 0.0), this.getYRot(), 0.36F, null, Vec3.ZERO, 0.0F, 26 + i * 5 + 8);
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
            if (this.isAwayFromHome(level)) this.openWayHome(level); // a star back to his mansion, for you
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
            if (player.isAlive() && player.distanceToSqr(this) <= 64.0 * 64.0) inRange.add(player);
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
        out.putLong("LonelySince", this.lonelySince);
        out.putDouble("WizardHealth", changing ? Config.PHASE2_HEALTH.get() : this.getHealth());
        if (this.home != null) {
            out.putDouble("HomeX", this.home.x);
            out.putDouble("HomeY", this.home.y);
            out.putDouble("HomeZ", this.home.z);
        }
        if (this.origin != null) {
            out.putString("OriginDimension", this.originDimension);
            out.putDouble("OriginX", this.origin.x);
            out.putDouble("OriginY", this.origin.y);
            out.putDouble("OriginZ", this.origin.z);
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
        this.lonelySince = in.getLongOr("LonelySince", -1L);
        double y = in.getDoubleOr("HomeY", -10000.0);
        if (y > -9999.0) this.home = new Vec3(in.getDoubleOr("HomeX", 0.0), y, in.getDoubleOr("HomeZ", 0.0));
        y = in.getDoubleOr("OriginY", -10000.0);
        if (y > -9999.0) {
            this.origin = new Vec3(in.getDoubleOr("OriginX", 0.0), y, in.getDoubleOr("OriginZ", 0.0));
            this.originDimension = in.getStringOr("OriginDimension", "");
        }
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
