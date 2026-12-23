package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * THE COSMIC SOUL WIZARD. When all statues are dead, their cosmic dust comes together in the middle of the mansion
 * ({@link CosmicDust}) and he is back. This time he is here to destroy you.
 *
 * He can do everything The Cosmic Wizard can do, with shorter pauses, and even more:
 *  - He calls stone Wizards out of the ground, and every one of them costs him a piece of his own energy: 4 when the
 *    fight begins, 8 when he has lost half of his health, 16 at 75 percent. At 95 percent he calls the last 32. That
 *    was all the energy he had: he dies, and you have to fight them without him.
 *  - He builds a Sentinel out of the blocks in the ground ({@link GroundSentinel}). It is weaker than the real one.
 *
 * No hit is so hard that he skips one of his calls. When he follows you through a star, his helpers come along.
 * All numbers are in {@link Config}, section soul_wizard. How he looks: client/WizardRenderer.
 */
public class SoulWizard extends CosmicWizard {
    /** So long the dust needs to turn into his body. */
    public static final int FORM_TICKS = 70;
    /** So long he reaches into the ground before the first one comes out. */
    private static final int REACH_TICKS = 16;

    /** Counts up to FORM_TICKS, then he is complete. */
    private static final EntityDataAccessor<Integer> DATA_FORM = SynchedEntityData.defineId(SoulWizard.class, EntityDataSerializers.INT);
    /** 1 = full of energy. Goes down to 0 while he gives everything to his last stone Wizards. */
    private static final EntityDataAccessor<Float> DATA_ENERGY = SynchedEntityData.defineId(SoulWizard.class, EntityDataSerializers.FLOAT);

    private int waves;             // how many times he has called stone Wizards
    private int called;            // how many of them the last time
    private int toRaise;           // how many still have to come out of the ground
    private int emptyTicks;        // how long he has been without any energy
    private boolean alone;         // he dies and no stone Wizard is left
    private int buildPause = 160;  // ticks until he can build a Sentinel
    private Vec3 buildSpot;

    public SoulWizard(EntityType<? extends SoulWizard> type, Level level) {
        super(type, level);
        this.xpReward = 0; // he leaves his experience behind in his own way, see burnOut
        this.setPhase(PHASE_TWO);
        this.setHealth(this.getMaxHealth());
    }

    public static AttributeSupplier.Builder createAttributes() {
        return CosmicWizard.createAttributes().add(Attributes.SCALE, 1.3);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_FORM, 0);
        builder.define(DATA_ENERGY, 1.0F);
    }

    /** The dust has come together. floor = the middle of the glowing star on the floor of his hall. */
    static void appear(ServerLevel level, Vec3 floor) {
        SoulWizard soul = new SoulWizard(CosmicWizardMod.SOUL_WIZARD.get(), level);
        soul.snapTo(floor.x, floor.y + 0.8, floor.z, 0.0F, 0.0F);
        soul.setOrigin(level, floor);
        soul.home = floor;
        level.addFreshEntity(soul);
    }

    // ================================================================== what is different

    @Override
    boolean isSoul() { return true; }

    @Override
    int firstPhase() { return PHASE_TWO; }

    @Override
    double healthInPhaseTwo() { return Config.SOUL_HEALTH.get(); }

    @Override
    BossEvent.BossBarColor barColorInPhaseTwo() { return Config.SOUL_BAR_COLOR.get(); }

    @Override
    int pauseAfter(int pause) { return (int) Math.round(super.pauseAfter(pause) * Config.SOUL_PAUSE.get()); }

    @Override
    protected Component getTypeName() { return Component.translatable("entity.cosmicwizard.cosmic_soul_wizard"); }

    @Override
    boolean isUntouchable() { return super.isUntouchable() || this.getForm() < FORM_TICKS || this.attack == Attack.WAVE; }

    private int getForm() { return this.entityData.get(DATA_FORM); }

    /** 0 = only dust, 1 = he is complete. */
    public float getForm(float partialTick) { return Mth.clamp((this.getForm() + partialTick) / FORM_TICKS, 0.0F, 1.0F); }

    public float getEnergy() { return this.entityData.get(DATA_ENERGY); }

    // ================================================================== the main loop

    @Override
    boolean tickFirst(ServerLevel level) {
        if (this.getForm() < FORM_TICKS) {
            this.tickForming(level);
            return true;
        }
        if (this.hasGivenEverything() && this.attack != Attack.WAVE) { // the game was closed while he called his last ones
            this.start(Attack.WAVE, POSE_LIFT_HIGH);
            this.attackTicks = REACH_TICKS;
        }
        if (this.attack == Attack.WAVE) {
            this.tickWave(level);
            return true;
        }
        if (this.buildPause > 0) this.buildPause--;
        // stone Wizards who have followed him to this place
        if (this.toRaise > 0 && this.fighting && this.getTarget() != null && this.tickCount % 2 == 0) this.raiseOne(level);
        return false;
    }

    /** Cosmic dust flies in from all sides and turns into his body. */
    private void tickForming(ServerLevel level) {
        int t = this.getForm() + 1;
        this.entityData.set(DATA_FORM, t);
        float progress = t / (float) FORM_TICKS;
        if (this.origin == null) this.setOrigin(level, Magic.floorUnder(level, this.position())); // he was summoned with a command
        this.setWizardPose(POSE_RISING);
        this.setDeltaMovement(0.0, t < 40 ? 0.02 : 0.0, 0.0);
        ServerPlayer player = this.nearest(level, 48.0);
        if (player != null) this.face(player);
        if (t % 10 == 1) this.refreshBossBarPlayers(level);
        this.bossBar.setProgress(Mth.clamp(progress, 0.0F, 1.0F));
        this.cosmicSwirl(level, t * 2, 3.4 * (1.0 - progress) + 0.4, 2.8, 7);
        if (t == 1) this.sound(ModSounds.SOUL_APPEAR, 3.0F, 0.8F);
        if (t < FORM_TICKS) return;

        this.setWizardPose(this.restPose());
        this.sound(ModSounds.TRANSFORM, 3.0F, 0.8F);
        this.burst(level);
        this.pushEverybodyBack(level);
        this.tell(level, Component.translatable("message.cosmicwizard.soul.here"));
        if (player != null) this.startFight(level, player);
    }

    @Override
    boolean beginUrgent(ServerLevel level) {
        if (!this.isWaveDue() || (this.waves == 0 && this.attackPause > 0)) return false; // a moment to look at him before it starts
        this.nextWave(level);
        return true;
    }

    @Override
    void addTickets(Lottery lottery, ServerLevel level, LivingEntity target) {
        lottery.add(Attack.BUILD, 9, Config.GROUND_SENTINEL_ENABLED.get() && this.buildPause <= 0 && this.mySentinel(level) == null);
    }

    @Override
    void begin(Attack next) {
        if (next != Attack.BUILD) {
            super.begin(next);
            return;
        }
        this.start(next, POSE_LIFT_LOW);
        this.buildSpot = null;
        this.sound(ModSounds.SOUL_BUILD, 2.0F, 0.8F);
    }

    @Override
    boolean tickOwnAttack(ServerLevel level, LivingEntity target) {
        if (this.attack != Attack.BUILD) return false;
        this.tickBuild(level, target);
        return true;
    }

    // ================================================================== he calls stone Wizards

    private static int allWaves() { return Math.min(Config.WAVE_SIZES.get().size(), Config.WAVE_DAMAGE.get().size()); }

    /** He has called the last ones, so there is nothing left of him. */
    private boolean hasGivenEverything() { return allWaves() > 0 && this.waves >= allWaves(); }

    /** The health at which he calls them the next time. */
    private float healthAtNextWave() {
        double lost = Mth.clamp(Config.at(Config.WAVE_DAMAGE, this.waves, 100.0), 0.0, 100.0);
        return (float) Math.max(1.0, this.getMaxHealth() * (1.0 - lost / 100.0));
    }

    private boolean isWaveDue() { return this.waves < allWaves() && this.getHealth() <= this.healthAtNextWave() + 0.01F; }

    @Override
    void afterHit(ServerLevel level) {
        if (!this.isWaveDue() || this.isUntouchable()) return; // a deadly hit gets here twice: first from die(), then from hurtServer
        this.setHealth(this.healthAtNextWave()); // no matter how hard you hit, he never skips a call
        if (this.attack != Attack.CHASE) this.nextWave(level); // otherwise as soon as he is through the star
    }

    @Override
    boolean mayStandUpAgain() { return this.waves < allWaves(); }

    @Override
    void startLastStand(ServerLevel level) { this.afterHit(level); }

    private void nextWave(ServerLevel level) {
        boolean last = this.waves == allWaves() - 1;
        if (last && !this.lastStand && Config.LAST_STAND_HEALTH.get() > 0.0 && (this.isAwayFromHome(level) || !this.isInMansion(this))) {
            this.callEverybodyHome(level); // the end happens where everything began. He calls them as soon as he is there
            return;
        }
        this.dropEverything(level);
        this.start(Attack.WAVE, POSE_LIFT_LOW);
        this.sound(ModSounds.SOUL_CALL, 3.0F, last ? 0.7F : 1.0F);
        int count = (int) Config.at(Config.WAVE_SIZES, this.waves, 0.0);
        this.tell(level, Component.translatable(last ? "message.cosmicwizard.soul.last" : "message.cosmicwizard.soul.calls", count));
    }

    /** Nobody can hurt him while he does this. Every two ticks another stone Wizard gets a piece of his energy. */
    private void tickWave(ServerLevel level) {
        int t = ++this.attackTicks;
        if (t % 10 == 0) this.refreshBossBarPlayers(level);
        this.setDeltaMovement(0.0, t < REACH_TICKS ? 0.05 : Math.sin(t * 0.2) * 0.012, 0.0);
        ServerPlayer player = this.nearest(level, 64.0);
        if (player != null) this.face(player);
        this.cosmicSwirl(level, t * 2, 1.9, 2.8, 5);
        if (t < REACH_TICKS) {
            Magic.ring(level, Magic.floorUnder(level, this.position()), 0.6 + t * 0.55, Magic.dust(Magic.GOLD, 1.6F), 12 + t * 3); // his magic runs through the ground
            return;
        }
        if (t == REACH_TICKS) {
            this.called = (int) Config.at(Config.WAVE_SIZES, this.waves, 0.0);
            this.toRaise += this.called;
            this.waves++;
            this.setWizardPose(POSE_LIFT_HIGH);
            this.sound(ModSounds.RISE, 2.0F, 0.6F);
        }
        boolean last = this.hasGivenEverything();
        if (this.toRaise > 0) {
            if (t % 2 == 0) this.raiseOne(level);
            if (last) this.showEnergy(Math.min(1.0F, this.toRaise / (float) Math.max(1, this.called)));
            return;
        }
        if (!last) {
            if (t > REACH_TICKS + 12) this.finish(16);
            return;
        }
        // that was all of his energy
        this.showEnergy(0.0F);
        if (++this.emptyTicks >= 24) this.burnOut(level);
    }

    private void showEnergy(float energy) {
        this.entityData.set(DATA_ENERGY, energy);
        this.bossBar.setProgress(Mth.clamp(this.getHealth() / this.getMaxHealth() * energy, 0.0F, 1.0F));
    }

    /** One stone Wizard comes out of the ground, and a piece of his energy flies into it. */
    private void raiseOne(ServerLevel level) {
        this.toRaise--;
        LivingEntity target = this.getTarget();
        Vec3 around = target == null ? this.position() : target.position();
        boolean atHome = !this.isAwayFromHome(level) && this.isInMansion(this);
        Vec3 spot = StatueWizard.findSpot(level, atHome ? this.origin : Magic.floorUnder(level, around));
        StatueWizard wizard = StatueWizard.call(level, spot, around, this);
        CosmicEnergy.send(level, this.getBoundingBox().getCenter(), wizard, 26, 10);
    }

    private void burnOut(ServerLevel level) {
        GroundSentinel sentinel = this.mySentinel(level);
        if (sentinel != null) sentinel.crumble(level); // only his energy has held the blocks together
        this.sound(ModSounds.SOUL_DEATH, 3.0F, 0.8F);
        ExperienceOrb.award(level, this.position(), 1500);
        this.setHealth(0.0F);
        this.die(this.damageSources().mobAttack(this));
    }

    /** Normally his last stone Wizard tells you that you have won. If there is none, it is over as soon as he is gone. */
    @Override
    protected void tickDeath() {
        super.tickDeath();
        if (!(this.level() instanceof ServerLevel level)) return;
        if (this.deathTime == 1) {
            this.alone = level.getEntitiesOfClass(StatueWizard.class, this.getBoundingBox().inflate(80.0, 48.0, 80.0),
                    wizard -> this.getUUID().equals(wizard.getMaster())).isEmpty();
        }
        if (this.alone && this.isRemoved()) StatueWizard.celebrate(level, this.position());
    }

    /** You still have to fight his last stone Wizards, so what he drops must not disappear in the meantime. */
    @Override
    protected void dropAllDeathLoot(ServerLevel level, DamageSource source) {
        super.dropAllDeathLoot(level, source);
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, this.getBoundingBox().inflate(2.0), e -> e.tickCount == 0)) {
            item.lifespan = Integer.MAX_VALUE;
            item.setInvulnerable(true);
            item.setGlowingTag(true);
        }
    }

    // ================================================================== he builds a Sentinel

    private void tickBuild(ServerLevel level, LivingEntity target) {
        int t = ++this.attackTicks;
        this.standStill();
        this.face(target);
        if (t == 1) {
            this.buildSpot = GroundSentinel.findPlace(level, target.position());
            if (this.buildSpot == null) { // no room for something that big
                this.buildPause = 100;
                this.finish(6);
                return;
            }
        }
        // the ring shows where it will stand. His magic tears the blocks out of the ground
        if (t % 2 == 0) {
            Magic.ring(level, this.buildSpot, 2.0, Magic.dust(Magic.GOLD, 1.7F), 24);
            Magic.beam(level, this.leftHand(), this.buildSpot.add(0.0, Math.max(0.2, (t - 12) * 0.08), 0.0), Math.min(1.0F, t / 14.0F), this.tickCount);
        }
        if (t == 14) {
            this.setWizardPose(POSE_LIFT_HIGH);
            GroundSentinel.build(level, this.buildSpot, target.position(), this);
        }
        if (t < 14 + GroundSentinel.BUILD_TICKS - 8) return;
        this.buildPause = Config.ticks(Config.GROUND_SENTINEL_COOLDOWN);
        this.finish(14);
    }

    // ================================================================== his helpers

    /** Everybody he has called or built and who is still standing. */
    private List<StatueMob> helpers(ServerLevel level) {
        return level.getEntitiesOfClass(StatueMob.class, this.getBoundingBox().inflate(80.0, 48.0, 80.0),
                helper -> helper.isAlive() && this.getUUID().equals(helper.getMaster()));
    }

    private GroundSentinel mySentinel(ServerLevel level) {
        for (StatueMob helper : this.helpers(level)) {
            if (helper instanceof GroundSentinel sentinel) return sentinel;
        }
        return null;
    }

    /** They turn into dust and come out of the ground again where he arrives. */
    @Override
    void packUp(ServerLevel here) {
        for (StatueMob helper : this.helpers(here)) {
            if (helper instanceof GroundSentinel) this.buildPause = Math.min(this.buildPause, 40); // he builds a new one there
            else this.toRaise++;
            helper.crumble(here);
        }
    }

    @Override
    void resetFight(ServerLevel level) {
        for (StatueMob helper : this.helpers(level)) helper.crumble(level);
        super.resetFight(level);
        this.waves = 0;
        this.toRaise = 0;
        this.buildPause = 160;
        this.entityData.set(DATA_ENERGY, 1.0F);
    }

    // ================================================================== small things

    private ServerPlayer nearest(ServerLevel level, double range) {
        ServerPlayer best = null;
        double bestDistance = range * range;
        for (ServerPlayer player : level.players()) {
            double d = this.distanceToSqr(player);
            if (d < bestDistance && canHit(player)) {
                best = player;
                bestDistance = d;
            }
        }
        return best;
    }

    private void tell(ServerLevel level, Component text) {
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(this) < 64.0 * 64.0) player.sendOverlayMessage(text);
        }
    }

    /** Client: he is made of dust, so he always loses some of it. */
    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide() || !this.isAlive()) return;
        for (int i = 0; i < 2; i++) {
            this.level().addParticle(Magic.dust(Magic.anyColor(this.random), 1.1F),
                    this.getRandomX(1.0), getY() + this.random.nextDouble() * 1.1, this.getRandomZ(1.0), 0.0, -0.02, 0.0);
        }
        if (this.tickCount % 3 == 0) this.level().addParticle(ParticleTypes.END_ROD, this.getRandomX(0.9), this.getRandomY(), this.getRandomZ(0.9), 0.0, 0.03, 0.0);
    }

    @Override
    public void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putBoolean("Formed", this.getForm() >= FORM_TICKS);
        out.putInt("Waves", this.waves);
        out.putInt("ToRaise", this.toRaise);
    }

    /** /summon cosmicwizard:cosmic_soul_wizard ~ ~ ~ {WizardHealth:16d,Waves:3} starts right before his last call (good for testing). */
    @Override
    public void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        this.entityData.set(DATA_FORM, in.getBooleanOr("Formed", false) ? FORM_TICKS : 0);
        this.waves = in.getIntOr("Waves", 0);
        this.toRaise = in.getIntOr("ToRaise", 0);
        if (!this.hasGivenEverything()) this.lastStand = false; // if the game was closed on his way home, he calls everybody once more
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.SOUL_HURT.get();
    }
}
