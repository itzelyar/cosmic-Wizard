package com.cosmicwizard.entity;

import com.cosmicwizard.ModSounds;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * A statue that can come to life: the Wizard statues and the Sentinel in his mansion, and the ones that the
 * Cosmic Soul Wizard calls out of the ground.
 *
 *  STATUE  it is only stone, like a block: solid, nothing can move it and nothing can hurt it.
 *  WAKING  the energy of the dead Wizard has reached it: it shakes, golden cracks run over the stone.
 *  AWAKE   it fights, but only against players.
 *
 * Without any data (/summon, spawn egg) it is awake. In the mansion they are placed with {StatueState:0}.
 */
public abstract class StatueMob extends Monster {
    public static final int STATUE = 0, WAKING = 1, AWAKE = 2;

    private static final EntityDataAccessor<Integer> DATA_STATE = SynchedEntityData.defineId(StatueMob.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STATUE_POSE = SynchedEntityData.defineId(StatueMob.class, EntityDataSerializers.INT);
    /** How long it takes to wake up, in ticks. */
    private static final EntityDataAccessor<Integer> DATA_WAKE_TIME = SynchedEntityData.defineId(StatueMob.class, EntityDataSerializers.INT);

    private int wakeLeft;
    private int riseLeft;        // > 0: comes out of the ground
    private double riseStep;
    private Vec3 place;          // where it stands as long as it is stone
    private UUID circle;         // the circle of cosmic dust in the middle of the mansion that waits for its energy
    private UUID master;         // the Cosmic Soul Wizard who has called it (statues of the mansion have none)

    private UUID friend;         // the player with the Cosmic Staff who has called it: it fights for him

    // client: smooth animations
    public int poseFrom, poseTo;
    public float poseBlend = 1.0F, poseBlendO = 1.0F;
    /** Client: 0 = stone, 1 = the golden cracks are everywhere. */
    public float glow, glowO;

    protected StatueMob(EntityType<? extends StatueMob> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_STATE, AWAKE);
        builder.define(DATA_STATUE_POSE, 0);
        builder.define(DATA_WAKE_TIME, 40);
    }

    // ------------------------------------------------------------------ what the two kinds of statues have to say

    /** The pose of the stone. */
    protected abstract int statuePose();

    /** The pose when it stands around and is awake. */
    protected abstract int restPose();

    /** Every tick while it is awake (server). */
    protected abstract void fight(ServerLevel level);

    /** The moment it is free. */
    protected abstract void onAwake(ServerLevel level);

    /** How far it moves into a new pose per tick. */
    protected abstract float poseSpeed(int pose);

    /** What flies around when it cracks. */
    protected BlockState stone() { return Blocks.STONE_BRICKS.defaultBlockState(); }

    // ------------------------------------------------------------------ whose energy is inside

    /** When it dies, its energy flies into this circle. */
    void belongTo(CosmicDust dust) { this.circle = dust.getUUID(); }

    void setMaster(UUID master) { this.master = master; }

    UUID getMaster() { return this.master; }

    void setFriend(UUID player) { this.friend = player; }

    /** True if it fights for a player. */
    public boolean isFriend() { return this.friend != null; }

    boolean isFriendOf(UUID player) { return player.equals(this.friend); }

    UUID getFriend() { return this.friend; }

    /** It is dead: its piece of the cosmic energy flies back to the middle of the mansion. */
    protected void giveEnergyBack(ServerLevel level) {
        if (this.circle != null && level.getEntity(this.circle) instanceof CosmicDust dust) dust.collect(level, this);
    }

    /** Nothing holds it together anymore: it falls apart at once and leaves nothing behind. */
    void crumble(ServerLevel level) {
        if (this.isRemoved()) return;
        Vec3 c = this.getBoundingBox().getCenter();
        double w = this.getBbWidth() * 0.4, h = this.getBbHeight() * 0.35;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, this.stone()), c.x, c.y, c.z, (int) (40.0 + 90.0 * w), w, h, w, 0.12);
        level.sendParticles(Magic.dust(Magic.GOLD, 1.5F), c.x, c.y, c.z, 20, w, h, w, 0.0);
        this.play(ModSounds.STATUE_CRACK, 1.4F, 0.6F);
        this.discard();
    }

    /** Only the statues of the mansion have something inside. The ones he has called are pure magic: just a bit of experience. */
    @Override
    protected void dropAllDeathLoot(ServerLevel level, DamageSource source) {
        if (this.isFriend()) return; // or you could farm them
        if (this.master == null) super.dropAllDeathLoot(level, source);
        else ExperienceOrb.award(level, this.position(), 5);
    }

    // ------------------------------------------------------------------ stone, waking up, awake

    public int getState() { return this.entityData.get(DATA_STATE); }

    public boolean isStatue() { return this.getState() == STATUE; }

    public boolean isAwake() { return this.getState() == AWAKE; }

    public int getStatuePose() { return this.entityData.get(DATA_STATUE_POSE); }

    public int getWakeTime() { return Math.max(1, this.entityData.get(DATA_WAKE_TIME)); }

    protected void setStatuePose(int pose) {
        if (this.getStatuePose() != pose) this.entityData.set(DATA_STATUE_POSE, pose);
    }

    /** The place where the energy flies to. */
    public Vec3 chest() {
        return this.position().add(0.0, this.riseLeft * this.riseStep + this.getBbHeight() * 0.65, 0.0); // it may still be on its way up
    }

    /** Turns it into stone. */
    public void turnToStone() {
        this.entityData.set(DATA_STATE, STATUE);
        this.setStatuePose(this.statuePose());
        this.setInvulnerable(true); // golems and other mobs leave it alone
    }

    /** The energy has arrived. ticks = how long it takes to wake up. */
    public void wakeUp(int ticks) {
        if (!this.isStatue()) return;
        this.entityData.set(DATA_WAKE_TIME, Math.max(1, ticks));
        this.entityData.set(DATA_STATE, WAKING);
        this.wakeLeft = Math.max(1, ticks);
    }

    /** For places without statues: it starts below the ground and slowly comes out. Call it before you add it to the world. */
    public void riseFromTheGround(double depth, int ticks) {
        this.setPos(getX(), getY() - depth, getZ());
        this.riseStep = depth / ticks;
        this.riseLeft = ticks;
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /** Stone or still waking up, and not on its way out of the ground: nothing in the world moves it from its place. */
    private boolean isLikeABlock() { return !this.isAwake() && this.riseLeft <= 0; }

    /** Puts it back to where it stands, no matter what has pulled or pushed it: water, pistons, explosions, a fishing rod... */
    private void stayThere() {
        if (this.place == null || this.position().distanceTo(this.place) > 1.5) this.place = this.position(); // new here, or moved with /tp
        else if (this.position().distanceTo(this.place) > 0.0) this.setPos(this.place.x, this.place.y, this.place.z);
        this.setDeltaMovement(Vec3.ZERO);
        this.setNoGravity(true);
        if (this.isPassenger()) this.stopRiding(); // boats and minecarts pick up everybody
    }

    @Override
    public void push(double x, double y, double z) {
        if (this.isAwake()) super.push(x, y, z);
    }

    /** A statue doesn't push others away. */
    @Override
    protected void pushEntities() {
        if (this.isAwake()) super.pushEntities();
    }

    /** You can't walk through stone. This has no Override on purpose: the game only knows one of the two, depending on the version. */
    public boolean canBeCollidedWith(Entity other) {
        return this.isLikeABlock() && this.isAlive() && (other == null || !CosmicWizard.isCosmic(other));
    }

    public boolean canBeCollidedWith() { return this.canBeCollidedWith(null); }

    @Override
    public void tick() {
        boolean server = this.level() instanceof ServerLevel;
        if (server && this.isLikeABlock()) this.stayThere();
        super.tick();
        if (server && this.isLikeABlock()) this.stayThere();
        if (!this.isAwake()) { // stands as still as a stone
            this.yBodyRot = this.yBodyRotO = this.yHeadRot = this.yHeadRotO = this.getYRot();
            this.setXRot(0.0F);
        }
        this.yBodyRot = this.getYRot(); // the whole body turns, not only the head
        if (this.level() instanceof ServerLevel level) this.tickStatue(level);
        else this.animate();
    }

    private void tickStatue(ServerLevel level) {
        if (this.riseLeft > 0) {
            this.setDeltaMovement(Vec3.ZERO);
            this.setPos(getX(), getY() + this.riseStep, getZ());
            Vec3 top = new Vec3(getX(), getY() + this.riseStep * (this.riseLeft - 1), getZ());
            double wide = this.getBbWidth() * 0.6;
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, this.stone()), top.x, top.y + 0.1, top.z, 12, wide, 0.1, wide, 0.1);
            if (this.riseLeft % 8 == 0) this.play(ModSounds.STATUE_CRACK, 1.0F, 0.6F);
            if (--this.riseLeft == 0) {
                this.setPos(getX(), getY() + 0.02, getZ()); // not a hair below the floor
                this.noPhysics = false;
                this.setNoGravity(false);
            }
            return;
        }
        if (this.isStatue() && (this.master != null || this.isFriend()) && this.tickCount > 160) this.wakeUp(10); // his energy got lost on the way
        if (this.getState() != WAKING) return;
        this.wakeLeft--;
        int done = this.getWakeTime() - this.wakeLeft;
        int step = Math.max(6, this.getWakeTime() / 12);
        if (done % step == 1) { // another crack
            float progress = done / (float) this.getWakeTime();
            this.play(ModSounds.STATUE_CRACK, 1.0F + progress, 0.6F + progress * 0.5F);
            Vec3 c = this.getBoundingBox().getCenter();
            double w = this.getBbWidth() * 0.4, h = this.getBbHeight() * 0.35;
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, this.stone()), c.x, c.y, c.z, 25, w, h, w, 0.1);
            level.sendParticles(Magic.dust(Magic.GOLD, 1.3F), c.x, c.y, c.z, 10, w, h, w, 0.0);
        }
        this.whileWaking(level, done);
        if (this.wakeLeft > 0) return;
        this.entityData.set(DATA_STATE, AWAKE);
        this.setInvulnerable(false);
        this.setNoGravity(false);
        this.place = null;
        this.setStatuePose(this.restPose());
        Vec3 c = this.getBoundingBox().getCenter();
        double w = this.getBbWidth() * 0.5, h = this.getBbHeight() * 0.4;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, this.stone()), c.x, c.y, c.z, 80, w, h, w, 0.25);
        level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 30, w, h, w, 0.12);
        this.onAwake(level);
    }

    protected void whileWaking(ServerLevel level, int done) {}

    /** Client: poses, and the golden cracks. */
    private void animate() {
        int pose = this.getStatuePose();
        if (pose != this.poseTo) {
            if (this.tickCount <= 2) this.poseFrom = pose; // just came into sight: no movement
            else this.poseFrom = this.poseTo;
            this.poseTo = pose;
            this.poseBlend = 0.0F;
        }
        this.poseBlendO = this.poseBlend;
        this.poseBlend = Math.min(1.0F, this.poseBlend + this.poseSpeed(pose));
        this.glowO = this.glow;
        float target = this.isStatue() || this.deathTime > 0 ? 0.0F : 1.0F;
        float speed = this.getState() == WAKING ? 1.0F / this.getWakeTime() : 0.08F;
        this.glow = this.glow < target ? Math.min(target, this.glow + speed) : Math.max(target, this.glow - speed);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (this.isAwake() && this.isAlive()) this.fight(level);
    }

    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || !this.isAwake();
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if (DATA_STATE.equals(accessor)) this.refreshDimensions(); // the Sentinel is wider when it is awake
    }

    // ------------------------------------------------------------------ who fights whom

    /** The nearest survival player. Statues don't care about anybody else. */
    protected ServerPlayer nearestPlayer(ServerLevel level, double range) {
        ServerPlayer best = null;
        double bestDistance = range * range;
        for (ServerPlayer player : level.players()) {
            double d = this.distanceToSqr(player);
            if (d < bestDistance && CosmicWizard.canHit(player)) {
                best = player;
                bestDistance = d;
            }
        }
        if (this.getTarget() != best) this.setTarget(best);
        return best;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, amount); // /kill and the void
        Entity attacker = source.getEntity();
        if (attacker == null) return false;
        if (this.isFriend()) {
            if (this.isFriendOf(attacker.getUUID()) || attacker instanceof StatueMob other && this.friend.equals(other.friend)) return false;
        } else if (CosmicWizard.isCosmic(attacker)) {
            return false;
        }
        if (!this.isAwake()) { // stone
            this.play(ModSounds.STATUE_TOUCH, 0.8F, 0.8F + this.random.nextFloat() * 0.2F);
            return false;
        }
        return super.hurtServer(level, source, amount);
    }

    // ------------------------------------------------------------------ helpers

    protected void setBase(Holder<Attribute> attribute, double value) {
        AttributeInstance instance = this.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    protected void play(net.minecraftforge.registries.RegistryObject<SoundEvent> sound, float volume, float pitch) {
        ModSounds.play(this.level(), this.position().add(0.0, this.getBbHeight() * 0.5, 0.0), sound, volume, pitch);
    }

    /** Turns to somebody, but not faster than `speed` degrees per tick. */
    protected void turnTo(LivingEntity target, float speed) {
        float want = Magic.yRotOf(target.position().subtract(this.position()));
        float turn = Mth.clamp(Mth.wrapDegrees(want - this.getYRot()), -speed, speed);
        this.setYRot(this.getYRot() + turn);
        this.yBodyRot = this.getYRot();
        this.yHeadRot = this.getYRot();
        this.getLookControl().setLookAt(target, 30.0F, 40.0F);
    }

    // ------------------------------------------------------------------ saving, never despawning

    @Override
    public void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("StatueState", this.getState());
        out.putInt("WakeTime", this.getWakeTime());
        out.putInt("WakeLeft", this.wakeLeft);
        out.putInt("RiseLeft", this.riseLeft);
        out.putDouble("RiseStep", this.riseStep);
        out.putString("Circle", this.circle == null ? "" : this.circle.toString());
        out.putString("Friend", this.friend == null ? "" : this.friend.toString());
        out.putString("Master", this.master == null ? "" : this.master.toString());
    }

    @Override
    public void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        int state = in.getIntOr("StatueState", AWAKE);
        if (state != AWAKE) {
            this.turnToStone();
            if (state == WAKING) {
                this.wakeUp(in.getIntOr("WakeTime", 40));
                this.wakeLeft = Math.max(1, in.getIntOr("WakeLeft", 1));
            }
        } else {
            this.setStatuePose(this.restPose());
            this.setNoGravity(false);
        }
        this.riseLeft = in.getIntOr("RiseLeft", 0);
        this.riseStep = in.getDoubleOr("RiseStep", 0.0);
        this.circle = readId(in, "Circle");
        this.master = readId(in, "Master");
        this.friend = readId(in, "Friend");
        if (this.riseLeft > 0) this.noPhysics = true;
    }

    private static UUID readId(ValueInput in, String key) {
        String id = in.getStringOr(key, "");
        return id.length() == 36 ? UUID.fromString(id) : null;
    }

    @Override
    public void checkDespawn() {
        // they belong to the mansion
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
        return ModSounds.STATUE_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.STATUE_DEATH.get();
    }
}
