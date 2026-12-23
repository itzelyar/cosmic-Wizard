package com.cosmicwizard.entity;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * A piece of the Wizard's energy. It rises, spirals through the hall and flies into a statue, which then wakes up.
 * When that statue dies, the same energy flies out of it again and into the middle of the hall ({@link CosmicDust}).
 */
public class CosmicEnergy extends Entity {
    /** The way from the start to the statue, and how many ticks it takes. Both sides calculate the flight themselves. */
    private static final EntityDataAccessor<Float> DATA_X = SynchedEntityData.defineId(CosmicEnergy.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_Y = SynchedEntityData.defineId(CosmicEnergy.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_Z = SynchedEntityData.defineId(CosmicEnergy.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_TIME = SynchedEntityData.defineId(CosmicEnergy.class, EntityDataSerializers.INT);

    private Vec3 start;
    private int flown;
    private UUID goal;           // the statue, or the circle of dust
    private int wakeTicks = 40;

    public CosmicEnergy(EntityType<? extends CosmicEnergy> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    /** flight = how many ticks it flies, wakeTicks = how long the statue needs to wake up after that. */
    static void send(ServerLevel level, Vec3 from, StatueMob statue, int flight, int wakeTicks) {
        fly(level, from, statue, statue.chest(), flight, wakeTicks);
    }

    /** end = where this piece will have its place in the circle when it arrives. */
    static void sendHome(ServerLevel level, Vec3 from, CosmicDust circle, Vec3 end, int flight) {
        fly(level, from, circle, end, flight, 0);
    }

    private static void fly(ServerLevel level, Vec3 from, Entity goal, Vec3 end, int flight, int wakeTicks) {
        CosmicEnergy energy = new CosmicEnergy(CosmicWizardMod.COSMIC_ENERGY.get(), level);
        energy.snapTo(from.x, from.y, from.z, 0.0F, 0.0F);
        energy.start = from;
        energy.goal = goal.getUUID();
        energy.wakeTicks = wakeTicks;
        Vec3 way = end.subtract(from);
        energy.entityData.set(DATA_X, (float) way.x);
        energy.entityData.set(DATA_Y, (float) way.y);
        energy.entityData.set(DATA_Z, (float) way.z);
        energy.entityData.set(DATA_TIME, flight);
        level.addFreshEntity(energy);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.start == null) this.start = this.position();
        int time = Math.max(1, this.entityData.get(DATA_TIME));
        this.flown++;
        double t = Math.min(1.0, this.flown / (double) time);
        // slow at first, then faster and faster, on a spiral that gets smaller at the end
        double s = t * t;
        double turn = this.getId() * 2.4 + this.flown * 0.22, wide = Math.sin(Math.PI * t) * 1.8;
        double up = 4.0 * t * (1.0 - t) * 2.6;
        this.setPos(this.start.x + this.entityData.get(DATA_X) * s + Math.cos(turn) * wide,
                this.start.y + this.entityData.get(DATA_Y) * s + up,
                this.start.z + this.entityData.get(DATA_Z) * s + Math.sin(turn) * wide);
        if (!(this.level() instanceof ServerLevel level)) {
            for (int i = 0; i < 3; i++) {
                this.level().addParticle(Magic.dust(Magic.anyColor(this.random), 1.4F), this.getRandomX(0.8), this.getRandomY(), this.getRandomZ(0.8), 0.0, 0.0, 0.0);
            }
            this.level().addParticle(ParticleTypes.END_ROD, getX(), getY() + 0.3, getZ(), 0.0, 0.0, 0.0);
            return;
        }
        if (this.flown < time) return;
        Entity goal = this.goal == null ? null : level.getEntity(this.goal);
        if (goal instanceof StatueMob statue) {
            statue.wakeUp(this.wakeTicks);
            ModSounds.play(level, this.position(), ModSounds.ENERGY_ARRIVE, 1.8F, 0.8F);
        } else if (goal instanceof CosmicDust circle) {
            circle.arrive(level);
        }
        level.sendParticles(ParticleTypes.END_ROD, getX(), getY(), getZ(), 25, 0.2, 0.3, 0.2, 0.12);
        level.sendParticles(Magic.dust(Magic.GOLD, 1.8F), getX(), getY(), getZ(), 25, 0.5, 0.6, 0.5, 0.0);
        this.discard();
    }

    // ------------------------------------------------------------------ entity basics

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_X, 0.0F);
        builder.define(DATA_Y, 0.0F);
        builder.define(DATA_Z, 0.0F);
        builder.define(DATA_TIME, 40);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        out.putString("Statue", this.goal == null ? "" : this.goal.toString());
        out.putInt("WakeTicks", this.wakeTicks);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        String id = in.getStringOr("Statue", "");
        this.goal = id.length() == 36 ? UUID.fromString(id) : null;
        this.wakeTicks = in.getIntOr("WakeTicks", 40);
        this.flown = 100000; // the game was closed while it was flying: it arrives right away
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
