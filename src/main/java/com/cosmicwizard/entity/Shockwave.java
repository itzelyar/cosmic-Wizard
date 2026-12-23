package com.cosmicwizard.entity;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModDamage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The shockwave of the Sentinel: a golden ring that races over the ground. Jump when it reaches you!
 * It only hurts players. The stone Wizards simply fly up for a second and let it pass below them.
 */
public class Shockwave extends Entity {
    /** Blocks per tick. */
    public static final double SPEED = 0.55;
    private static final EntityDataAccessor<Float> DATA_REACH = SynchedEntityData.defineId(Shockwave.class, EntityDataSerializers.FLOAT);

    private Entity owner;
    private double damage;
    private final Set<UUID> alreadyHit = new HashSet<>();

    public Shockwave(EntityType<? extends Shockwave> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    /** spared = players who were just hit by the fist itself, that's enough. */
    static void start(ServerLevel level, Entity owner, Vec3 at, double reach, double damage, List<UUID> spared) {
        Shockwave wave = new Shockwave(CosmicWizardMod.SHOCKWAVE.get(), level);
        wave.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        wave.owner = owner;
        wave.damage = damage;
        wave.alreadyHit.addAll(spared);
        wave.entityData.set(DATA_REACH, (float) reach);
        level.addFreshEntity(wave);
    }

    public float getReach() { return this.entityData.get(DATA_REACH); }

    public double getRadius(float partialTick) { return (this.tickCount + partialTick) * SPEED; }

    @Override
    public void tick() {
        super.tick();
        double radius = this.getRadius(0.0F);
        if (!(this.level() instanceof ServerLevel level)) {
            this.throwUpDust(radius);
            return;
        }
        if (radius > this.getReach()) {
            this.discard();
            return;
        }
        AABB area = new AABB(this.position(), this.position()).inflate(radius + 4.0, 6.0, radius + 4.0);
        for (StatueWizard wizard : level.getEntitiesOfClass(StatueWizard.class, area, StatueMob::isAwake)) {
            double ahead = Magic.flatDistance(wizard.position(), this.position()) - radius;
            if (ahead > -1.0 && ahead < 3.5) wizard.flyUp(); // just in time
        }
        for (ServerPlayer player : level.players()) {
            if (this.alreadyHit.contains(player.getUUID()) || !CosmicWizard.canHit(player)) continue;
            double ahead = Magic.flatDistance(player.position(), this.position()) - radius;
            if (ahead > 0.45 || ahead < -SPEED - 0.45) continue;
            double floor = Magic.floorUnder(level, player.position()).y;
            if (Math.abs(floor - this.getY()) > 3.2) continue;   // upstairs, or down in a hole
            if (player.getY() - floor > 0.35) continue;          // well jumped!
            this.alreadyHit.add(player.getUUID());
            Magic.hitAgain(level, player, ModDamage.source(level, ModDamage.SHOCKWAVE, this, this.owner), this.damage);
            Magic.knockAway(player, Magic.flat(player.position().subtract(this.position())), 0.8, 0.6);
        }
    }

    /** Client: pieces of the floor jump up where the wave is right now. */
    private void throwUpDust(double radius) {
        int count = Math.min(64, 8 + (int) (radius * 4.5));
        double turn = this.random.nextDouble() * Math.PI * 2.0;
        for (int i = 0; i < count; i++) {
            double angle = turn + Math.PI * 2.0 * i / count;
            double x = getX() + Math.cos(angle) * radius, z = getZ() + Math.sin(angle) * radius;
            BlockPos pos = BlockPos.containing(x, getY() + 0.5, z);
            for (int down = 0; down < 4; down++) {
                BlockState ground = this.level().getBlockState(pos.below());
                if (!ground.isAir()) {
                    this.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), x, pos.getY() + 0.1, z,
                            Math.cos(angle) * 0.15, 0.25 + this.random.nextDouble() * 0.2, Math.sin(angle) * 0.15);
                    if (i % 4 == 0) this.level().addParticle(Magic.dust(Magic.GOLD, 1.5F), x, pos.getY() + 0.3, z, 0.0, 0.0, 0.0);
                    break;
                }
                pos = pos.below();
            }
        }
    }

    // ------------------------------------------------------------------ entity basics

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_REACH, 14.0F);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        this.entityData.set(DATA_REACH, 0.0F); // a wave from an old save is over
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean canUsePortal(boolean ignorePassenger) {
        return false;
    }

    @Override
    public boolean displayFireAnimation() {
        return false;
    }
}
