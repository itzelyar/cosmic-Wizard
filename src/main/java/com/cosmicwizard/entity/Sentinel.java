package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.ModDamage;
import com.cosmicwizard.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The Sentinel: the huge statue behind the Wizard's throne, more than 6 blocks tall. The last and biggest piece of his
 * energy wakes it up. It is a boss of its own, but not as strong as the Cosmic Wizard.
 *
 *  - Ground slam: both fists hit the ground and send out a shockwave. Jump over it! Its fists are stuck for a moment
 *    after that, and it takes more damage: that is your chance.
 *  - Fist: a golden ring follows you and stops, then one fist comes down on it. Don't be there.
 *  - Leap: jumps to you from far away and lands with a shockwave.
 *  - If it can't reach you, it sinks into the ground and comes out again next to you.
 *
 * It only fights against players and never hurts the stone Wizards. All numbers are in {@link Config}.
 * The Cosmic Soul Wizard builds smaller ones out of blocks: {@link GroundSentinel}.
 */
public class Sentinel extends StatueMob {
    // poses, also used by the model
    public static final int POSE_STATUE = 0;
    public static final int POSE_STAND = 1;
    public static final int POSE_ROAR = 2;
    public static final int POSE_SLAM_UP = 3;
    public static final int POSE_SLAM_DOWN = 4;
    public static final int POSE_FIST_UP_RIGHT = 5;
    public static final int POSE_FIST_DOWN_RIGHT = 6;
    public static final int POSE_FIST_UP_LEFT = 7;
    public static final int POSE_FIST_DOWN_LEFT = 8;
    public static final int POSE_CROUCH = 9;
    public static final int POSE_LEAP = 10;
    public static final int POSE_DYING = 11;

    /** Its size: the model is drawn this many times bigger than a normal one. */
    public static final double SIZE = 2.0;
    static final double WIDTH = 5.5, HEIGHT = 6.2;
    public static final int DEATH_TICKS = 64;
    /** So long it stays with its fists in the ground after a slam. */
    private static final int STUCK_TICKS = 30;
    private static final int LEAP_TICKS = 20;
    private static final int DIG_TICKS = 26;

    private enum Attack { NONE, ROAR, SLAM, FIST, LEAP, DIG }

    final ServerBossEvent bossBar;
    private Attack attack = Attack.NONE;
    private int attackTicks;
    private int pause = 20;
    private boolean again;       // a second slam or fist right after the first one
    private boolean rightFist = true;
    private boolean landed;
    private int stuckTicks;      // how long it has been trying to walk without getting anywhere
    private Vec3 lastPosition = Vec3.ZERO;
    private Vec3 spot;           // where the fist, the leap or the way through the ground ends
    private Vec3 leapFrom = Vec3.ZERO;

    public Sentinel(EntityType<? extends Sentinel> type, Level level) {
        super(type, level);
        this.bossBar = new ServerBossEvent(Mth.createInsecureUUID(this.random),
                Component.translatable("entity.cosmicwizard.sentinel"),
                BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_6);
        this.xpReward = 250;
        this.setBase(Attributes.MAX_HEALTH, Config.SENTINEL_HEALTH.get());
        this.setHealth(this.getMaxHealth());
        this.setStatuePose(POSE_STAND);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 200.0) // the real value comes from the config
                .add(Attributes.ATTACK_DAMAGE, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.26)
                .add(Attributes.FOLLOW_RANGE, 64.0)
                .add(Attributes.ARMOR, 12.0)
                .add(Attributes.ARMOR_TOUGHNESS, 4.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.STEP_HEIGHT, 1.6)
                .add(Attributes.SCALE, SIZE);
    }

    @Override
    protected int statuePose() { return POSE_STATUE; }

    @Override
    protected int restPose() { return POSE_STAND; }

    @Override
    protected float poseSpeed(int pose) {
        return switch (pose) {
            case POSE_SLAM_DOWN, POSE_FIST_DOWN_LEFT, POSE_FIST_DOWN_RIGHT -> 0.34F;
            case POSE_SLAM_UP -> 0.07F;
            case POSE_FIST_UP_LEFT, POSE_FIST_UP_RIGHT, POSE_LEAP, POSE_ROAR -> 0.12F;
            case POSE_DYING -> 0.04F;
            default -> 0.08F;
        };
    }

    @Override
    protected BlockState stone() { return Blocks.ANDESITE.defaultBlockState(); }

    @Override
    protected Component getTypeName() {
        return Component.translatable(this.isStatue() ? "entity.cosmicwizard.sentinel.statue" : "entity.cosmicwizard.sentinel");
    }

    /** Awake: as wide as the model with its arms. As stone it is narrower, or there would be an invisible wall in front of it. */
    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return this.entityData == null || this.isAwake() ? super.getDefaultDimensions(pose) : EntityDimensions.scalable(1.7F, 3.1F);
    }

    // ------------------------------------------------------------------ what a smaller one does in another way

    /** 1 = the real Sentinel. All distances and rings are multiplied by this. */
    double size() { return 1.0; }

    double fistDamage() { return Config.SENTINEL_FIST_DAMAGE.get(); }

    double waveDamage() { return Config.SHOCKWAVE_DAMAGE.get(); }

    double waveReach() { return Config.SHOCKWAVE_RADIUS.get(); }

    boolean hasBossBar() { return true; }

    BossEvent.BossBarColor barColor() { return Config.SENTINEL_BAR_COLOR.get(); }

    /** Nothing can hurt it while it roars or while it is below the ground. */
    boolean isBusy() { return this.attack == Attack.DIG || this.attack == Attack.ROAR; }

    // ------------------------------------------------------------------ waking up

    @Override
    protected void whileWaking(ServerLevel level, int done) {
        int left = this.getWakeTime() - done;
        if (done == 1) {
            for (ServerPlayer player : level.players()) {
                if (player.distanceToSqr(this) < 64.0 * 64.0) player.sendOverlayMessage(Component.translatable("message.cosmicwizard.finale.sentinel"));
            }
        }
        int step = left > 100 ? 25 : left > 40 ? 15 : 8; // the ground shakes, faster and faster
        if (done % step == 0) {
            this.play(ModSounds.SENTINEL_STEP, 2.0F, 0.5F);
            Magic.ring(level, this.position(), 2.4, new BlockParticleOption(ParticleTypes.BLOCK, this.ground(level, this.position())), 30);
        }
    }

    @Override
    protected void onAwake(ServerLevel level) {
        this.begin(Attack.ROAR, POSE_ROAR);
        this.play(ModSounds.STATUE_WAKE, 3.0F, 0.5F);
    }

    // ------------------------------------------------------------------ fighting

    @Override
    protected void fight(ServerLevel level) {
        if (this.hasBossBar() && this.tickCount % 10 == 0) this.refreshBossBar(level);
        this.bossBar.setProgress(Mth.clamp(this.attack == Attack.ROAR ? this.attackTicks / 34.0F : this.getHealth() / this.getMaxHealth(), 0.0F, 1.0F));
        ServerPlayer target = this.nearestPlayer(level, 64.0);
        switch (this.attack) {
            case ROAR -> this.tickRoar(level, target);
            case SLAM -> this.tickSlam(level, target);
            case FIST -> this.tickFist(level, target);
            case LEAP -> this.tickLeap(level, target);
            case DIG -> this.tickDig(level, target);
            default -> {
                if (target != null) this.hunt(level, target);
                else this.stopWalking();
            }
        }
    }

    /** Walks to you and decides what to do next. */
    private void hunt(ServerLevel level, ServerPlayer target) {
        this.setStatuePose(POSE_STAND);
        double distance = Magic.flatDistance(this.position(), target.position());
        double up = Math.abs(target.getY() - this.getY());
        if (distance > 3.4 * this.size()) this.walkTo(target.position(), 1.0);
        else this.turnTo(target, 8.0F);
        // does it get anywhere?
        boolean moved = Magic.flatDistance(this.position(), this.lastPosition) > 0.05;
        this.lastPosition = this.position();
        this.stuckTicks = distance > 5.0 && !moved ? this.stuckTicks + 1 : Math.max(0, this.stuckTicks - 2);
        if (moved && this.tickCount % 12 == 0) {
            this.play(ModSounds.SENTINEL_STEP, 1.4F, 0.8F);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, this.ground(level, this.position())), getX(), getY() + 0.1, getZ(), 14, 0.9, 0.1, 0.9, 0.1);
        }
        if (this.pause > 0) {
            this.pause--;
            return;
        }
        boolean room = level.noCollision(this.getBoundingBox().move(0.0, 2.5, 0.0));
        float dice = this.random.nextFloat();
        if (this.stuckTicks > 45 || distance > 28.0 || up > 7.0) this.begin(Attack.DIG, POSE_CROUCH);
        else if (distance < 6.0 * this.size()) this.begin(dice < 0.55F ? Attack.FIST : Attack.SLAM, POSE_STAND);
        else if (distance < 14.0 && dice < 0.45F) this.begin(Attack.SLAM, POSE_STAND);
        else if (room && dice < 0.80F) this.begin(Attack.LEAP, POSE_CROUCH);
        else this.pause = 12; // walks a bit further
    }

    private void begin(Attack next, int pose) {
        this.attack = next;
        this.attackTicks = 0;
        this.again = false;
        this.landed = false;
        this.spot = null;
        this.stuckTicks = 0;
        this.stopWalking();
        if (next == Attack.SLAM) pose = POSE_SLAM_UP;
        if (next == Attack.FIST) pose = this.raiseFist();
        this.setStatuePose(pose);
        if (next == Attack.SLAM || next == Attack.FIST || next == Attack.LEAP) this.play(ModSounds.SENTINEL_CHARGE, 2.0F, next == Attack.FIST ? 0.9F : 0.7F);
    }

    private void finish(int pause) {
        this.attack = Attack.NONE;
        this.attackTicks = 0;
        this.pause = this.isLowHealth() ? pause * 2 / 3 : pause;
        this.setStatuePose(POSE_STAND);
    }

    private boolean isLowHealth() {
        return this.getHealth() < this.getMaxHealth() * 0.5F;
    }

    private int raiseFist() {
        this.rightFist = !this.rightFist;
        return this.rightFist ? POSE_FIST_UP_RIGHT : POSE_FIST_UP_LEFT;
    }

    private void walkTo(Vec3 to, double speed) {
        this.getMoveControl().setWantedPosition(to.x, to.y, to.z, speed);
    }

    private void stopWalking() {
        this.getNavigation().stop();
        Vec3 v = this.getDeltaMovement();
        this.setDeltaMovement(v.x * 0.5, v.y, v.z * 0.5);
    }

    private void tickRoar(ServerLevel level, ServerPlayer target) {
        this.attackTicks++;
        this.stopWalking();
        if (this.attackTicks == 6) {
            this.play(ModSounds.SENTINEL_ROAR, 3.0F, 0.7F);
            for (double r = 2.0; r <= 8.0; r += 2.0) Magic.ring(level, this.position(), r, Magic.dust(Magic.GOLD, 2.0F), (int) (r * 7.0));
        }
        if (this.attackTicks < 34) return;
        if (target != null) this.begin(Attack.LEAP, POSE_CROUCH); // over the throne and right into the hall
        else this.finish(10);
    }

    // ------------------------------------------------------------------ ground slam

    private void tickSlam(ServerLevel level, ServerPlayer target) {
        this.attackTicks++;
        this.stopWalking();
        int windup = this.again ? 16 : this.isLowHealth() ? 21 : 27;
        double size = this.size();
        Vec3 at = Magic.floorUnder(level, this.inFront(2.75 * size).add(0.0, 0.5, 0.0));
        if (this.attackTicks <= windup) {
            // both fists go up: get ready to jump
            if (target != null && this.attackTicks < windup - 6) this.turnTo(target, 6.0F);
            if (this.attackTicks % 3 == 0) Magic.ring(level, at, 2.4 * size, Magic.dust(Magic.GOLD, 1.8F), 24);
            this.glowingFists(level, 0.7);
            return;
        }
        if (this.attackTicks == windup + 1) this.setStatuePose(POSE_SLAM_DOWN);
        if (this.attackTicks == windup + 4) {
            this.slamDown(level, at, 2.5 * size);
        }
        if (this.attackTicks < windup + STUCK_TICKS) return; // its fists are stuck: hit it!
        if (!this.again && this.isLowHealth() && this.random.nextFloat() < 0.6F) { // angry: and once more
            this.again = true;
            this.attackTicks = 0;
            this.setStatuePose(POSE_SLAM_UP);
            this.play(ModSounds.SENTINEL_CHARGE, 2.0F, 0.9F);
            return;
        }
        this.finish(24);
    }

    // ------------------------------------------------------------------ one fist, right on you

    private void tickFist(ServerLevel level, ServerPlayer target) {
        this.attackTicks++;
        int windup = this.again ? 14 : this.isLowHealth() ? 16 : 21;
        if (this.attackTicks <= windup) {
            boolean locked = this.attackTicks > windup - 7;
            if (target != null && !locked) this.spot = Magic.floorUnder(level, target.position()); // the ring follows you, then it stops: move!
            if (this.spot == null) this.spot = Magic.floorUnder(level, this.inFront(3.1 * this.size()));
            Vec3 way = this.spot.subtract(this.position());
            double distance = Magic.flatDistance(this.spot, this.position());
            double far = 7.0 * this.size();
            if (distance > far) this.spot = Magic.floorUnder(level, this.position().add(Magic.flat(way).scale(far)).add(0.0, 0.5, 0.0));
            if (this.attackTicks % 2 == 0) Magic.ring(level, this.spot, 1.9 * this.size(), Magic.dust(locked ? Magic.WHITE : Magic.GOLD, 1.7F), 22);
            this.glowingFists(level, 0.35);
            this.turnToSpot(this.spot, 14.0F);
            if (distance > 3.4 * this.size()) this.walkTo(this.spot, 1.5); // comes closer so the fist can reach you
            else this.stopWalking();
            return;
        }
        this.stopWalking();
        if (this.attackTicks == windup + 1) this.setStatuePose(this.rightFist ? POSE_FIST_DOWN_RIGHT : POSE_FIST_DOWN_LEFT);
        if (this.attackTicks == windup + 4) {
            this.crush(level, this.spot, 2.0 * this.size());
            this.quake(level, this.spot, 0.55F);
        }
        if (this.attackTicks < windup + 17) return;
        if (!this.again && this.random.nextFloat() < 0.5F) { // the other fist
            this.again = true;
            this.attackTicks = 0;
            this.spot = null;
            this.setStatuePose(this.raiseFist());
            return;
        }
        this.finish(18);
    }

    // ------------------------------------------------------------------ leap

    private void tickLeap(ServerLevel level, ServerPlayer target) {
        this.attackTicks++;
        if (this.attackTicks <= 15) {
            this.stopWalking();
            if (target != null && this.attackTicks <= 10) {
                this.turnTo(target, 12.0F);
                Vec3 way = target.position().subtract(this.position());
                double length = Math.min(24.0, Math.max(1.0, Magic.flatDistance(target.position(), this.position()) - 1.2));
                this.spot = Magic.floorUnder(level, this.position().add(Magic.flat(way).scale(length)).add(0.0, way.y + 0.5, 0.0));
            }
            if (this.spot == null) {
                this.finish(10);
                return;
            }
            if (this.attackTicks % 2 == 0) Magic.ring(level, this.spot, 3.0 * this.size(), Magic.dust(this.attackTicks > 10 ? Magic.WHITE : Magic.GOLD, 1.8F), 28);
            return;
        }
        int t = this.attackTicks - 15;
        if (t == 1) {
            this.leapFrom = this.position();
            this.setNoGravity(true);
            this.setStatuePose(POSE_LEAP);
            this.play(ModSounds.FLY, 2.0F, 0.5F);
            this.quake(level, this.position(), 0.3F);
        }
        if (t <= LEAP_TICKS) {
            double p = t / (double) LEAP_TICKS;
            Vec3 next = this.leapFrom.add(this.spot.subtract(this.leapFrom).scale(p)).add(0.0, 4.0 * p * (1.0 - p) * 4.5, 0.0);
            this.setDeltaMovement(next.subtract(this.position())); // walls stop it
            if (t % 2 == 0) Magic.ring(level, this.spot, 3.0 * this.size(), Magic.dust(Magic.WHITE, 1.8F), 28);
            return;
        }
        if (!this.landed) {
            this.setNoGravity(false);
            this.setStatuePose(POSE_SLAM_DOWN);
            this.setDeltaMovement(0.0, -1.2, 0.0);
            if (!this.onGround() && t < LEAP_TICKS + 14) return;
            this.landed = true;
            this.attackTicks = 15 + LEAP_TICKS + 14;
            this.slamDown(level, Magic.floorUnder(level, this.inFront(1.4 * this.size()).add(0.0, 0.5, 0.0)), 3.0 * this.size());
            return;
        }
        this.stopWalking();
        if (this.attackTicks >= 15 + LEAP_TICKS + 14 + STUCK_TICKS - 4) this.finish(22);
    }

    // ------------------------------------------------------------------ through the ground

    /** Can't reach you: it sinks into the ground and comes out again next to you. Nobody can hurt it during that. */
    private void tickDig(ServerLevel level, ServerPlayer target) {
        this.attackTicks++;
        int t = this.attackTicks;
        double step = (HEIGHT * this.size() + 0.6) / DIG_TICKS;
        this.setDeltaMovement(Vec3.ZERO);
        if (t == 1) {
            this.noPhysics = true;
            this.setNoGravity(true);
            this.leapFrom = this.position();
            this.play(ModSounds.SENTINEL_DIG, 2.0F, 0.7F);
        }
        if (t <= DIG_TICKS) { // down
            this.setPos(getX(), getY() - step, getZ());
            this.dirt(level, this.leapFrom);
            return;
        }
        if (t == DIG_TICKS + 1) {
            this.spot = target == null ? this.leapFrom : findRoom(level, target.position(), this.size());
            if (this.spot == null) this.spot = Magic.floorUnder(level, this.leapFrom);
            this.teleportTo(this.spot.x, this.spot.y - step * DIG_TICKS, this.spot.z);
            this.play(ModSounds.SENTINEL_DIG, 2.0F, 0.9F);
            return;
        }
        if (this.spot == null) this.spot = this.leapFrom;
        if (t <= DIG_TICKS + 14) { // the ring shows where it will come out
            if (t % 2 == 0) Magic.ring(level, this.spot, 2.2 * this.size(), Magic.dust(Magic.GOLD, 1.8F), 24);
            this.dirt(level, this.spot);
            return;
        }
        if (t <= DIG_TICKS * 2 + 14) { // up
            this.setPos(this.spot.x, Math.min(this.spot.y, getY() + step), this.spot.z);
            if (target != null) this.turnTo(target, 20.0F);
            this.dirt(level, this.spot);
            return;
        }
        this.comeOut();
        this.finish(8);
    }

    private void comeOut() {
        if (this.spot != null) this.setPos(this.spot.x, this.spot.y, this.spot.z);
        this.noPhysics = false;
        this.setNoGravity(false);
    }

    private void dirt(ServerLevel level, Vec3 at) {
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, this.ground(level, at)), at.x, at.y + 0.1, at.z, 24, 1.0, 0.1, 1.0, 0.15);
    }

    /** A place 4 to 7 blocks from you where a Sentinel of this size fits, or at least a floor. Null if there is none. */
    static Vec3 findRoom(ServerLevel level, Vec3 near, double size) {
        Vec3 fallback = null;
        for (int tries = 0; tries < 60; tries++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2.0, r = 4.0 + level.getRandom().nextDouble() * 3.0;
            Vec3 floor = Magic.floorUnder(level, near.add(Math.cos(angle) * r, 1.0, Math.sin(angle) * r));
            if (!Magic.isSolid(level, BlockPos.containing(floor.x, floor.y - 0.5, floor.z))) continue;
            if (fits(level, floor, size)) return floor;
            if (fallback == null) fallback = floor;
        }
        return fallback;
    }

    /** Enough room for the whole Sentinel? size 1 = the real one. */
    static boolean fits(ServerLevel level, Vec3 feet, double size) {
        double half = WIDTH * 0.5 * size;
        return level.noCollision(new AABB(feet.x - half, feet.y + 0.05, feet.z - half, feet.x + half, feet.y + HEIGHT * size, feet.z + half));
    }

    // ------------------------------------------------------------------ hitting

    private Vec3 inFront(double distance) {
        return this.position().add(Vec3.directionFromRotation(0.0F, this.getYRot()).scale(distance));
    }

    private void turnToSpot(Vec3 at, float speed) {
        float want = Magic.yRotOf(at.subtract(this.position()));
        this.setYRot(this.getYRot() + Mth.clamp(Mth.wrapDegrees(want - this.getYRot()), -speed, speed));
        this.yBodyRot = this.yHeadRot = this.getYRot();
    }

    /** Both fists hit the ground: everybody below them gets crushed, everybody else has to jump over the wave. */
    private void slamDown(ServerLevel level, Vec3 at, double radius) {
        List<UUID> hit = this.crush(level, at, radius);
        this.quake(level, at, (float) this.size());
        Shockwave.start(level, this, at, this.waveReach(), this.waveDamage(), hit);
    }

    /** The fist itself: hits every player who stands there. Returns who was hit. */
    private List<UUID> crush(ServerLevel level, Vec3 at, double radius) {
        List<UUID> hit = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (!CosmicWizard.canHit(player) || Magic.flatDistance(player.position(), at) > radius || Math.abs(player.getY() - at.y) > 3.0) continue;
            hit.add(player.getUUID());
            Magic.hitAgain(level, player, ModDamage.source(level, ModDamage.SENTINEL_FIST, this, this), this.fistDamage());
            Magic.knockAway(player, Magic.flat(player.position().subtract(this.position())), 1.1, 0.45);
        }
        return hit;
    }

    /** Dust, stones and noise where something heavy hits the ground. power 1 = both fists. */
    private void quake(ServerLevel level, Vec3 at, float power) {
        ModSounds.play(level, at, ModSounds.SENTINEL_SLAM, 1.2F + power * 2.0F, 1.1F - power * 0.4F);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, this.ground(level, at)), at.x, at.y + 0.2, at.z, (int) (150 * power), 1.2, 0.2, 1.2, 0.3);
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.4, at.z, (int) Math.ceil(4 * power), 1.0, 0.2, 1.0, 0.0);
        level.sendParticles(Magic.dust(Magic.GOLD, 2.2F), at.x, at.y + 0.4, at.z, (int) (40 * power), 1.4, 0.3, 1.4, 0.0);
    }

    private BlockState ground(ServerLevel level, Vec3 at) {
        BlockState state = level.getBlockState(BlockPos.containing(at.x, at.y - 0.5, at.z));
        return state.isAir() ? this.stone() : state;
    }

    private void glowingFists(ServerLevel level, double wide) {
        Vec3 p = this.position().add(0.0, 7.4 * this.size(), 0.0);
        level.sendParticles(Magic.dust(Magic.anyColor(this.random), 1.6F), p.x, p.y, p.z, 4, wide, 0.4, wide, 0.0);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (this.isAwake() && this.isBusy() && source.getEntity() != null) return false;
        boolean stuck = this.getStatuePose() == POSE_SLAM_DOWN; // its core is open
        return super.hurtServer(level, source, stuck ? amount * 1.5F : amount);
    }

    // ------------------------------------------------------------------ death: it falls apart

    @Override
    public void die(DamageSource source) {
        if (this.attack == Attack.DIG) this.comeOut();
        this.noPhysics = false;
        this.setNoGravity(false);
        this.bossBar.removeAllPlayers();
        super.die(source);
    }

    @Override
    protected void tickDeath() {
        this.deathTime++;
        if (!(this.level() instanceof ServerLevel level)) return;
        this.setStatuePose(POSE_DYING);
        this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
        Vec3 c = this.getBoundingBox().getCenter();
        if (this.deathTime % 7 == 0) {
            this.play(ModSounds.STATUE_CRACK, 2.0F, 0.5F + this.deathTime * 0.006F);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, this.stone()), c.x, c.y, c.z, 50, 1.2, 1.6, 1.2, 0.15);
            level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 12, 0.6, 1.0, 0.6, 0.15);
        }
        if (this.deathTime < DEATH_TICKS || this.isRemoved()) return;
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 2, 0.8, 0.8, 0.8, 0.0);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, this.stone()), c.x, c.y, c.z, 400, 1.3, 1.8, 1.3, 0.3);
        level.sendParticles(Magic.dust(Magic.GOLD, 2.4F), c.x, c.y, c.z, 80, 1.5, 1.8, 1.5, 0.0);
        this.play(ModSounds.SENTINEL_SLAM, 3.0F, 0.6F);
        this.giveEnergyBack(level);
        this.remove(Entity.RemovalReason.KILLED);
    }

    // ------------------------------------------------------------------ boss bar and sounds

    private void refreshBossBar(ServerLevel level) {
        this.bossBar.setColor(this.barColor());
        List<ServerPlayer> inRange = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (player.isAlive() && player.distanceToSqr(this) <= 64.0 * 64.0) inRange.add(player);
        }
        for (ServerPlayer player : List.copyOf(this.bossBar.getPlayers())) {
            if (!inRange.contains(player)) this.bossBar.removePlayer(player);
        }
        for (ServerPlayer player : inRange) this.bossBar.addPlayer(player);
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
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.SENTINEL_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.SENTINEL_DEATH.get();
    }
}
