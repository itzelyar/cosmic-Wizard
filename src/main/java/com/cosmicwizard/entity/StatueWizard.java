package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.ModSounds;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * One of the Wizard statues in the mansion, with a normal wooden staff in its hand. When the Cosmic Wizard dies, a part
 * of his energy wakes it up. Then it keeps some distance and shoots golden bolts at you, one at a time.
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
        return Component.translatable(this.isStatue() ? "entity.cosmicwizard.statue_wizard.statue" : "entity.cosmicwizard.statue_wizard");
    }

    @Override
    protected void onAwake(ServerLevel level) {
        this.play(ModSounds.STATUE_WAKE, 1.6F, 0.9F + this.random.nextFloat() * 0.3F);
        this.castPause = 15 + this.random.nextInt(45); // not all of them shoot at the same time
    }

    // ------------------------------------------------------------------ fighting

    @Override
    protected void fight(ServerLevel level) {
        if (this.flyTicks > 0) this.tickFlying();
        ServerPlayer target = this.nearestPlayer(level, 48.0);
        if (target == null) {
            this.castTicks = 0;
            if (this.flyTicks <= 0) this.setStatuePose(CosmicWizard.POSE_IDLE);
            this.getNavigation().stop();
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
    private void cast(ServerLevel level, ServerPlayer target) {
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
        this.castPause = 45 + this.random.nextInt(40);
    }

    private void walkAround(ServerPlayer target) {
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
        this.remove(Entity.RemovalReason.KILLED);
    }

    /** 0 = alive, 1 = about to fall apart. */
    public float shattering(float partialTick) {
        return this.deathTime <= 0 ? 0.0F : Mth.clamp((this.deathTime + partialTick) / SHATTER_TICKS, 0.0F, 1.0F);
    }
}
