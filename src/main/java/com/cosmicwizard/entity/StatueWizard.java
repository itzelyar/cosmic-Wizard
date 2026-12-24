package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModAdvancements;
import com.cosmicwizard.ModSounds;
import com.cosmicwizard.story.KingRealm;
import com.cosmicwizard.story.Story;
import com.cosmicwizard.portal.PortalTravel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * A stone Wizard, with a normal wooden staff in its hand. Six of them are statues in the mansion: when the Cosmic Wizard
 * dies, a part of his energy wakes them up. Later the Cosmic Soul Wizard calls many more out of the ground.
 * It keeps some distance and shoots golden bolts at you, one at a time. The more of them there are, the longer each one waits.
 * When a shockwave of the Sentinel comes, it flies up for one second and lets the wave pass.
 */
public class StatueWizard extends StatueMob {
    /** Ticks it stays in the air (1 second). */
    private static final int FLY_TICKS = 20;
    private static final int CAST_TICKS = 18;
    private static final int SHATTER_TICKS = 22;

    private int flyTicks;
    private int castTicks;
    private int castPause = 30;
    private int strafeSide = 1;
    private int strafeTicks;
    /** For friends: the game time when it disappears. */
    private long vanishAt;
    /** For friends: so long it takes until one stands there and is awake. */
    static final int ARRIVE_TICKS = 34;

    public StatueWizard(EntityType<? extends StatueWizard> type, Level level) {
        super(type, level);
        this.xpReward = 20;
        this.setBase(Attributes.MAX_HEALTH, Config.STATUE_HEALTH.get());
        this.setHealth(this.getMaxHealth());
        this.castPause = 20 + this.random.nextInt(40);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 40.0) // the real value comes from the config
                .add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.FOLLOW_RANGE, 48.0)
                .add(Attributes.ARMOR, 4.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.4)
                .add(Attributes.STEP_HEIGHT, 1.0)
                .add(Attributes.SCALE, 1.1);
    }

    @Override
    protected int statuePose() { return CosmicWizard.POSE_STATUE; }

    @Override
    protected int restPose() { return CosmicWizard.POSE_IDLE; }

    @Override
    protected float poseSpeed(int pose) { return pose == CosmicWizard.POSE_IDLE ? 0.12F : 0.2F; }

    @Override
    protected Component getTypeName() {
        if (this.isFriend()) return Component.translatable("entity.cosmicwizard.statue_wizard.friend");
        return Component.translatable(this.isStatue() ? "entity.cosmicwizard.statue_wizard.statue" : "entity.cosmicwizard.statue_wizard");
    }

    @Override
    protected void onAwake(ServerLevel level) {
        this.play(ModSounds.STATUE_WAKE, 1.6F, 0.9F + this.random.nextFloat() * 0.3F);
        this.castPause = 15 + this.random.nextInt(45); // not all of them shoot at the same time
    }

    // ------------------------------------------------------------------ the Cosmic Soul Wizard calls it out of the ground

    /** A free place for one more, up to 13 blocks from the middle and not right on top of somebody. */
    static Vec3 findSpot(ServerLevel level, Vec3 middle) { return findSpot(level, middle, 3.0, 13.0); }

    static Vec3 findSpot(ServerLevel level, Vec3 middle, double from, double to) {
        Vec3 crowded = null;
        for (int tries = 0; tries < 16; tries++) {
            Vec3 spot = PortalTravel.spotNear(level, middle, from, to, level.getRandom());
            if (spot == null) break;
            if (crowded == null) crowded = spot;
            AABB around = new AABB(spot, spot).inflate(1.2, 3.0, 1.2); // also those that are still below the ground
            boolean free = level.getEntitiesOfClass(StatueMob.class, around).isEmpty();
            for (ServerPlayer player : level.players()) free &= player.position().distanceTo(spot) > Math.min(2.5, from);
            if (free) return spot;
        }
        return crowded == null ? middle : crowded;
    }

    /** It comes out of the ground as stone and waits there for a piece of his energy. */
    static StatueWizard call(ServerLevel level, Vec3 spot, Vec3 lookAt, CosmicWizard master) {
        StatueWizard wizard = new StatueWizard(CosmicWizardMod.STATUE_WIZARD.get(), level);
        wizard.setMaster(master.getUUID());
        wizard.setBase(Attributes.MAX_HEALTH, Config.CALLED_WIZARD_HEALTH.get());
        wizard.setHealth(wizard.getMaxHealth());
        Finale.place(level, wizard, spot, lookAt, 2.4, 24);
        return wizard;
    }

    // ------------------------------------------------------------------ a player with the Cosmic Staff calls it

    static StatueWizard callFriend(ServerLevel level, Vec3 spot, ServerPlayer player, int ticks) {
        StatueWizard wizard = new StatueWizard(CosmicWizardMod.STATUE_WIZARD.get(), level);
        wizard.setFriend(player.getUUID());
        wizard.vanishAt = level.getGameTime() + ticks;
        wizard.setBase(Attributes.MAX_HEALTH, Config.STAFF_WIZARD_HEALTH.get());
        wizard.setHealth(wizard.getMaxHealth());
        StaffMagic.remember(player.getUUID(), wizard);
        Finale.place(level, wizard, spot, spot.add(player.getLookAngle().x, 0.0, player.getLookAngle().z), 2.4, 20);
        return wizard;
    }

    /** The player it fights for, or null if he isn't here. */
    private ServerPlayer caller(ServerLevel level) {
        return this.isFriend() && level.getEntity(this.getFriend()) instanceof ServerPlayer player ? player : null;
    }

    /** Friends only hurt enemies of their player: their bolts fly past his cows and villagers. */
    boolean mayFight(LivingEntity e) {
        ServerPlayer player = this.level() instanceof ServerLevel level ? this.caller(level) : null;
        return e != this && player != null && StaffMagic.isFoe(player, e);
    }

    /** The one its player fights with, or else the nearest enemy. */
    private LivingEntity findFoe(ServerLevel level) {
        LivingEntity now = this.getTarget();
        if (now != null && (now.level() != level || !this.mayFight(now) || this.distanceTo(now) > 34.0F)) now = null;
        if (now == null || this.tickCount % 15 == 0) {
            ServerPlayer player = this.caller(level);
            double best = Double.MAX_VALUE;
            now = null;
            if (player != null) {
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(26.0, 12.0, 26.0), e -> StaffMagic.isFoe(player, e))) {
                    double d = this.distanceTo(e) + (e == player.getLastHurtMob() ? -14.0 : 0.0) + (this.hasLineOfSight(e) ? 0.0 : 12.0);
                    if (d < best) {
                        now = e;
                        best = d;
                    }
                }
            }
        }
        if (this.getTarget() != now) this.setTarget(now);
        return now;
    }

    /** Nobody to fight: stays close to its player. */
    private void follow(ServerLevel level) {
        ServerPlayer player = this.caller(level);
        if (player == null || this.tickCount % 10 != 0) return;
        double distance = this.distanceTo(player);
        if (distance > 24.0 && player.onGround()) {
            Vec3 spot = findSpot(level, player.position(), 2.0, 5.0);
            this.teleportTo(spot.x, spot.y, spot.z);
        } else if (distance > 6.0) {
            this.getNavigation().moveTo(player, 1.2);
        } else {
            this.getNavigation().stop();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.isFriend() || this.isRemoved() || !(this.level() instanceof ServerLevel level)) return;
        StaffMagic.remember(this.getFriend(), this); // also after the game was closed and opened again
        if (level.getGameTime() >= this.vanishAt && this.isAlive()) this.crumble(level);
    }

    @Override
    public void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putLong("VanishAt", this.vanishAt);
    }

    @Override
    public void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        this.vanishAt = in.getLongOr("VanishAt", 0L);
    }

    /** The Cosmic Soul Wizard is dead, but the ones he has called are still here. Tells you how many are left. */
    private void countTheRest(ServerLevel level) {
        if (KingRealm.isHere(level)) return; // the last fight has its own end
        List<StatueWizard> others = level.getEntitiesOfClass(StatueWizard.class, this.getBoundingBox().inflate(80.0, 48.0, 80.0),
                other -> other != this && this.getMaster().equals(other.getMaster()));
        int alive = 0;
        for (StatueWizard other : others) {
            if (other.isAlive()) alive++;
        }
        for (StatueWizard other : others) {
            if (alive <= 3) other.setGlowingTag(true); // so you can find the last ones, even behind a wall
        }
        if (others.isEmpty()) {
            celebrate(level, this.position());
            return;
        }
        if (alive == 0) return; // the others are falling apart right now, one of them will tell you
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(this) < 80.0 * 80.0) player.sendOverlayMessage(Component.translatable("message.cosmicwizard.soul.left", alive));
        }
    }

    /** You have won: he is dead, and so are all of his stone Wizards. */
    static void celebrate(ServerLevel level, Vec3 place) {
        ModAdvancements.giveToAllNear(level, place, 96.0, ModAdvancements.KILL_THE_WIZARD); // for you too if you were dead when he died
        for (ServerPlayer player : level.players()) {
            if (player.position().distanceTo(place) > 80.0) continue;
            player.sendOverlayMessage(Component.translatable("message.cosmicwizard.soul.over"));
            ModSounds.play(level, player.position(), ModSounds.VICTORY, 1.5F, 1.0F);
            level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(), 60, 1.2, 1.2, 1.2, 0.12);
            ExperienceOrb.award(level, player.position(), 500);
        }
        Story.onWizardBeaten(level, place); // the King Wizard has heard of it
    }

    private boolean isMasterAlive(ServerLevel level) {
        return level.getEntity(this.getMaster()) instanceof CosmicWizard wizard && wizard.isAlive();
    }

    // ------------------------------------------------------------------ fighting

    @Override
    protected void fight(ServerLevel level) {
        if (this.flyTicks > 0) this.tickFlying();
        LivingEntity target = this.isFriend() ? this.findFoe(level) : this.nearestPlayer(level, 48.0);
        if (this.getMaster() != null && level.getEntity(this.getMaster()) instanceof RoyalWizard master && master.getTarget() instanceof DarkLord lord) target = lord; // the Soul Wizard fights the Dark Lord, and so do they
        if (target == null) {
            this.castTicks = 0;
            if (this.flyTicks <= 0) this.setStatuePose(CosmicWizard.POSE_IDLE);
            if (this.isFriend()) this.follow(level);
            else this.getNavigation().stop();
            return;
        }
        if (this.castTicks > 0) {
            this.cast(level, target);
            return;
        }
        if (this.flyTicks > 0) {
            this.turnTo(target, 30.0F);
            return;
        }
        this.setStatuePose(CosmicWizard.POSE_IDLE);
        this.walkAround(target);
        if (--this.castPause <= 0 && this.distanceTo(target) < 26.0F && this.hasLineOfSight(target)) {
            this.castTicks = 1;
            this.play(ModSounds.STATUE_CHARGE, 1.0F, 1.1F + this.random.nextFloat() * 0.2F);
        }
    }

    /** Its staff lights up, then a golden bolt comes out of it. */
    private void cast(ServerLevel level, LivingEntity target) {
        this.turnTo(target, 30.0F);
        if (this.flyTicks <= 0) {
            this.getNavigation().stop();
            this.setStatuePose(CosmicWizard.POSE_FIRE);
        }
        Vec3 look = Magic.flat(target.position().subtract(this.position()));
        Vec3 tip = this.position().add(look.scale(1.1)).add(-look.z * 0.35, 1.75, look.x * 0.35);
        this.castTicks++;
        if (this.castTicks < CAST_TICKS) {
            level.sendParticles(Magic.dust(Magic.GOLD, 0.6F + this.castTicks * 0.05F), tip.x, tip.y, tip.z, 2, 0.12, 0.12, 0.12, 0.0);
            return;
        }
        StarBolt.shoot(level, this, tip, target.getBoundingBox().getCenter(), 1.05F);
        this.play(ModSounds.STATUE_SHOOT, 1.2F, 1.2F + this.random.nextFloat() * 0.2F);
        this.castTicks = 0;
        if (this.isFriend()) { // it doesn't have much time
            this.castPause = 20 + this.random.nextInt(25);
            return;
        }
        int others = level.getEntitiesOfClass(StatueWizard.class, this.getBoundingBox().inflate(24.0, 12.0, 24.0), StatueMob::isAwake).size() - 1;
        this.castPause = 45 + this.random.nextInt(40) + Math.max(0, others - 5) * 5; // 32 at once would be a wall of bolts
    }

    private void walkAround(LivingEntity target) {
        double distance = this.distanceTo(target);
        if (distance > 13.0 || !this.hasLineOfSight(target)) {
            if (this.tickCount % 10 == 0) this.getNavigation().moveTo(target, 1.0);
            return;
        }
        this.getNavigation().stop();
        if (--this.strafeTicks <= 0) {
            this.strafeTicks = 30 + this.random.nextInt(50);
            this.strafeSide = this.random.nextBoolean() ? 1 : -1;
        }
        float forward = distance < 5.5 ? -0.6F : distance > 9.0 ? 0.4F : 0.0F;
        this.getMoveControl().strafe(forward, 0.4F * this.strafeSide);
        this.turnTo(target, 30.0F);
    }

    // ------------------------------------------------------------------ the shockwave comes

    /** Up in the air for one second. */
    public void flyUp() {
        if (this.flyTicks > 0 || !this.isAwake() || !this.isAlive()) return;
        this.flyTicks = FLY_TICKS;
        this.setNoGravity(true);
        this.setStatuePose(CosmicWizard.POSE_HOP);
        this.getNavigation().stop();
        this.play(ModSounds.FLY, 0.8F, 1.4F);
    }

    private void tickFlying() {
        this.flyTicks--;
        int t = FLY_TICKS - this.flyTicks;
        double up = t <= 6 ? 0.30 : t <= FLY_TICKS - 5 ? 0.0 : -0.12;
        this.setDeltaMovement(0.0, up, 0.0);
        if (this.level() instanceof ServerLevel level && t % 2 == 0) {
            level.sendParticles(Magic.dust(Magic.GOLD, 1.1F), getX(), getY(), getZ(), 3, 0.25, 0.05, 0.25, 0.0);
        }
        if (this.flyTicks == 0) this.setNoGravity(false);
    }

    // ------------------------------------------------------------------ death: it turns back into stone and shatters

    @Override
    protected void tickDeath() {
        this.deathTime++;
        this.setNoGravity(false);
        if (!(this.level() instanceof ServerLevel level)) return;
        this.setStatuePose(CosmicWizard.POSE_STATUE);
        if (this.deathTime < SHATTER_TICKS || this.isRemoved()) return;
        Vec3 c = this.getBoundingBox().getCenter();
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, this.stone()), c.x, c.y, c.z, 120, 0.3, 0.6, 0.3, 0.12);
        level.sendParticles(Magic.dust(Magic.GOLD, 1.5F), c.x, c.y, c.z, 25, 0.4, 0.7, 0.4, 0.0);
        level.sendParticles(ParticleTypes.POOF, c.x, c.y, c.z, 12, 0.3, 0.6, 0.3, 0.02);
        this.play(ModSounds.STATUE_CRACK, 1.6F, 0.6F);
        this.giveEnergyBack(level);
        if (this.getMaster() != null && !this.isMasterAlive(level)) this.countTheRest(level);
        this.remove(Entity.RemovalReason.KILLED);
    }

    /** 0 = alive, 1 = about to fall apart. */
    public float shattering(float partialTick) {
        return this.deathTime <= 0 ? 0.0F : Mth.clamp((this.deathTime + partialTick) / SHATTER_TICKS, 0.0F, 1.0F);
    }
}
