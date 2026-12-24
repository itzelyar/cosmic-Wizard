package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModAdvancements;
import com.cosmicwizard.ModDamage;
import com.cosmicwizard.ModSounds;
import com.cosmicwizard.portal.PortalTravel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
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
 *  - Golden shield: always between him and you. It blocks everything. Every hit weakens it, at least four are needed
 *    to break it. Then he is stunned for one second and takes double damage: that is your chance.
 *  - Fireballs: several in a row. Sometimes an ice prison first: a ring of snow follows you and then stops. Still
 *    inside when it freezes? You are stuck in ice and a fireball comes.
 *  - Lunge: rams you with his shield, up to two times in a row.
 *  - Lightning: golden rings on the ground show where the bolts strike.
 *  - Staff burst: only if you stand right next to him for a while.
 *
 * AT 0 HEALTH he falls over like he is dead... then he lifts himself up, but only to his knees, takes the cosmic staff
 * in both hands and bends it for two seconds until it snaps. Cosmic dust lifts him from the ground, his armor bursts
 * and he turns into:
 *
 * PHASE 2, "The Cosmic Wizard" (flies very fast; has the shield too, but lowers it when he uses his hands)
 *  - everything above, but faster, plus what only cosmic power can do:
 *  - Telekinesis: lifts you up and slams you into walls, the ground and the ceiling.
 *  - Block slam: pieces of the ground (up to 3x3x3) rise around you and slam into the ring on the ground.
 *  - Block throw: after a lunge he throws pieces of the ground at you.
 *  - Portal punch: a blue star portal opens right behind you. You land far away in this dimension, in the Nether or in
 *    the End, the portal closes, and he comes after you through a star of his own. Block it with a shield!
 *  - Hand combo: hits you with glowing hands, and after every hit there is a chance for another one.
 *  - Weapon steal: takes the weapon out of your hand, stabs you with it and throws it away.
 *  - Star barrage, and the portal step through a pair of linked star portals.
 *
 * WITH 5 HEARTS LEFT he pulls everybody into his mansion. When he dies there, his energy wakes up the statues: {@link Finale}.
 * And when all statues are dead he comes back once more: {@link SoulWizard} is built on top of this class.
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
    public static final int POSE_STAGGER = 11;     // his shield just broke
    public static final int POSE_GRAB = 12;        // telekinesis: he has you
    public static final int POSE_SLAM = 13;        // telekinesis: into the wall
    public static final int POSE_DASH = 14;        // flies very fast
    public static final int POSE_THROW = 15;       // throws blocks (or your sword)
    public static final int POSE_KNEELING = 16;    // transformation: lifts himself up to his knees
    public static final int POSE_STAFF_HOLD = 17;  // transformation: the staff in both hands
    public static final int POSE_STAFF_SNAP = 18;  // transformation: one half in each hand
    public static final int POSE_FISTS_READY = 19; // hand combo
    public static final int POSE_FIST_RIGHT = 20;
    public static final int POSE_FIST_LEFT = 21;
    public static final int POSE_STEAL = 22;       // pulls the weapon out of your hand
    public static final int POSE_STAB_READY = 23;
    public static final int POSE_STAB = 24;
    public static final int POSE_LAST_STAND = 25;  // 5 hearts left
    // only the Wizard statues use these
    public static final int POSE_STATUE = 26;
    public static final int POSE_HOP = 27;
    // only the Cosmic Soul Wizard uses these
    public static final int POSE_LIFT_LOW = 28;    // reaches down into the ground...
    public static final int POSE_LIFT_HIGH = 29;   // ...and pulls something out of it

    // the transformation: what happens at which tick
    public static final int CHANGE_FALLEN = 16;
    public static final int CHANGE_SITS_UP = 60;
    public static final int CHANGE_KNEELS = 94;                     // he is on his knees and stays there
    public static final int CHANGE_BENDS = 112;                     // starts to bend the staff...
    public static final int CHANGE_STAFF_BREAKS = CHANGE_BENDS + 40; // ...and after 2 seconds it snaps
    public static final int CHANGE_RISE = CHANGE_STAFF_BREAKS + 16;
    public static final int CHANGE_ARMOR_BREAKS = CHANGE_RISE + 48;
    public static final int CHANGE_END = CHANGE_ARMOR_BREAKS + 44;

    /** So far his body goes down when he is on his knees (in blocks, the model uses this too). */
    public static final double KNEEL_DEPTH = 0.5;

    public static final int DEATH_TICKS = 60;
    /** Middle of the shield: how high above his feet, and how far in front of him. The disc is 3 blocks wide. */
    public static final double SHIELD_HEIGHT = 1.35, SHIELD_DISTANCE = 1.25;

    /** The items he can take out of your hand: data/cosmicwizard/tags/item/can_be_stolen.json */
    public static final TagKey<Item> CAN_BE_STOLEN = TagKey.create(Registries.ITEM, CosmicWizardMod.id("can_be_stolen"));

    private static final byte EVENT_SHIELD_HIT = 100;
    private static final byte EVENT_SHIELD_BREAK = 101;

    private static final EntityDataAccessor<Integer> DATA_PHASE = SynchedEntityData.defineId(CosmicWizard.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_WIZARD_POSE = SynchedEntityData.defineId(CosmicWizard.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_CHANGE = SynchedEntityData.defineId(CosmicWizard.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_SHIELD = SynchedEntityData.defineId(CosmicWizard.class, EntityDataSerializers.BOOLEAN);
    /** How whole the shield is: 1 = new, close to 0 = the next hit breaks it (the model shows cracks). */
    private static final EntityDataAccessor<Float> DATA_SHIELD_POWER = SynchedEntityData.defineId(CosmicWizard.class, EntityDataSerializers.FLOAT);
    /** Entity id of the one the shield points at (-1 = nobody). */
    private static final EntityDataAccessor<Integer> DATA_FOCUS = SynchedEntityData.defineId(CosmicWizard.class, EntityDataSerializers.INT);

    // ------------------------------------------------------------------ server: the fight

    enum Attack { NONE, ICE, FIRE, LIGHTNING, BURST, BLOCKS, STAGGER, PUNCH, CHASE, GRAB, LUNGE, THROW, STEP, STARS, FISTS, STEAL, HOMECOMING,
        WAVE, BUILD, // these two: only the Cosmic Soul Wizard
        OWN }        // everything only the King Wizard and his strongest Wizards can do, see RoyalWizard

    /** A lightning strike that is about to happen. */
    private record Strike(Vec3 pos, int atTick) {}

    final ServerBossEvent bossBar;
    boolean fighting;
    boolean lastStand;               // he had 5 hearts left and has carried the fight into his mansion
    private boolean finale;          // he is dying and his energy will wake up the statues
    Vec3 home;                       // the middle of the current fight
    Vec3 origin;                     // where he lives: his mansion...
    private String originDimension = ""; // ...and its dimension
    private long lonelySince = -1L;  // game time since when nobody has been fighting him, -1 = somebody is

    Attack attack = Attack.NONE;
    private Attack lastAttack = Attack.NONE;
    int attackTicks;
    int attackPause = 40;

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
    private final List<CosmicBlock> blocks = new ArrayList<>(); // block slam: the pieces around you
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
    private int slamsDone;
    private boolean slamming;        // false = lifts you up, true = you fly into the wall
    private int grabTicks, throwTicks;
    private float hurtInAttack;      // damage he took while he holds somebody or steals

    private int lungesLeft;
    private boolean shortWindup;     // 2nd, 3rd... lunge in a row
    private Vec3 stepTo;
    private final List<Vec3> starSpots = new ArrayList<>();

    private int fistHits;            // hand combo: hits so far
    private int nextFist;
    private int stealPause = 100;
    private UUID robbed;             // whose weapon he holds
    private Vec3 robbedAt;
    private boolean stabbed;

    // ------------------------------------------------------------------ client: smooth animations

    public float shieldSize, shieldSizeO;    // 0 = gone, 1 = full
    public boolean shieldBroken;             // it bursts, instead of just getting smaller
    public int shieldFlash;
    public int poseFrom = POSE_IDLE, poseTo = POSE_IDLE;
    public float poseBlend = 1.0F, poseBlendO = 1.0F;

    public CosmicWizard(EntityType<? extends CosmicWizard> type, Level level) {
        super(type, level);
        this.bossBar = new ServerBossEvent(Mth.createInsecureUUID(this.random),
                Component.translatable("entity.cosmicwizard.cosmic_wizard"),
                BossEvent.BossBarColor.YELLOW, this.isSoul() ? BossEvent.BossBarOverlay.NOTCHED_20 : BossEvent.BossBarOverlay.NOTCHED_10);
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

    // ================================================================== what the Cosmic Soul Wizard does in another way

    /** True only for {@link SoulWizard}. */
    boolean isSoul() { return false; }

    /** How a new fight begins. */
    int firstPhase() { return PHASE_ONE; }

    double healthInPhaseTwo() { return Config.PHASE2_HEALTH.get(); }

    BossEvent.BossBarColor barColorInPhaseTwo() { return Config.PHASE2_BAR_COLOR.get(); }

    /** Runs first in every tick. True = he is busy with something that nobody can interrupt. */
    boolean tickFirst(ServerLevel level) { return false; }

    /** Something that can't wait for the lottery. True = he has started it. */
    boolean beginUrgent(ServerLevel level) { return false; }

    /** His own attacks. */
    void addTickets(Lottery lottery, ServerLevel level, LivingEntity target) {}

    boolean tickOwnAttack(ServerLevel level, LivingEntity target) { return false; }

    /** How long he waits until the next attack. */
    int pauseAfter(int pause) { return this.isLowHealth() ? pause * 2 / 3 : pause; }

    /** Nobody can hurt him right now. */
    boolean isUntouchable() { return this.getPhase() == PHASE_CHANGING || this.attack == Attack.HOMECOMING; }

    /** Somebody has just hurt him. */
    void afterHit(ServerLevel level) {
        if (this.mayStandUpAgain() && this.getHealth() <= Config.LAST_STAND_HEALTH.get()) this.startLastStand(level);
    }

    /** He can punch you through a portal to another place. */
    boolean mayPunchAway() { return !this.lastStand; } // the end happens in his mansion

    /** He is about to leave this place through a star. */
    void packUp(ServerLevel here) {}

    // ================================================================== who is who

    /** The Wizard, everything he conjures, and his statues: they never hurt each other. */
    public static boolean isCosmic(Entity e) {
        if (e instanceof StatueMob statue) return !statue.isFriend(); // the ones from a Cosmic Staff fight for a player
        return e instanceof CosmicWizard || e instanceof KingWizard || e instanceof StarPortal || e instanceof IcePrison
                || e instanceof CosmicFireball || e instanceof StarBolt || e instanceof CosmicBlock
                || e instanceof StaffShield || e instanceof FlyingWeapon || e instanceof CosmicEnergy || e instanceof CosmicDust || e instanceof Shockwave;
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

    boolean flies() { return this.getPhase() == PHASE_TWO; }

    /** Bosses like the Wither can't be pulled through portals or lifted up. */
    static boolean canBeMoved(LivingEntity e) { return e.canUsePortal(true); }

    void setWizardPose(int pose) {
        if (this.getWizardPose() != pose) this.entityData.set(DATA_WIZARD_POSE, pose);
    }

    int restPose() {
        return this.flies() ? POSE_FLOAT : POSE_IDLE;
    }

    void setFocus(Entity e) {
        int id = e == null ? -1 : e.getId();
        if (this.entityData.get(DATA_FOCUS) != id) this.entityData.set(DATA_FOCUS, id);
    }

    /** The name in the boss bar, on name tags and in death messages. */
    @Override
    protected Component getTypeName() {
        return Component.translatable(this.flies()
                ? "entity.cosmicwizard.cosmic_wizard.phase2" : "entity.cosmicwizard.cosmic_wizard");
    }

    // ================================================================== the main loop (server)

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (this.home == null) this.home = this.position();
        if (this.attack != Attack.STEAL && !this.getMainHandItem().isEmpty()) this.giveBack(level); // whatever got in the way
        if (this.tickFirst(level)) return;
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
        if (this.stealPause > 0) this.stealPause--;
        this.tickStrikes(level);
        // far away from home the place must stay awake even if everybody leaves it, or he would never get back
        if (this.tickCount % 60 == 0 && phase == PHASE_TWO && this.isAwayFromHome(level)) PortalTravel.keepLoaded(level, this.position(), 3);
        if (this.attack == Attack.CHASE) { // his target is somewhere else right now
            this.tickChase(level);
            return;
        }
        if (this.attack == Attack.HOMECOMING) {
            this.tickHomecoming(level);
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

    void startFight(ServerLevel level, LivingEntity enemy) {
        this.fighting = true;
        this.lonelySince = -1L;
        this.attackPause = 40;
        this.home = this.position();
        if (this.origin == null) this.setOrigin(level, this.home);
        if (canHit(enemy)) this.setTarget(enemy);
        this.setFocus(enemy);
        if (this.usesShield()) this.raiseShield(level, true);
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
        if (this.flies()) {
            this.flyTo(this.home.add(0.0, 1.5, 0.0), 0.3);
        } else if (this.position().distanceToSqr(this.home) > 4.0 && this.tickCount % 20 == 0) {
            this.getNavigation().moveTo(this.home.x, this.home.y, this.home.z, 1.0);
        }
        int reset = Config.RESET_SECONDS.get() * 20;
        if (reset > 0 && alone >= reset) this.resetFight(level);
    }

    void resetFight(ServerLevel level) {
        this.giveBack(level);
        this.fighting = false;
        this.lastStand = false;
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
        this.setPhase(this.firstPhase());
        this.setHealth(this.getMaxHealth());
        this.bossBar.removeAllPlayers();
    }

    /** Everything that depends on the phase: his health, his armor, how he moves and the name in the boss bar. */
    void setPhase(int phase) {
        this.entityData.set(DATA_PHASE, phase);
        this.setNoGravity(phase == PHASE_TWO);
        this.setWizardPose(this.restPose());
        this.applyStats();
        if (phase == PHASE_ONE) this.wearArmor();
        else this.takeOffArmor();
        this.styleBossBar();
    }

    // ------------------------------------------------------------------ his mansion

    void setOrigin(ServerLevel level, Vec3 pos) {
        this.origin = pos;
        this.originDimension = level.dimension().identifier().toString();
    }

    ServerLevel originLevel(ServerLevel here) {
        ServerLevel level = this.originDimension.isEmpty() ? null : PortalTravel.dimension(here.getServer(), this.originDimension);
        return level == null ? here : level;
    }

    /** True if portals have carried the fight away from his mansion. */
    boolean isAwayFromHome(ServerLevel here) {
        if (this.origin == null) return false;
        double far = Config.LEASH_DISTANCE.get() + 16.0;
        return this.originLevel(here) != here || this.position().distanceToSqr(this.origin) > far * far;
    }

    /** A star that leads back to his mansion, so nobody he carried away gets stuck. */
    private void openWayHome(ServerLevel here) {
        int seconds = Config.HOME_PORTAL_SECONDS.get();
        StarPortal.open(here, Magic.floorUnder(here, this.position()), this.getYRot(), 1.0F, this.originLevel(here), this.origin, 0.0F,
                seconds == 0 ? -1 : seconds * 20).closeAfterUse();
    }

    private void goHome(ServerLevel here) {
        this.openWayHome(here);
        CosmicWizard me = this.jumpHome(here);
        if (me != null) me.home = me.origin;
    }

    /** Teleports him back to his mansion. A trip to another dimension makes a new entity: go on with the one that comes back. */
    private CosmicWizard jumpHome(ServerLevel here) {
        ServerLevel there = this.originLevel(here);
        this.packUp(here);
        this.sound(ModSounds.PORTAL_TRAVEL, 1.4F, 0.8F);
        PortalTravel.loadChunk(there, this.origin.x, this.origin.z);
        Entity moved = this.teleport(new TeleportTransition(there, this.origin.add(0.0, 1.0, 0.0), Vec3.ZERO, this.getYRot(), 0.0F, TeleportTransition.PLACE_PORTAL_TICKET));
        return moved instanceof CosmicWizard me ? me : null;
    }

    // ================================================================== getting hurt

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurtServer(level, source, amount); // /kill and the void
        }
        Entity attacker = source.getEntity();
        if (attacker == null || isCosmic(attacker) || this.isUntouchable()) {
            return false; // fire, cactus, falling... do nothing to him, and nobody can touch him while he transforms
        }
        if (!this.fighting && attacker instanceof LivingEntity enemy) this.startFight(level, enemy);
        if (this.getTarget() == null && attacker instanceof LivingEntity enemy && this.isGoodTarget(enemy)) this.setTarget(enemy);

        if (this.isShieldUp()) {
            this.blockWithShield(level, attacker, amount);
            return false;
        }
        if (this.shieldDownTicks > 0) amount *= Config.STUNNED_DAMAGE.get().floatValue(); // stunned: you only have two seconds, so make them count
        boolean hurt = super.hurtServer(level, source, amount);
        if (!hurt || !this.isAlive()) return hurt;

        if (this.attack == Attack.GRAB || this.attack == Attack.STEAL) { // hit him while he holds you and he lets go
            this.hurtInAttack += amount;
            if (this.hurtInAttack >= Config.GRAB_ESCAPE.get()) {
                if (this.attack == Attack.GRAB) this.letGo();
                else this.stopStealing(level);
            }
        }
        this.afterHit(level);
        return true;
    }

    /** He uses the shield in this phase. */
    boolean usesShield() {
        return this.getPhase() == PHASE_ONE || (this.flies() && Config.SHIELD_IN_PHASE_2.get());
    }

    /** Attacks that need his hands: he has to lower the shield. That's when you can hit him! */
    private boolean needsHands(Attack attack) {
        return switch (attack) {
            case GRAB, FISTS, STEAL, PUNCH, CHASE, HOMECOMING, WAVE, BUILD, OWN -> true;
            case LUNGE, THROW -> this.flies(); // in phase 1 he rams you with the shield
            default -> false;
        };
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
        level.broadcastEntityEvent(this, EVENT_SHIELD_BREAK); // golden pieces fly around (see handleEntityEvent)
        this.sound(ModSounds.SHIELD_HIT, 1.2F, 0.8F);
        this.sound(ModSounds.SHIELD_SHATTER, 1.4F, 0.8F);
        this.sound(ModSounds.SHIELD_BREAK, 1.6F, 1.2F);
        this.stun();
    }

    /** No shield, no attacks, and your hits do double damage until the shield is back. */
    private void stun() {
        this.shieldDamage = 0.0F;
        this.shieldDownTicks = Config.ticks(Config.SHIELD_COOLDOWN);
        this.entityData.set(DATA_SHIELD, false);
        this.dropBlocks();
        this.start(Attack.STAGGER, POSE_STAGGER);
    }

    /** Tells the model how damaged the shield is. */
    private float showShieldPower() {
        float power = 1.0F - Mth.clamp(this.shieldDamage / Config.SHIELD_STRENGTH.get().floatValue(), 0.0F, 1.0F);
        this.entityData.set(DATA_SHIELD_POWER, power);
        return power;
    }

    /** isNew = it was broken (or the fight just begins). Otherwise he only lowered it for a moment: it keeps its cracks. */
    private void raiseShield(ServerLevel level, boolean isNew) {
        this.shieldDownTicks = 0;
        this.showShieldPower();
        this.entityData.set(DATA_SHIELD, true);
        this.sound(ModSounds.SHIELD_UP, isNew ? 1.2F : 0.4F, isNew ? 1.0F : 1.5F);
        Vec3 c = this.shieldCenter(1.0F);
        level.sendParticles(Magic.dust(Magic.GOLD, 1.2F), c.x, c.y, c.z, 25, 0.7, 0.7, 0.7, 0.0);
    }

    private void tickShield(ServerLevel level, LivingEntity target) {
        if (this.focusTicks > 0) this.focusTicks--;
        else this.setFocus(target);
        boolean wasBroken = this.shieldDownTicks > 0;
        if (wasBroken && --this.shieldDownTicks > 0) {
            if (this.shieldDownTicks < 20 && this.shieldDownTicks % 3 == 0) {
                Vec3 c = this.shieldCenter(1.0F); // golden sparks: the shield is coming back
                level.sendParticles(Magic.dust(Magic.GOLD, 0.8F), c.x, c.y, c.z, 6, 0.6, 0.6, 0.6, 0.0);
            }
            return;
        }
        if (!this.usesShield() || this.needsHands(this.attack)) {
            if (this.isShieldUp()) this.entityData.set(DATA_SHIELD, false);
            return;
        }
        if (!this.isShieldUp()) {
            this.raiseShield(level, wasBroken);
        } else if (this.shieldRest > 0) {
            this.shieldRest--;
        } else if (this.shieldDamage > 0.0F) { // left alone for 4 seconds: the cracks close again
            this.shieldDamage = Math.max(0.0F, this.shieldDamage - Config.SHIELD_STRENGTH.get().floatValue() / 40.0F);
            this.showShieldPower();
        }
    }

    // ================================================================== choosing the next attack

    private void tickPhaseOne(ServerLevel level, LivingEntity target) {
        if (this.tickAttack(level, target)) return;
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
        double distance = this.distanceTo(target);
        // a normal wizard has no cosmic power: he can't lift you up, rip out blocks or take your weapon
        Lottery lottery = new Lottery();
        lottery.add(Attack.FIRE, 7, sees);
        lottery.add(Attack.LUNGE, 6, sees && distance < 15.0 && this.onGround());
        lottery.add(Attack.LIGHTNING, 4, sees || distance < 24.0);
        this.begin(lottery.draw());
    }

    private void tickPhaseTwo(ServerLevel level, LivingEntity target) {
        if (this.tickCount % 3 == 0) {
            level.sendParticles(Magic.dust(Magic.anyColor(this.random), 1.0F), getX(), getY() + 0.4, getZ(), 1, 0.35, 0.3, 0.35, 0.0);
        }
        if (this.tickAttack(level, target)) return;
        this.flyAround(level, target);
        boolean sees = this.hasLineOfSight(target);
        this.unseenTicks = sees ? 0 : this.unseenTicks + 1;
        if (this.beginUrgent(level)) return;
        if (this.attackPause > 0) {
            this.attackPause--;
            return;
        }
        double distance = this.distanceTo(target);
        if (this.unseenTicks > 25 || distance > 22.0) {
            this.begin(Attack.STEP);
            return;
        }
        if (!sees) return;
        Lottery lottery = new Lottery();
        lottery.add(Attack.LUNGE, 9, distance < 18.0);
        lottery.add(Attack.GRAB, 8, this.grabPause <= 0 && distance < 14.0 && canBeMoved(target));
        lottery.add(Attack.FIRE, 7, true);
        lottery.add(Attack.FISTS, 6, distance < 15.0);
        lottery.add(Attack.PUNCH, 6, this.punchPause <= 0 && distance < 16.0 && this.mayPunchAway());
        lottery.add(Attack.STEAL, 5, this.stealPause <= 0 && distance < 11.0 && canSteal(target));
        lottery.add(Attack.BLOCKS, 4, true);
        lottery.add(Attack.STARS, 3, true);
        lottery.add(Attack.LIGHTNING, 2, true);
        lottery.add(Attack.STEP, 1, true);
        this.addTickets(lottery, level, target);
        this.begin(lottery.draw());
    }

    /** Goes on with the current attack. False if there is none. */
    private boolean tickAttack(ServerLevel level, LivingEntity target) {
        switch (this.attack) {
            case ICE -> this.tickIce(level, target);
            case FIRE -> this.tickFire(level, target);
            case LIGHTNING -> this.tickLightning(level, target);
            case BURST -> this.tickBurst(level);
            case BLOCKS -> this.tickBlocks(level, target);
            case STAGGER -> this.tickStagger(level);
            case GRAB -> this.tickGrab(level, target);
            case LUNGE -> this.tickLunge(level, target);
            case THROW -> this.tickThrow(level, target);
            case PUNCH -> this.tickPunch(level, target);
            case FISTS -> this.tickFists(level, target);
            case STEAL -> this.tickSteal(level, target);
            case STEP -> this.tickStep(level, target);
            case STARS -> this.tickStars(level, target);
            default -> {
                return this.tickOwnAttack(level, target);
            }
        }
        return true;
    }

    /**
     * Picks the next attack: every attack that is possible right now gets some tickets, more tickets = more often.
     * He never does the same thing twice in a row, except for his favorites (fireballs and the lunge).
     */
    final class Lottery {
        private final List<Attack> tickets = new ArrayList<>();

        void add(Attack next, int count, boolean possible) {
            if (!possible) return;
            if (next == CosmicWizard.this.lastAttack) {
                if (next != Attack.LUNGE && next != Attack.FIRE) return;
                count /= 2;
            }
            for (int i = 0; i < count; i++) this.tickets.add(next);
        }

        Attack draw() {
            return this.tickets.isEmpty() ? Attack.NONE : this.tickets.get(CosmicWizard.this.random.nextInt(this.tickets.size()));
        }
    }

    /** The first moment of an attack: his pose and a sound to warn you. */
    void begin(Attack next) {
        switch (next) {
            case FIRE -> {
                if (this.random.nextDouble() < Config.ONLY_FIRE_CHANCE.get()) {
                    this.start(Attack.FIRE, POSE_FIRE);
                    this.sound(ModSounds.FIRE_CHARGE, 1.6F, 1.1F);
                } else { // the ice prison first
                    this.start(Attack.ICE, POSE_ICE);
                    this.iceSpot = null;
                    this.sound(ModSounds.ICE_CHARGE, 1.6F, 1.0F);
                }
            }
            case LIGHTNING -> this.startLightning();
            case BLOCKS -> {
                this.start(next, POSE_STARS);
                this.sound(ModSounds.BLOCK_RISE, 2.0F, 0.8F);
            }
            case PUNCH -> {
                this.start(next, POSE_PUNCH_READY);
                this.sound(ModSounds.PUNCH_CHARGE, 1.8F, 0.8F);
            }
            case GRAB -> {
                this.start(next, POSE_GRAB);
                this.held = null;
                this.slamsDone = 0;
                this.hurtInAttack = 0.0F;
            }
            case LUNGE -> {
                int most = Math.max(1, Config.LUNGES.get() - (this.flies() ? 0 : 1));
                this.lungesLeft = 1 + this.random.nextInt(most);
                this.shortWindup = false;
                this.startLunge();
            }
            case FISTS -> {
                this.start(next, POSE_FISTS_READY);
                this.fistHits = 0;
                this.sound(ModSounds.FIST_CHARGE, 1.8F, 0.9F);
            }
            case STEAL -> {
                this.start(next, POSE_STEAL);
                this.hurtInAttack = 0.0F;
                this.sound(ModSounds.STEAL_CHARGE, 1.8F, 0.8F);
            }
            case STEP, STARS -> this.start(next, POSE_STARS);
            default -> { }
        }
    }

    void start(Attack next, int pose) {
        this.attack = next;
        this.attackTicks = 0;
        this.setWizardPose(pose);
        if (this.isShieldUp() && this.needsHands(next)) this.entityData.set(DATA_SHIELD, false);
    }

    void finish(int pause) {
        this.lastAttack = switch (this.attack) {
            case THROW -> Attack.LUNGE; // both belong to the combo
            case ICE -> Attack.FIRE;
            default -> this.attack;
        };
        this.attack = Attack.NONE;
        this.attackTicks = 0;
        this.held = null;
        this.dropBlocks();
        this.attackPause = this.pauseAfter(pause);
        this.setWizardPose(this.restPose());
    }

    /** His shield is broken: for a moment he can't do anything. In phase 2 he sinks to the ground. */
    private void tickStagger(ServerLevel level) {
        this.attackTicks++;
        this.standStill();
        if (this.flies()) {
            double above = this.getY() - Magic.floorUnder(level, this.position()).y;
            this.setDeltaMovement(0.0, above > 0.3 ? -Math.min(0.35, above * 0.4) : 0.0, 0.0);
        }
        if (this.attackTicks >= Math.min(40, Config.ticks(Config.SHIELD_COOLDOWN))) this.finish(12);
    }

    boolean isLowHealth() {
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
        Vec3 floor = Magic.floorUnder(level, target.position());
        double bob = Math.sin(this.tickCount * 0.09) * 0.3;
        Vec3 want = new Vec3(floor.x + Math.cos(this.orbit) * this.orbitRadius, floor.y + this.orbitHeight + bob, floor.z + Math.sin(this.orbit) * this.orbitRadius);
        Vec3 fromHome = want.subtract(this.home);
        double leash = Config.LEASH_DISTANCE.get();
        if (fromHome.length() > leash) want = this.home.add(fromHome.normalize().scale(leash));
        this.flyTo(want, Config.FLY_SPEED.get());
        this.face(target);
        boolean fast = this.getDeltaMovement().lengthSqr() > 0.16;
        this.setWizardPose(fast ? POSE_DASH : POSE_FLOAT);
        if (fast) this.trail(level, Magic.GOLD);
    }

    void flyTo(Vec3 want, double maxSpeed) {
        Vec3 way = want.subtract(this.position());
        double distance = way.length();
        Vec3 speed = distance < 0.05 ? Vec3.ZERO : way.scale(Math.min(maxSpeed, distance * 0.22) / distance);
        this.setDeltaMovement(this.getDeltaMovement().scale(0.5).add(speed.scale(0.55)));
    }

    /** A glowing trail behind him while he shoots through the air. */
    private void trail(ServerLevel level, int color) {
        Vec3 c = this.getBoundingBox().getCenter();
        level.sendParticles(Magic.dust(color, 1.5F), c.x, c.y, c.z, 4, 0.25, 0.45, 0.25, 0.0);
        if (this.tickCount % 2 == 0) level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 1, 0.2, 0.4, 0.2, 0.01);
    }

    void standStill() {
        this.getNavigation().stop();
        Vec3 v = this.getDeltaMovement();
        this.setDeltaMovement(0.0, this.flies() ? v.y * 0.6 : v.y, 0.0);
    }

    void face(LivingEntity target) {
        this.lookAt(target, 40.0F, 40.0F);
        this.yBodyRot = this.getYRot();
        this.yHeadRot = this.getYRot();
    }

    // ------------------------------------------------------------------ fireballs

    /** One fireball (more in the config). It flies to the place where you are at that moment: don't stand still. */
    private void tickFire(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.standStill();
        this.face(target);
        Vec3 tip = this.castingPoint();
        int windup = this.isLowHealth() ? 14 : 20;
        int count = Config.FIREBALLS.get();
        int since = this.attackTicks - windup;
        if (since < 0 || since % 9 != 0) {
            int power = since < 0 ? this.attackTicks : 9;
            level.sendParticles(ParticleTypes.FLAME, tip.x, tip.y, tip.z, 2 + power / 4, 0.08 + power * 0.012, 0.08 + power * 0.012, 0.08 + power * 0.012, 0.01);
            if (this.attackTicks % 2 == 0) level.sendParticles(Magic.dust(Magic.GOLD, 1.3F), tip.x, tip.y, tip.z, 2, 0.2, 0.2, 0.2, 0.0);
            return;
        }
        if (since / 9 >= count) {
            this.finish(20);
            return;
        }
        CosmicFireball.shoot(level, this, tip, target.getBoundingBox().getCenter(), 1.25F);
        this.sound(ModSounds.FIRE_SHOOT, 2.0F, 0.8F + since / 9 * 0.08F);
    }

    // ------------------------------------------------------------------ ice prison + fireball

    private void tickIce(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.standStill();
        int warning = Config.ICE_WARNING.get();
        if (this.attackTicks <= warning) {
            this.face(target);
            boolean locked = this.attackTicks > warning - 8;
            if (!locked || this.iceSpot == null) this.iceSpot = Magic.floorUnder(level, target.position()); // the ring follows you...
            if (this.attackTicks == warning - 7) this.playAt(level, this.iceSpot, ModSounds.ICE_CHARGE, 1.2F, 1.8F); // ...and stops: move!
            if (this.attackTicks % 2 == 0) {
                Magic.ring(level, this.iceSpot, 1.5, ParticleTypes.SNOWFLAKE, 14);
                if (locked) Magic.ring(level, this.iceSpot, 1.5, Magic.dust(0x7FE0FF, 1.3F), 18);
            }
            Vec3 tip = this.castingPoint();
            level.sendParticles(ParticleTypes.SNOWFLAKE, tip.x, tip.y, tip.z, 2, 0.15, 0.15, 0.15, 0.01);
            return;
        }
        if (this.attackTicks == warning + 1) {
            LivingEntity caught = null;
            for (LivingEntity e : Magic.near(level, this.iceSpot, 1.45, 2.2)) {
                if (caught == null || e == target) caught = e;
            }
            IcePrison.spawn(level, this.iceSpot, caught, Config.ticks(Config.ICE_SECONDS));
            if (caught == null) { // you got out in time
                this.frozen = null;
                this.finish(22);
                return;
            }
            this.frozen = caught.getUUID();
            this.setWizardPose(POSE_FIRE);
            this.sound(ModSounds.FIRE_CHARGE, 1.6F, 0.9F);
            return;
        }
        LivingEntity victim = this.frozen != null && level.getEntity(this.frozen) instanceof LivingEntity e && e.isAlive() ? e : null;
        if (victim == null) {
            this.finish(24);
            return;
        }
        this.face(victim);
        int charge = this.attackTicks - warning;
        Vec3 tip = this.castingPoint();
        if (charge < 24) {
            level.sendParticles(ParticleTypes.FLAME, tip.x, tip.y, tip.z, 2 + charge / 4, 0.08 + charge * 0.012, 0.08 + charge * 0.012, 0.08 + charge * 0.012, 0.01);
            return;
        }
        CosmicFireball.shoot(level, this, tip, victim.getBoundingBox().getCenter(), 1.25F);
        this.sound(ModSounds.FIRE_SHOOT, 2.0F, 0.8F);
        this.finish(30);
    }

    // ------------------------------------------------------------------ lightning

    private void startLightning() {
        this.start(Attack.LIGHTNING, POSE_SKY);
        boolean more = this.flies() || this.isLowHealth();
        this.strikesLeft = Config.LIGHTNING_STRIKES.get() + (more ? 2 : 0);
        this.sound(ModSounds.LIGHTNING_WARNING, 2.0F, 0.7F);
    }

    private void tickLightning(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.standStill();
        this.face(target);
        Vec3 top = this.position().add(0.0, 3.1, 0.0);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, top.x, top.y, top.z, 2, 0.25, 0.25, 0.25, 0.05);
        if (this.attackTicks >= 12 && this.attackTicks % 8 == 3 && this.strikesLeft > 0) {
            this.strikesLeft--;
            Vec3 pos = target.position();
            if (this.strikesLeft % 2 == 1) { // every second one lands next to you, so running in a straight line isn't always safe
                pos = pos.add(this.random.nextDouble() * 4.0 - 2.0, 0.0, this.random.nextDouble() * 4.0 - 2.0);
            }
            pos = Magic.floorUnder(level, pos);
            this.strikes.add(new Strike(pos, this.tickCount + Config.LIGHTNING_WARNING.get()));
            this.playAt(level, pos, ModSounds.LIGHTNING_WARNING, 0.9F, 1.6F);
        }
        if (this.strikesLeft <= 0) this.finish(28);
    }

    /** Marks on the ground, then the bolt. Runs on its own, so he can already do something else. */
    private void tickStrikes(ServerLevel level) {
        for (Iterator<Strike> it = this.strikes.iterator(); it.hasNext(); ) {
            Strike strike = it.next();
            int left = strike.atTick() - this.tickCount;
            Vec3 p = strike.pos();
            if (left > 0) {
                if (left % 2 == 0) {
                    Magic.ring(level, p, 1.8, Magic.dust(Magic.GOLD, 1.2F), 16);
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y + 0.4, p.z, 3, 0.6, 0.3, 0.6, 0.02);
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
            for (LivingEntity e : Magic.near(level, p, 1.9, 3.0)) {
                this.strike(level, e, Config.LIGHTNING_DAMAGE.get().floatValue(), e.position().subtract(p), 0.25, 0.25);
            }
        }
    }

    // ------------------------------------------------------------------ block slam

    private void tickBlocks(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.standStill();
        this.face(target);
        int warning = Config.SLAM_BLOCKS_WARNING.get();
        if (this.attackTicks == 1) {
            // copies of the ground around you rise into the air: small pieces and big ones
            this.dropBlocks();
            int count = Config.SLAM_BLOCKS.get();
            double turn = this.random.nextDouble() * Math.PI * 2.0;
            for (int i = 0; i < count; i++) {
                double angle = turn + Math.PI * 2.0 * i / count;
                int size = CosmicBlock.randomSize(this.random);
                double away = 3.3 + size * 0.45;
                Vec3 spot = Magic.floorUnder(level, target.position().add(Math.cos(angle) * away, 0.5, Math.sin(angle) * away));
                this.blocks.add(CosmicBlock.lift(level, this, spot, size, 1.7 + (i % 3) * 0.6, Config.SLAM_BLOCKS_DAMAGE.get().floatValue()));
            }
        }
        if (this.attackTicks <= warning) {
            boolean locked = this.attackTicks > warning - 8;
            if (!locked || this.slamSpot == null) this.slamSpot = Magic.floorUnder(level, target.position()); // the ring follows you...
            if (this.attackTicks == warning - 7) this.playAt(level, this.slamSpot, ModSounds.BLOCK_RISE, 1.4F, 1.6F); // ...and stops: move!
            if (this.attackTicks % 2 == 0) Magic.ring(level, this.slamSpot, 2.2, Magic.dust(locked ? Magic.WHITE : Magic.GOLD, 1.4F), 24);
            return;
        }
        if (this.attackTicks == warning + 1) {
            for (CosmicBlock block : this.blocks) block.launch(this.slamSpot.add(0.0, 0.7, 0.0), 1.25F);
        }
        if (this.attackTicks >= warning + 8) this.finish(22);
    }

    void dropBlocks() {
        for (CosmicBlock block : this.blocks) block.drop(); // only the ones that still float
        this.blocks.clear();
    }

    // ------------------------------------------------------------------ staff burst (phase 1)

    private void tickBurst(ServerLevel level) {
        this.attackTicks++;
        this.standStill();
        if (this.attackTicks == 1) this.sound(ModSounds.STAFF_BURST, 1.2F, 1.6F);
        if (this.attackTicks < 15) {
            if (this.attackTicks % 2 == 0) Magic.ring(level, this.position(), 0.8 + this.attackTicks * 0.24, Magic.dust(Magic.GOLD, 1.3F), 20);
            return;
        }
        this.sound(ModSounds.STAFF_BURST, 2.0F, 0.8F);
        for (double r = 1.0; r <= 4.0; r += 1.0) Magic.ring(level, this.position(), r, ParticleTypes.END_ROD, 12);
        for (LivingEntity e : Magic.near(level, this.position(), 4.3, 2.5)) {
            this.strike(level, e, 6.0F, e.position().subtract(this.position()), 1.3, 0.45);
        }
        this.closeTicks = 0;
        this.burstPause = 160;
        this.finish(18);
    }

    // ------------------------------------------------------------------ lunge, and the lunge + block throw combo

    private void startLunge() {
        this.lungesLeft--;
        this.start(Attack.LUNGE, this.flies() ? POSE_PUNCH_READY : POSE_FIRE);
        this.sound(ModSounds.LUNGE_CHARGE, 1.6F, this.shortWindup ? 1.05F : 0.8F);
    }

    private void tickLunge(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        boolean flies = this.flies();
        Vec3 mine = this.getBoundingBox().getCenter(), theirs = target.getBoundingBox().getCenter();
        Vec3 way = theirs.subtract(mine);
        int windup = this.shortWindup ? 8 : this.isLowHealth() ? 10 : 14;
        if (this.attackTicks <= windup) {
            // pulls back a little, then shoots forward. The golden line shows where he will go
            this.face(target);
            if (flies) this.setDeltaMovement(Magic.flat(way).scale(-0.10).add(0.0, Mth.clamp(way.y * 0.18, -0.25, 0.25), 0.0));
            else this.standStill();
            this.dash = flies ? way.normalize() : Magic.flat(way);
            if (this.attackTicks % 3 == 0) Magic.dottedLine(level, mine, this.dash, Math.min(way.length(), 16.0), Magic.GOLD);
            level.sendParticles(Magic.dust(Magic.DEEP_GOLD, 1.4F), mine.x, mine.y, mine.z, 3, 0.4, 0.6, 0.4, 0.0);
            return;
        }
        int dashTicks = this.attackTicks - windup;
        if (dashTicks == 1) {
            this.setWizardPose(flies ? POSE_DASH : POSE_BURST);
            this.sound(ModSounds.FLY, 1.6F, 0.7F);
        }
        Vec3 aim = flies ? way.normalize() : Magic.flat(way);
        this.dash = this.dash.scale(0.88).add(aim.scale(0.12)).normalize(); // steers only a little: jump aside!
        this.setYRot(Magic.yRotOf(this.dash));
        this.yBodyRot = this.yHeadRot = this.getYRot();
        this.setDeltaMovement(flies ? this.dash.scale(1.45) : new Vec3(this.dash.x * 1.15, Math.min(0.0, this.getDeltaMovement().y), this.dash.z * 1.15));
        this.trail(level, Magic.GOLD);
        boolean hit = way.length() < 1.75 + target.getBbWidth() * 0.5;
        if (!hit && dashTicks <= 15 && !(dashTicks > 2 && this.horizontalCollision)) return;

        this.setDeltaMovement(this.dash.scale(hit ? -0.35 : 0.1));
        if (hit) this.ram(level, target);
        if (this.lungesLeft > 0 && canHit(target)) { // and again
            this.shortWindup = true;
            this.startLunge();
        } else if (flies && this.random.nextDouble() < Config.COMBO_CHANCE.get()) {
            this.start(Attack.THROW, POSE_THROW); // or blocks right after it
        } else {
            this.finish(14);
        }
    }

    /** Knocks you far away. */
    private void ram(ServerLevel level, LivingEntity target) {
        Vec3 push = Magic.flat(this.dash);
        if (push == Vec3.ZERO) push = Magic.flat(this.getForward());
        boolean hurt = target.hurtServer(level, this.damageSources().mobAttack(this), Config.LUNGE_DAMAGE.get().floatValue());
        boolean blocked = !hurt && StaffMagic.isBlocking(target);
        Magic.knockAway(target, push, Config.LUNGE_KNOCKBACK.get() * (blocked ? 0.4 : 1.0), blocked ? 0.25 : 0.55);
        this.playAt(level, target.position(), blocked ? ModSounds.SHIELD_HIT : ModSounds.LUNGE_HIT, 2.0F, 0.8F);
        Vec3 c = target.getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(Magic.dust(Magic.GOLD, 1.6F), c.x, c.y, c.z, 25, 0.5, 0.5, 0.5, 0.0);
    }

    /** The second half of the combo: one piece of the ground after the other. */
    private void tickThrow(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.face(target);
        this.setDeltaMovement(this.getDeltaMovement().scale(0.6));
        int count = Config.THROWN_BLOCKS.get();
        int number = this.attackTicks / 7; // one every 7 ticks
        if (this.attackTicks % 7 != 0) return;
        if (number <= count) {
            int size = CosmicBlock.randomSize(this.random);
            double side = (0.7 + size * 0.5) * (number % 2 == 0 ? 1.0 : -1.0);
            Vec3 hand = this.position().add(this.sideways(side)).add(Magic.flat(this.getForward()).scale(0.6 + size * 0.4)).add(0.0, 1.0 + size * 0.5, 0.0);
            // a copy of the ground below him flies out of his hand
            CosmicBlock.fling(level, this, Magic.floorUnder(level, this.position()), hand, target.getBoundingBox().getCenter(), size, 1.4F, Config.THROWN_BLOCKS_DAMAGE.get().floatValue());
        } else {
            this.finish(22);
        }
    }

    // ------------------------------------------------------------------ telekinesis: lifts you up and slams you everywhere

    private static final double THROW_SPEED = 1.8;

    private void tickGrab(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.standStill();
        this.face(target);
        int warning = Config.GRAB_WARNING.get();
        Vec3 body = target.getBoundingBox().getCenter();
        if (this.attackTicks <= warning) {
            // 1. the beam reaches for you and gets stronger. Hide behind something or get far away and it breaks
            float power = this.attackTicks / (float) warning;
            if (this.attackTicks % 2 == 0) Magic.beam(level, this.leftHand(), body, power, this.tickCount);
            if (this.attackTicks % 7 == 1) this.sound(ModSounds.GRAB_CHARGE, 1.4F, 0.6F + power);
            if (!this.hasLineOfSight(target) || this.distanceTo(target) > 16.0F) this.letGo();
            return;
        }
        if (this.attackTicks == warning + 1) { // got you
            this.held = target.getUUID();
            this.holdSpot = Magic.floorUnder(level, target.position()).add(0.0, 2.8, 0.0);
            this.slamming = false;
            this.grabTicks = 0;
            this.wallDirection = Vec3.ZERO;
            if (target.isPassenger()) target.stopRiding();
            this.playAt(level, body, ModSounds.GRAB_CATCH, 1.8F, 0.8F);
        }
        if (this.held == null || !this.held.equals(target.getUUID())) { // the one he held is gone
            this.letGo();
            return;
        }
        this.grabTicks++;
        if (!this.slamming) {
            // 2. up in the air. The golden line shows where you will hit
            int lift = this.slamsDone == 0 ? 20 : 12;
            Vec3 up = this.holdSpot.subtract(target.position()).scale(0.25);
            if (up.length() > 0.9) up = up.normalize().scale(0.9);
            Magic.drag(target, up.add(0.0, 0.06, 0.0));
            if (this.grabTicks % 2 == 0) {
                Magic.beam(level, this.leftHand(), body, 1.0F, this.tickCount);
                Magic.ring(level, body.add(0.0, Math.sin(this.grabTicks * 0.5) * 0.6 - 0.15, 0.0), 0.9, Magic.dust(Magic.LIGHT_GOLD, 1.2F), 10);
            }
            if (this.grabTicks == lift - 7) this.findWall(level, target);
            if (this.grabTicks >= lift - 7 && this.grabTicks % 2 == 0) {
                Magic.dottedLine(level, body, this.wallDirection, this.wallPoint.distanceTo(body), Magic.DEEP_GOLD);
                level.sendParticles(Magic.dust(Magic.WHITE, 1.6F), this.wallPoint.x, this.wallPoint.y, this.wallPoint.z, 8, 0.35, 0.35, 0.35, 0.0);
            }
            if (this.grabTicks >= lift) {
                this.slamming = true;
                this.grabTicks = 0;
                this.setWizardPose(POSE_SLAM);
                this.sound(ModSounds.GRAB_THROW, 2.0F, 0.8F);
            }
            return;
        }
        // 3. and into the wall, the ground or the ceiling
        double left = this.wallPoint.subtract(body).dot(this.wallDirection);
        double size = Math.abs(this.wallDirection.y) > 0.7 ? target.getBbHeight() * 0.5 : target.getBbWidth() * 0.5;
        if (left > size + 0.8 && this.grabTicks <= this.throwTicks + 6) {
            Magic.drag(target, this.wallDirection.scale(THROW_SPEED).add(0.0, 0.05, 0.0));
            level.sendParticles(Magic.dust(Magic.GOLD, 1.6F), body.x, body.y, body.z, 6, 0.3, 0.5, 0.3, 0.0);
            return;
        }
        this.hitWall(level, target, body);
    }

    /** Picks something to slam you into: a wall, the ground or the ceiling. Another direction every time. */
    private void findWall(ServerLevel level, LivingEntity victim) {
        Vec3 from = victim.getBoundingBox().getCenter(), last = this.wallDirection;
        List<Vec3> directions = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            double angle = Math.PI * 2.0 * i / 24.0;
            directions.add(new Vec3(Math.cos(angle), 0.0, Math.sin(angle)));
            if (i % 3 == 0) directions.add(new Vec3(Math.cos(angle), -0.75, Math.sin(angle)).normalize()); // into the ground, but further away
        }
        for (int i = 0; i < 4; i++) {
            directions.add(new Vec3(0.0, -1.0, 0.0));
            if (i < 2) directions.add(new Vec3(0.0, 1.0, 0.0));
        }
        List<BlockHitResult> hits = new ArrayList<>();
        for (Vec3 direction : directions) {
            if (direction.dot(last) > 0.8) continue;
            BlockHitResult hit = level.clip(new ClipContext(from, from.add(direction.scale(13.0)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, victim));
            double distance = hit.getLocation().distanceTo(from);
            if (hit.getType() == HitResult.Type.BLOCK && distance > 2.2) hits.add(hit);
        }
        BlockHitResult wall = hits.isEmpty()
                ? level.clip(new ClipContext(from, from.add(0.0, -12.0, 0.0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, victim))
                : hits.get(this.random.nextInt(hits.size()));
        this.wallPoint = wall.getLocation();
        Vec3 way = this.wallPoint.subtract(from);
        this.wallDirection = way.length() < 0.1 ? new Vec3(0.0, -1.0, 0.0) : way.normalize();
        this.throwTicks = (int) Math.ceil(way.length() / THROW_SPEED);
    }

    private void hitWall(ServerLevel level, LivingEntity victim, Vec3 body) {
        if (body.distanceTo(this.wallPoint) > 7.0) { // got away in the last moment (ender pearl?)
            this.letGo();
            return;
        }
        this.slamsDone++;
        boolean last = this.slamsDone >= Config.GRAB_SLAMS.get();
        Magic.hitAgain(level, victim, ModDamage.source(level, ModDamage.WALL_SLAM, this, this), (last ? Config.GRAB_LAST_DAMAGE : Config.GRAB_DAMAGE).get());
        Magic.drag(victim, this.wallDirection.scale(-0.25).add(0.0, 0.1, 0.0));

        Vec3 p = this.wallPoint;
        BlockState wall = level.getBlockState(BlockPos.containing(p.add(this.wallDirection.scale(0.3))));
        if (!wall.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, wall), p.x, p.y, p.z, last ? 120 : 60, 0.7, 0.7, 0.7, 0.2);
        level.sendParticles(ParticleTypes.EXPLOSION, p.x, p.y, p.z, last ? 3 : 1, 0.6, 0.6, 0.6, 0.0);
        level.sendParticles(Magic.dust(Magic.GOLD, 1.8F), p.x, p.y, p.z, 30, 0.9, 0.9, 0.9, 0.0);
        this.playAt(level, p, ModSounds.GRAB_SLAM, last ? 2.6F : 2.0F, last ? 0.65F : 0.9F);
        if (!last && canHit(victim)) { // that was only the beginning: back up, and into the next wall
            this.slamming = false;
            this.grabTicks = 0;
            this.setWizardPose(POSE_GRAB);
            Vec3 middle = victim.position().subtract(this.wallDirection.scale(2.5));
            this.holdSpot = Magic.floorUnder(level, new Vec3(middle.x, victim.getY(), middle.z), 16).add(0.0, 2.9, 0.0);
            return;
        }
        this.grabPause = Config.ticks(Config.GRAB_COOLDOWN);
        this.finish(26);
    }

    /** The beam breaks or he lets go: nothing happens to you. */
    private void letGo() {
        this.sound(ModSounds.GRAB_BREAK, 1.6F, 1.0F);
        this.grabPause = Config.ticks(Config.GRAB_COOLDOWN) / 2;
        this.finish(24);
    }

    // ================================================================== the fake death and the transformation

    @Override
    public void die(DamageSource source) {
        boolean unstoppable = source.is(DamageTypeTags.BYPASSES_INVULNERABILITY); // /kill and the void
        if (!unstoppable && this.level() instanceof ServerLevel level) {
            if (this.getPhase() == PHASE_ONE) {
                this.setHealth(1.0F); // not today
                this.startChange(level);
                return;
            }
            if (this.mayStandUpAgain()) { // one very hard hit: he still gets his last stand
                this.startLastStand(level);
                return;
            }
            if (this.flies() && !this.isSoul() && Config.FINALE_ENABLED.get()) this.finale = true;
        }
        this.strikes.clear();
        this.dropBlocks();
        this.held = null;
        this.entityData.set(DATA_SHIELD, false);
        this.bossBar.removeAllPlayers();
        if (this.level() instanceof ServerLevel level) this.giveBack(level);
        this.keepLootOutOfTheVoid(source);
        this.takeOffArmor(); // it never drops
        super.die(source);
    }

    /** He flies, so he could die above nothing (End, cliffs with lava...): then his loot lands next to whoever beat him. */
    private void keepLootOutOfTheVoid(DamageSource source) {
        if (!(this.level() instanceof ServerLevel level) || !this.flies()) return;
        Vec3 below = this.position().subtract(0.0, 24.0, 0.0);
        Entity killer = source.getEntity();
        if (Magic.isClear(level, this.position(), below, this) && killer != null && killer.level() == level) {
            this.setPos(killer.getX(), killer.getY() + 0.5, killer.getZ());
        }
    }

    /** Only The Cosmic Wizard drops the Star Portal Core. /kill in phase 1 drops nothing. */
    @Override
    protected void dropAllDeathLoot(ServerLevel level, DamageSource source) {
        if (this.flies()) super.dropAllDeathLoot(level, source);
    }

    private void startChange(ServerLevel level) {
        this.entityData.set(DATA_PHASE, PHASE_CHANGING);
        this.entityData.set(DATA_CHANGE, 0);
        this.entityData.set(DATA_SHIELD, false);
        this.shieldDownTicks = 0;
        this.shieldDamage = 0.0F;
        this.attack = Attack.NONE;
        this.held = null;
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
        Vec3 hands = this.position().add(Magic.flat(this.getForward()).scale(0.85)).add(0.0, 1.55 - KNEEL_DEPTH, 0.0); // he is on his knees

        // 1. he falls over. The boss bar disappears: is it over?
        if (t == 30) this.bossBar.setVisible(false);
        if (t > CHANGE_FALLEN && t < CHANGE_SITS_UP && t % 6 == 0) {
            level.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.3, getZ(), 3, 0.5, 0.1, 0.5, 0.01);
        }
        // 2. no: slowly he lifts himself up, but only to his knees. He is too weak to stand
        if (t == CHANGE_SITS_UP) {
            this.setWizardPose(POSE_KNEELING);
            this.sound(ModSounds.GET_UP, 1.8F, 0.6F);
        }
        // 3. on his knees he takes the cosmic staff in both hands...
        if (t == CHANGE_KNEELS) this.setWizardPose(POSE_STAFF_HOLD);
        // ...and bends it, slowly, for two seconds. It creaks louder and louder, golden light comes out of the cracks
        if (t >= CHANGE_BENDS && t < CHANGE_STAFF_BREAKS) {
            int bend = t - CHANGE_BENDS;
            if (bend % 7 == 0) this.sound(ModSounds.STAFF_BEND, 1.2F + bend * 0.03F, 0.6F + bend * 0.022F);
            level.sendParticles(Magic.dust(Magic.anyColor(this.random), 0.7F + bend * 0.02F), hands.x, hands.y, hands.z, 1 + bend / 8, 0.12, 0.12, 0.12, 0.0);
            if (bend > 15) level.sendParticles(ParticleTypes.END_ROD, hands.x, hands.y, hands.z, 1, 0.05, 0.05, 0.05, 0.01 + bend * 0.002);
        }
        // 4. SNAP
        if (t == CHANGE_STAFF_BREAKS) {
            this.setWizardPose(POSE_STAFF_SNAP);
            this.sound(ModSounds.STAFF_BREAK, 2.5F, 0.8F);
            this.sound(ModSounds.SHIELD_SHATTER, 2.0F, 0.6F);
            level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, Items.AMETHYST_SHARD), hands.x, hands.y, hands.z, 45, 0.3, 0.2, 0.3, 0.22);
            level.sendParticles(ParticleTypes.END_ROD, hands.x, hands.y, hands.z, 50, 0.1, 0.1, 0.1, 0.18);
            level.sendParticles(Magic.dust(Magic.GOLD, 2.0F), hands.x, hands.y, hands.z, 40, 0.5, 0.5, 0.5, 0.0);
        }
        // 5. cosmic dust swirls around him and lifts him up from his knees into the air
        if (t == CHANGE_RISE) {
            this.setNoGravity(true);
            this.setWizardPose(POSE_RISING);
            this.sound(ModSounds.RISE, 2.0F, 0.8F);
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
        // 6. the diamond armor bursts
        if (t == CHANGE_ARMOR_BREAKS) {
            this.takeOffArmor();
            this.sound(ModSounds.STAFF_BREAK, 2.0F, 0.6F);
            level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, Items.DIAMOND), getX(), getY() + 1.2, getZ(), 70, 0.35, 0.6, 0.35, 0.25);
        }
        // 7. The Cosmic Wizard
        if (t >= CHANGE_END) this.becomeCosmic(level);
    }

    private void becomeCosmic(ServerLevel level) {
        this.setPhase(PHASE_TWO);
        this.setHealth(this.getMaxHealth());
        this.attackPause = 40;
        this.punchPause = 140;
        this.grabPause = 60;
        this.stealPause = 200;
        this.lastAttack = Attack.NONE;
        this.sound(ModSounds.TRANSFORM, 3.0F, 1.0F);
        this.burst(level);
        this.pushEverybodyBack(level);
    }

    /** A harmless shock wave. */
    void pushEverybodyBack(ServerLevel level) {
        for (LivingEntity e : Magic.near(level, this.position(), 7.0, 5.0)) {
            Vec3 away = Magic.flat(e.position().subtract(this.position()));
            e.push(away.x * 1.2, 0.4, away.z * 1.2);
            e.hurtMarked = true;
        }
    }

    /** A big golden explosion that hurts nobody. */
    void burst(ServerLevel level) {
        Vec3 c = this.position().add(0.0, 1.2, 0.0);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 140, 0.4, 0.6, 0.4, 0.35);
        for (int color : Magic.COLORS) {
            level.sendParticles(Magic.dust(color, 1.8F), c.x, c.y, c.z, 30, 1.6, 1.2, 1.6, 0.0);
        }
    }

    /** Golden dust that spirals around him. */
    void cosmicSwirl(ServerLevel level, int t, double radius, double height, int arms) {
        for (int i = 0; i < arms; i++) {
            double angle = t * 0.28 + i * (Math.PI * 2.0 / arms);
            double y = this.getY() + ((t * 0.05 + i * 0.37) % 1.0) * height;
            double x = this.getX() + Math.cos(angle) * radius, z = this.getZ() + Math.sin(angle) * radius;
            level.sendParticles(Magic.dust(Magic.COLORS[(i + t / 3) % Magic.COLORS.length], 1.4F), x, y, z, 1, 0.03, 0.03, 0.03, 0.0);
            if ((t + i) % 3 == 0) level.sendParticles(ParticleTypes.END_ROD, x, y, z, 1, 0.05, 0.05, 0.05, 0.02);
        }
    }

    // ================================================================== phase 2: portal punch

    private void tickPunch(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.face(target);
        // the place where you will come out is already being loaded while he charges
        if (this.attackTicks == 1) this.trip = PortalTravel.plan(level, this.position(), this.originLevel(level), this.origin, this.random);
        Vec3 mine = this.getBoundingBox().getCenter(), theirs = target.getBoundingBox().getCenter();
        Vec3 way = theirs.subtract(mine);
        int windup = this.isLowHealth() ? 15 : 20;
        if (this.attackTicks <= windup) {
            // glides down to your height while his fist lights up. The blue line means: this punch opens a portal
            this.setDeltaMovement(0.0, Mth.clamp(way.y * 0.15, -0.2, 0.2), 0.0);
            this.dash = way.normalize();
            Vec3 fist = this.position().add(this.sideways(-0.55)).add(0.0, 1.5, 0.0);
            level.sendParticles(Magic.dust(StarPortal.BLUE, 1.0F + this.attackTicks * 0.05F), fist.x, fist.y, fist.z, 3, 0.12, 0.12, 0.12, 0.0);
            if (this.attackTicks % 3 == 0) Magic.dottedLine(level, mine, this.dash, Math.min(way.length(), 16.0), StarPortal.LIGHT_BLUE);
            return;
        }
        int dashTicks = this.attackTicks - windup;
        if (dashTicks == 1) this.setWizardPose(POSE_PUNCH);
        this.dash = this.dash.scale(0.86).add(way.normalize().scale(0.14)).normalize(); // steers only a little
        this.setDeltaMovement(this.dash.scale(1.2));
        this.trail(level, Magic.GOLD);
        if (way.length() < 1.7 + target.getBbWidth() * 0.5) {
            this.punch(level, target);
        } else if (dashTicks > 16 || (dashTicks > 3 && this.horizontalCollision)) {
            this.setDeltaMovement(Vec3.ZERO); // missed
            this.punchPause = Config.ticks(Config.PUNCH_COOLDOWN) / 2;
            this.finish(24);
        }
    }

    private void punch(ServerLevel level, LivingEntity target) {
        Vec3 push = Magic.flat(this.dash);
        if (push == Vec3.ZERO) push = Magic.flat(this.getForward());
        this.setDeltaMovement(this.dash.scale(-0.25));
        this.punchPause = Config.ticks(Config.PUNCH_COOLDOWN);

        boolean hurt = target.hurtServer(level, this.damageSources().mobAttack(this), Config.PUNCH_DAMAGE.get().floatValue());
        if (!hurt && StaffMagic.isBlocking(target)) { // well done: no portal, and he is stunned
            this.blocked(level, target, push);
            return;
        }
        this.playAt(level, target.position(), ModSounds.PUNCH_HIT, 2.0F, 0.8F);
        Vec3 c = target.getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 20, 0.2, 0.3, 0.2, 0.15);

        PortalTravel.Destination to = target.isAlive() && canBeMoved(target) && this.trip != null ? PortalTravel.land(this.trip) : null;
        if (to == null) {
            Magic.knockAway(target, push, 1.6, 0.5);
            this.finish(30);
            return;
        }
        // the star opens right behind you, looks at you, and pulls you in
        Vec3 behind = target.position().add(push.scale(1.9));
        StarPortal portal = StarPortal.open(level, behind, Magic.yRotOf(push.scale(-1.0)), 1.0F, to.level(), to.pos(), this.random.nextFloat() * 360.0F, 120);
        portal.pullIn(target);
        int seconds = Config.HOME_PORTAL_SECONDS.get();
        portal.withWayBack(seconds == 0 ? -1 : seconds * 20);
        if (Config.FOLLOW_PLAYER.get() && target instanceof ServerPlayer) {
            portal.onlyIfHeForgets(160);
            this.chasePortal = portal;
            this.chased = target.getUUID();
            this.chaseTicks = 0;
            this.exitSpot = null;
            PortalTravel.keepLoaded(level, this.position(), 3); // you are about to leave, but he still has to act here
            this.start(Attack.CHASE, POSE_FLOAT);
        } else {
            this.finish(30); // he stays here, so the way back is open at once
        }
    }

    /** You blocked his fist with your shield: he bounces back and is stunned. */
    private void blocked(ServerLevel level, LivingEntity target, Vec3 push) {
        this.playAt(level, target.position(), ModSounds.SHIELD_HIT, 1.5F, 0.8F);
        this.stun();
        this.setDeltaMovement(push.scale(-0.6));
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
        this.yHeadRot = this.yBodyRot = Magic.yRotOf(way);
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
            StarPortal.open(there, this.exitSpot.add(0.0, -0.3, 0.0), Magic.yRotOf(prey.position().subtract(this.exitSpot)), 1.0F, null, Vec3.ZERO, 0.0F, 34);
            this.setWizardPose(POSE_DASH);
            this.sound(ModSounds.FLY, 1.4F, 0.8F);
        }
        // he dives into the star
        this.setDeltaMovement(way.length() < 0.3 ? Vec3.ZERO : way.normalize().scale(Math.min(way.length(), 0.8)));
        this.trail(level, Magic.GOLD);
        if (this.chaseTicks < CHASE_DELAY + 12 || (way.length() > 1.5 && this.chaseTicks < CHASE_DELAY + 30)) return;

        star.close(); // the way is closed behind him
        if (this.exitSpot == null || this.exitSpot.distanceTo(prey.position()) > 28.0) this.exitSpot = this.findExit(there, prey);
        Vec3 c = this.getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y, c.z, 50, 0.3, 0.7, 0.3, 0.1);
        this.sound(ModSounds.PORTAL_TRAVEL, 1.4F, 0.8F);
        Vec3 out = this.exitSpot;
        this.stopChase();
        this.packUp(level);
        Entity moved = this.teleport(new TeleportTransition(there, out, Vec3.ZERO, Magic.yRotOf(prey.position().subtract(out)), 0.0F, TeleportTransition.PLACE_PORTAL_TICKET));
        if (moved instanceof CosmicWizard me) me.arriveAt(there, prey, Magic.floorUnder(there, prey.position())); // a trip to another dimension makes a new entity
    }

    private void stopChase() {
        if (this.chasePortal != null) this.chasePortal.close();
        this.chasePortal = null;
        this.chased = null;
        this.finish(16);
    }

    /** He is through: the fight goes on here. */
    private void arriveAt(ServerLevel level, ServerPlayer prey, Vec3 middle) {
        this.home = middle;
        this.fighting = true;
        this.lonelySince = -1L;
        this.attack = Attack.NONE;
        this.lastAttack = Attack.PUNCH;
        this.attackPause = 16;
        this.punchPause = Config.ticks(Config.PUNCH_COOLDOWN);
        this.setNoGravity(true);
        this.setWizardPose(POSE_DASH);
        if (prey != null) {
            this.setTarget(prey);
            this.setFocus(prey);
            this.orbit = Math.atan2(this.getZ() - prey.getZ(), this.getX() - prey.getX());
            this.setDeltaMovement(prey.position().subtract(this.position()).normalize().scale(0.5)); // shoots out of the star
        }
        this.swoopTicks = 20;
        this.sound(ModSounds.PORTAL_TRAVEL, 1.8F, 0.8F);
        this.sound(ModSounds.FIGHT_START, 1.6F, 0.8F);
        StarPortal.heIsHere(level, middle);
        PortalTravel.keepLoaded(level, this.position(), 3);
        this.refreshBossBarPlayers(level);
    }

    /** A free place in the air 6 to 9 blocks from you with enough air around it, from where he can see you. In front of you, if possible. */
    private Vec3 findExit(ServerLevel level, LivingEntity prey) {
        for (int tries = 0; tries < 40; tries++) {
            float turn = (this.random.nextFloat() - 0.5F) * (tries < 14 ? 120.0F : 360.0F);
            Vec3 spot = prey.position().add(Vec3.directionFromRotation(0.0F, prey.getYRot() + turn).scale(6.0 + this.random.nextDouble() * 3.0));
            spot = Magic.floorUnder(level, spot.add(0.0, 2.0, 0.0)).add(0.0, 1.2, 0.0);
            if (this.fitsAt(level, spot) && Magic.isClear(level, spot.add(0.0, 1.8, 0.0), prey.getEyePosition(), prey)
                    && PortalTravel.hasAir(level, BlockPos.containing(spot.add(0.0, 1.0, 0.0)), Config.MINIMUM_AIR.get())) return spot;
        }
        Vec3 above = prey.position().add(0.0, 3.2, 0.0);
        return this.fitsAt(level, above) ? above : prey.position();
    }

    private boolean fitsAt(ServerLevel level, Vec3 feet) {
        return level.noCollision(new AABB(feet.x - 0.5, feet.y, feet.z - 0.5, feet.x + 0.5, feet.y + 2.4, feet.z + 0.5));
    }

    // ================================================================== phase 2: hand combo

    /** Rushes at you and hits you with his bare hands. After every hit there is a chance (config) for another one. */
    private void tickFists(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.face(target);
        Vec3 way = target.getBoundingBox().getCenter().subtract(this.getBoundingBox().getCenter());
        double reach = 1.8 + target.getBbWidth() * 0.5;
        int windup = this.isLowHealth() ? 12 : 16;
        if (this.attackTicks <= windup) {
            // his hands light up: raise your shield or run
            this.setDeltaMovement(0.0, Mth.clamp(way.y * 0.15, -0.2, 0.2), 0.0);
            for (double side : new double[] {0.6, -0.6}) {
                Vec3 hand = this.position().add(this.sideways(side)).add(Magic.flat(this.getForward()).scale(0.4)).add(0.0, 1.5, 0.0);
                level.sendParticles(Magic.dust(Magic.GOLD, 0.8F + this.attackTicks * 0.05F), hand.x, hand.y, hand.z, 2, 0.1, 0.1, 0.1, 0.0);
            }
            return;
        }
        if (this.fistHits == 0) { // on his way to you
            int dashTicks = this.attackTicks - windup;
            if (dashTicks == 1) this.sound(ModSounds.FLY, 1.6F, 0.9F);
            if (way.length() <= reach) {
                this.fist(level, target, way);
                return;
            }
            this.setDeltaMovement(way.normalize().scale(1.15));
            this.trail(level, Magic.GOLD);
            if (dashTicks > 18 || (dashTicks > 3 && this.horizontalCollision && !this.hasLineOfSight(target))) this.finish(20); // you got away
            return;
        }
        // he stays right in front of you until the combo is over
        this.setDeltaMovement(way.length() > reach - 0.3 ? way.normalize().scale(Math.min(0.9, way.length() - reach + 0.5)) : Vec3.ZERO);
        if (this.attackTicks < this.nextFist) return;
        boolean lucky = this.random.nextDouble() < Config.at(Config.FIST_CHANCES, this.fistHits - 1, 0.0);
        if (!lucky || this.fistHits >= Config.FIST_MOST_HITS.get() || way.length() > 4.5 || !canHit(target)) {
            if (way.length() <= 4.5) Magic.knockAway(target, Magic.flat(way), 0.9, 0.35);
            this.finish(24);
            return;
        }
        this.fist(level, target, way);
    }

    private void fist(ServerLevel level, LivingEntity target, Vec3 way) {
        this.setWizardPose(this.fistHits % 2 == 0 ? POSE_FIST_RIGHT : POSE_FIST_LEFT);
        double damage = Config.at(Config.FIST_DAMAGE, this.fistHits, 20.0);
        boolean hurt = Magic.hitAgain(level, target, ModDamage.source(level, ModDamage.FIST, this, this), damage);
        if (!hurt && StaffMagic.isBlocking(target)) { // well done: the combo is over and he is stunned
            this.blocked(level, target, Magic.flat(way));
            return;
        }
        this.fistHits++;
        this.nextFist = this.attackTicks + 7;
        Vec3 c = target.getBoundingBox().getCenter();
        this.playAt(level, c, ModSounds.FIST_HIT, 1.6F, 0.7F + Math.min(8, this.fistHits) * 0.07F);
        level.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 12, 0.2, 0.3, 0.2, 0.4);
        level.sendParticles(Magic.dust(Magic.GOLD, 1.5F), c.x, c.y, c.z, 12, 0.3, 0.4, 0.3, 0.0);
        if (target.isAlive()) Magic.drag(target, Magic.flat(way).scale(0.12).add(0.0, 0.1, 0.0));
    }

    // ================================================================== phase 2: he steals your weapon

    private static boolean canSteal(LivingEntity target) {
        return Config.STEAL_ENABLED.get() && target instanceof ServerPlayer player && player.getMainHandItem().is(CAN_BE_STOLEN);
    }

    private static final int STEAL_WARNING = 20, SHOW_OFF = 12, STAB_TICKS = 13;

    private void tickSteal(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.face(target);
        Vec3 way = target.getBoundingBox().getCenter().subtract(this.getBoundingBox().getCenter());
        if (this.attackTicks <= STEAL_WARNING) {
            // 1. golden light pulls on your weapon. Put it away, hide or hit him, and he can't take it
            if (!canSteal(target) || way.length() > 14.0 || !this.hasLineOfSight(target)) {
                this.stopStealing(level);
                return;
            }
            this.standStill();
            Vec3 weapon = target.position().add(0.0, target.getBbHeight() * 0.6, 0.0).add(Magic.flat(target.getForward()).scale(0.5));
            if (this.attackTicks % 2 == 0) Magic.beam(level, this.leftHand(), weapon, this.attackTicks / (float) STEAL_WARNING, this.tickCount);
            level.sendParticles(Magic.dust(Magic.LIGHT_GOLD, 1.0F), weapon.x, weapon.y, weapon.z, 2, 0.2, 0.2, 0.2, 0.0);
            if (this.attackTicks == STEAL_WARNING && target instanceof ServerPlayer player) this.take(level, player);
            return;
        }
        if (this.getMainHandItem().isEmpty()) {
            this.stopStealing(level);
            return;
        }
        this.robbedAt = target.position();
        int t = this.attackTicks - STEAL_WARNING;
        int stabsEnd = SHOW_OFF + Config.STABS.get() * STAB_TICKS;
        if (t <= stabsEnd) {
            // 2. he stabs you with it
            int s = t <= SHOW_OFF ? 0 : (t - SHOW_OFF - 1) % STAB_TICKS;
            if (s < 7) { // comes close and pulls it back
                if (s <= 1) this.setWizardPose(POSE_STAB_READY);
                this.stabbed = false;
                double far = way.length() - 2.3;
                this.setDeltaMovement(way.normalize().scale(Mth.clamp(far * 0.3, -0.35, 0.95)));
                return;
            }
            if (s == 7) {
                this.setWizardPose(POSE_STAB);
                this.playAt(level, this.position(), ModSounds.STEAL_STAB, 1.6F, 0.9F + this.random.nextFloat() * 0.2F);
            }
            this.setDeltaMovement(s <= 9 ? way.normalize().scale(way.length() > 1.4 ? 0.9 : 0.1) : this.getDeltaMovement().scale(0.4));
            if (!this.stabbed && s <= 10 && way.length() < 2.5 + target.getBbWidth() * 0.5) {
                this.stabbed = true;
                if (Magic.hitAgain(level, target, ModDamage.source(level, ModDamage.STAB, this, this), Config.STAB_DAMAGE.get())) {
                    Vec3 c = target.getBoundingBox().getCenter();
                    level.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 20, 0.2, 0.3, 0.2, 0.3);
                }
            }
            return;
        }
        // 3. and throws it away
        this.standStill();
        if (t == stabsEnd + 1) this.setWizardPose(POSE_THROW);
        if (t < stabsEnd + 12) return;
        this.throwWeapon(level);
        this.stealPause = Config.ticks(Config.STEAL_COOLDOWN);
        this.finish(24);
    }

    private void take(ServerLevel level, ServerPlayer player) {
        ItemStack weapon = player.getMainHandItem().copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        this.setItemSlot(EquipmentSlot.MAINHAND, weapon);
        this.robbed = player.getUUID();
        this.robbedAt = player.position();
        this.playAt(level, player.position(), ModSounds.STEAL_TAKE, 2.0F, 0.8F);
        Vec3 c = this.getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 15, 0.4, 0.5, 0.4, 0.05);
        player.sendOverlayMessage(Component.translatable("message.cosmicwizard.weapon.taken", this.getTypeName(), weapon.getHoverName()));
    }

    /** It lands on solid ground somewhere around him. If there is no good place, it lands next to you. */
    private void throwWeapon(ServerLevel level) {
        ItemStack weapon = this.getMainHandItem().copy();
        ServerPlayer owner = this.robbed == null ? null : level.getServer().getPlayerList().getPlayer(this.robbed);
        int min = Config.STEAL_MIN_THROW.get(), max = Math.max(min, Config.STEAL_MAX_THROW.get());
        double floor = Magic.floorUnder(level, this.robbedAt == null ? this.position() : this.robbedAt).y;
        Vec3 spot = null;
        for (int tries = 0; tries < 60 && spot == null; tries++) {
            double angle = this.random.nextDouble() * Math.PI * 2.0, r = min + this.random.nextDouble() * (max - min);
            spot = PortalTravel.landingSpot(level, this.getX() + Math.cos(angle) * r, this.getZ() + Math.sin(angle) * r, floor);
        }
        if (spot == null) {
            this.giveBack(level);
            return;
        }
        this.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        this.robbed = null;
        Vec3 hand = this.position().add(this.sideways(-0.6)).add(0.0, 2.0, 0.0);
        FlyingWeapon.fly(level, hand, spot, weapon);
        this.sound(ModSounds.STEAL_THROW, 2.0F, 0.7F);
        if (owner != null) {
            int blocks = (int) Math.round(Magic.flatDistance(owner.level() == level ? owner.position() : this.position(), spot));
            owner.sendSystemMessage(Component.translatable("message.cosmicwizard.weapon.thrown", weapon.getHoverName(), blocks,
                    Mth.floor(spot.x), Mth.floor(spot.y), Mth.floor(spot.z)));
        }
    }

    private void stopStealing(ServerLevel level) {
        this.sound(ModSounds.GRAB_BREAK, 1.6F, 1.0F);
        this.giveBack(level);
        this.stealPause = Config.ticks(Config.STEAL_COOLDOWN) / 2;
        this.finish(20);
    }

    /** Whatever happens to him: your weapon goes back into your inventory, or it lies where you were. It is never lost. */
    void giveBack(ServerLevel level) {
        ItemStack weapon = this.getMainHandItem().copy();
        if (weapon.isEmpty()) return;
        this.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        ServerPlayer owner = this.robbed == null ? null : level.getServer().getPlayerList().getPlayer(this.robbed);
        this.robbed = null;
        if (owner != null && owner.isAlive()) owner.getInventory().placeItemBackInInventory(weapon);
        else FlyingWeapon.putDown(level, this.robbedAt == null ? this.position() : this.robbedAt, weapon);
    }

    // ================================================================== phase 2: portal step and star barrage

    private void tickStep(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.setDeltaMovement(this.getDeltaMovement().scale(0.5));
        this.face(target);
        if (this.attackTicks == 1) {
            this.stepTo = this.findStepSpot(level, target);
            if (this.stepTo == null) {
                this.finish(10);
                return;
            }
            // two linked stars: in here, out there, and the other way round
            Vec3 here = this.position();
            float lookHere = this.getYRot(), lookThere = Magic.yRotOf(target.position().subtract(this.stepTo));
            StarPortal.open(level, here.add(0.0, -0.3, 0.0), lookHere, 1.0F, level, this.stepTo.add(Magic.flat(target.position().subtract(this.stepTo)).scale(2.0)), lookThere, 70);
            StarPortal.open(level, this.stepTo.add(0.0, -0.3, 0.0), lookThere, 1.0F, level, here.add(Magic.flat(this.getForward()).scale(2.0)), lookHere, 70);
        }
        if (this.attackTicks == 12) {
            this.teleportTo(this.stepTo.x, this.stepTo.y, this.stepTo.z);
            this.setDeltaMovement(Vec3.ZERO);
            this.orbit = Math.atan2(this.getZ() - target.getZ(), this.getX() - target.getX());
            this.unseenTicks = 0;
            this.sound(ModSounds.PORTAL_TRAVEL, 1.4F, 1.0F);
        }
        if (this.attackTicks >= 18) this.finish(6);
    }

    /** A free place in the air near the target, from where he can see it. */
    private Vec3 findStepSpot(ServerLevel level, LivingEntity target) {
        for (int tries = 0; tries < 30; tries++) {
            double angle = this.random.nextDouble() * Math.PI * 2.0;
            double r = 5.0 + this.random.nextDouble() * 3.0;
            Vec3 spot = Magic.floorUnder(level, target.position().add(Math.cos(angle) * r, 0.5, Math.sin(angle) * r)).add(0.0, 1.3, 0.0);
            if (spot.distanceTo(this.home) > Config.LEASH_DISTANCE.get() + 8.0) continue;
            if (this.fitsAt(level, spot) && Magic.isClear(level, spot.add(0.0, 1.8, 0.0), target.getEyePosition(), target)) return spot;
        }
        return null;
    }

    private void tickStars(ServerLevel level, LivingEntity target) {
        this.attackTicks++;
        this.flyTo(new Vec3(getX(), Magic.floorUnder(level, target.position()).y + 2.0, getZ()), 0.2);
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
            this.playAt(level, this.starSpots.get(shot), ModSounds.STAR_SHOOT, 1.0F, 1.2F + this.random.nextFloat() * 0.3F);
        } else {
            this.finish(24);
        }
    }

    // ================================================================== 5 hearts left: back to his mansion

    boolean mayStandUpAgain() {
        return this.flies() && !this.lastStand && Config.LAST_STAND_HEALTH.get() > 0.0;
    }

    void startLastStand(ServerLevel level) {
        this.setHealth((float) Math.min(this.getMaxHealth(), Config.LAST_STAND_HEALTH.get()));
        this.callEverybodyHome(level);
    }

    /** Whatever he was doing: it is over. */
    void dropEverything(ServerLevel level) {
        this.giveBack(level);
        this.held = null;
        this.strikes.clear();
        this.dropBlocks();
        this.shieldDownTicks = 0;
        this.shieldDamage = 0.0F;
        this.removeAllEffects();
    }

    /** The fight goes on in his mansion, and it will end there. */
    void callEverybodyHome(ServerLevel level) {
        this.lastStand = true;
        this.dropEverything(level);
        if (this.origin == null) this.setOrigin(level, this.position());
        this.start(Attack.HOMECOMING, POSE_LAST_STAND);
        this.sound(ModSounds.LAST_STAND, 3.0F, 0.7F);
        this.sound(ModSounds.RISE, 1.6F, 1.2F);
        PortalTravel.keepLoaded(this.originLevel(level), this.origin, 3);
        PortalTravel.keepLoaded(level, this.position(), 3);
    }

    /** Nobody can hurt him now. Star portals pull everybody who fights against him into his mansion, and he follows. */
    private void tickHomecoming(ServerLevel level) {
        this.attackTicks++;
        ServerLevel mansion = this.originLevel(level);
        this.setDeltaMovement(this.getDeltaMovement().scale(0.6).add(0.0, this.attackTicks < 20 ? 0.03 : 0.0, 0.0));
        this.cosmicSwirl(level, this.attackTicks * 2, 2.0, 2.8, 5);
        if (this.attackTicks == 26) {
            for (ServerPlayer player : List.copyOf(level.players())) {
                if (!this.isGoodTarget(player) || (level == mansion && this.isInMansion(player))) continue;
                Vec3 spot = PortalTravel.spotNear(mansion, this.origin, 4.0, 9.0, this.random);
                if (spot == null) spot = this.origin;
                Vec3 behind = Magic.flat(player.getForward()).scale(-1.9);
                if (player.isPassenger()) player.stopRiding();
                StarPortal.open(level, player.position().add(behind), Magic.yRotOf(behind.scale(-1.0)), 1.0F, mansion, spot, Magic.yRotOf(this.origin.subtract(spot)), 90).pullIn(player);
            }
            if (level != mansion || !this.isInMansion(this)) {
                this.openWayHome(level); // he uses it too, and so can everybody who got away from the other stars
                StarPortal.open(mansion, this.origin.add(0.0, 0.7, 0.0), this.getYRot(), 1.0F, null, Vec3.ZERO, 0.0F, 46);
            }
        }
        if (this.attackTicks < 48) return;
        this.finish(30);
        CosmicWizard me = level == mansion && this.isInMansion(this) ? this : this.jumpHome(level);
        if (me != null) me.fightAtHome(mansion);
    }

    /** Close to the place where the fight has started. */
    boolean isInMansion(Entity e) {
        return Magic.flatDistance(e.position(), this.origin) < 15.0 && Math.abs(e.getY() - this.origin.y) < 6.0;
    }

    private void fightAtHome(ServerLevel level) {
        ServerPlayer prey = null;
        for (ServerPlayer player : level.players()) {
            if (canHit(player) && (prey == null || this.distanceToSqr(player) < this.distanceToSqr(prey))) prey = player;
        }
        this.arriveAt(level, prey, this.origin);
        this.burst(level);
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
            // the last form counts. Only if somebody has switched him off in the config it is The Cosmic Wizard
            if (this.isSoul() || this.flies() && !(Config.FINALE_ENABLED.get() && Config.SOUL_ENABLED.get())) ModAdvancements.giveToAllNear(level, c, 96.0, ModAdvancements.KILL_THE_WIZARD);
            boolean away = this.isAwayFromHome(level);
            if (this.finale) Finale.begin(level, c, away || this.origin == null ? Magic.floorUnder(level, this.position()) : this.origin);
            if (away) this.openWayHome(level); // a star back to his mansion, for you
            this.remove(Entity.RemovalReason.KILLED);
        }
    }

    // ================================================================== small helpers

    void setBase(Holder<Attribute> attribute, double value) {
        AttributeInstance instance = this.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    /** Phase 1: the diamond armor protects him. Phase 2: his cosmic body has some armor of its own. */
    void applyStats() {
        boolean two = this.flies();
        this.setBase(Attributes.MAX_HEALTH, two ? this.healthInPhaseTwo() : Config.PHASE1_HEALTH.get());
        this.setBase(Attributes.ARMOR, two ? 10.0 : 0.0);
        this.setBase(Attributes.ARMOR_TOUGHNESS, two ? 4.0 : 0.0);
    }

    private void wearArmor() {
        this.wear(EquipmentSlot.HEAD, Items.DIAMOND_HELMET);
        this.wear(EquipmentSlot.CHEST, Items.DIAMOND_CHESTPLATE);
        this.wear(EquipmentSlot.LEGS, Items.DIAMOND_LEGGINGS);
        this.wear(EquipmentSlot.FEET, Items.DIAMOND_BOOTS);
    }

    /** A stolen weapon stays in his hand: it goes back to its owner in another way. */
    void takeOffArmor() {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot != EquipmentSlot.MAINHAND) this.setItemSlot(slot, ItemStack.EMPTY);
        }
    }

    private void wear(EquipmentSlot slot, Item item) {
        if (!this.getItemBySlot(slot).is(item)) this.setItemSlot(slot, new ItemStack(item));
    }

    /** The point where magic leaves his staff (phase 1) or his hand (phase 2). */
    Vec3 castingPoint() {
        if (this.flies()) return this.position().add(this.getForward().scale(1.1)).add(this.sideways(-0.45)).add(0.0, 1.6, 0.0);
        return this.position().add(this.getForward().scale(1.3)).add(this.sideways(-0.45)).add(0.0, 2.1, 0.0);
    }

    /** Where the telekinetic beam starts. */
    Vec3 leftHand() {
        return this.position().add(Magic.flat(this.getForward()).scale(0.9)).add(this.sideways(0.35)).add(0.0, 1.6, 0.0);
    }

    /** A flat vector to his left (positive) or right (negative). */
    Vec3 sideways(double amount) {
        float angle = this.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(Mth.cos(angle) * amount, 0.0, Mth.sin(angle) * amount);
    }

    void strike(ServerLevel level, LivingEntity victim, float damage, Vec3 away, double push, double up) {
        if (!victim.hurtServer(level, this.damageSources().mobAttack(this), damage)) return;
        Vec3 dir = Magic.flat(away);
        victim.push(dir.x * push, up, dir.z * push);
        victim.hurtMarked = true;
    }

    void sound(net.minecraftforge.registries.RegistryObject<SoundEvent> sound, float volume, float pitch) {
        ModSounds.play(this.level(), this.position().add(0.0, 1.0, 0.0), sound, volume, pitch);
    }

    void playAt(ServerLevel level, Vec3 pos, net.minecraftforge.registries.RegistryObject<SoundEvent> sound, float volume, float pitch) {
        ModSounds.play(level, pos, sound, volume, pitch);
    }

    // ================================================================== boss bar, saving, never despawning

    void styleBossBar() {
        this.bossBar.setName(this.getTypeName());
        this.bossBar.setColor(this.flies() ? this.barColorInPhaseTwo() : Config.PHASE1_BAR_COLOR.get());
        this.bossBar.setVisible(true);
    }

    void refreshBossBarPlayers(ServerLevel level) {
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
        boolean gone = reason == Entity.RemovalReason.KILLED || reason == Entity.RemovalReason.DISCARDED;
        if (gone && this.level() instanceof ServerLevel level) this.giveBack(level);
        super.remove(reason);
    }

    @Override
    public void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        boolean changing = this.getPhase() == PHASE_CHANGING;
        out.putInt("Phase", this.getPhase() == PHASE_ONE ? 1 : 2);
        out.putBoolean("Fighting", this.fighting);
        out.putBoolean("LastStand", this.lastStand);
        out.putLong("LonelySince", this.lonelySince);
        out.putDouble("WizardHealth", changing ? this.healthInPhaseTwo() : this.getHealth());
        out.putString("Robbed", this.robbed == null ? "" : this.robbed.toString());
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
        this.setPhase(in.getIntOr("Phase", this.firstPhase() == PHASE_TWO ? 2 : 1) == 2 ? PHASE_TWO : this.firstPhase());
        this.fighting = in.getBooleanOr("Fighting", false);
        this.lastStand = in.getBooleanOr("LastStand", false);
        double health = in.getDoubleOr("WizardHealth", 0.0);
        this.setHealth(health > 0.0 ? (float) health : this.getMaxHealth());
        this.lonelySince = in.getLongOr("LonelySince", -1L);
        String owner = in.getStringOr("Robbed", "");
        this.robbed = owner.length() == 36 ? UUID.fromString(owner) : null;
        double y = in.getDoubleOr("HomeY", -10000.0);
        if (y > -9999.0) this.home = new Vec3(in.getDoubleOr("HomeX", 0.0), y, in.getDoubleOr("HomeZ", 0.0));
        y = in.getDoubleOr("OriginY", -10000.0);
        if (y > -9999.0) {
            this.origin = new Vec3(in.getDoubleOr("OriginX", 0.0), y, in.getDoubleOr("OriginZ", 0.0));
            this.originDimension = in.getStringOr("OriginDimension", "");
        }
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

    /** How fast he moves into a pose (part of the way per tick). */
    private static float poseSpeed(int pose) {
        return switch (pose) {
            case POSE_PUNCH, POSE_FIST_RIGHT, POSE_FIST_LEFT, POSE_STAB -> 0.5F;
            case POSE_STAFF_SNAP -> 0.34F;
            case POSE_KNEELING, POSE_RISING -> 0.03F; // slowly
            case POSE_STAFF_HOLD -> 0.06F;
            default -> 0.17F;
        };
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide()) return;
        if (this.isAlive() && this.getPhase() != PHASE_CHANGING) this.yBodyRot = this.getYRot(); // his whole body turns to you, not only his head
        this.shieldSizeO = this.shieldSize;
        this.shieldSize = this.isShieldUp() ? Math.min(1.0F, this.shieldSize + 0.125F) : Math.max(0.0F, this.shieldSize - 0.15F);
        if (this.isShieldUp()) this.shieldBroken = false;
        if (this.shieldFlash > 0) this.shieldFlash--;

        int pose = this.getWizardPose();
        if (pose != this.poseTo) {
            this.poseFrom = this.poseTo;
            this.poseTo = pose;
            this.poseBlend = 0.0F;
        }
        this.poseBlendO = this.poseBlend;
        this.poseBlend = Math.min(1.0F, this.poseBlend + poseSpeed(pose));

        if (this.isAlive() && this.flies() && this.tickCount % 2 == 0) {
            this.level().addParticle(this.tickCount % 4 == 0 ? ParticleTypes.END_ROD : Magic.dust(Magic.GOLD, 0.9F),
                    this.getRandomX(0.8), this.getRandomY(), this.getRandomZ(0.8), 0.0, -0.01, 0.0);
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_SHIELD_HIT || id == EVENT_SHIELD_BREAK) {
            this.shieldFlash = 6;
            this.shieldSize = this.shieldSizeO = 1.0F; // it is there in the same moment you hit it
            this.shieldBroken = id == EVENT_SHIELD_BREAK;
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
                this.level().addParticle(Magic.dust(Magic.GOLD, 1.2F), p.x, p.y, p.z, 0.0, 0.0, 0.0);
            }
        }
    }
}
