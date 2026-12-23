package com.cosmicwizard.entity;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Your weapon, right after the Wizard threw it away. It spins through the air in a high arc and can't get stuck
 * anywhere: it flies through walls and always lands at the place he picked before. There it becomes a normal item
 * again, one that glows, never disappears and can't burn.
 */
public class FlyingWeapon extends ThrowableItemProjectile {
    /** The way from the start to the landing place, and how many ticks it takes. Both sides calculate the flight themselves. */
    private static final EntityDataAccessor<Float> DATA_X = SynchedEntityData.defineId(FlyingWeapon.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_Y = SynchedEntityData.defineId(FlyingWeapon.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_Z = SynchedEntityData.defineId(FlyingWeapon.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_TIME = SynchedEntityData.defineId(FlyingWeapon.class, EntityDataSerializers.INT);

    private Vec3 start;
    private Vec3 end;
    private int flown;

    public FlyingWeapon(EntityType<? extends FlyingWeapon> type, Level level) {
        super(type, level);
    }

    public static void fly(ServerLevel level, Vec3 from, Vec3 to, ItemStack weapon) {
        FlyingWeapon flying = new FlyingWeapon(CosmicWizardMod.FLYING_WEAPON.get(), level);
        flying.setItem(weapon);
        flying.setPos(from.x, from.y, from.z);
        flying.start = from;
        flying.end = to;
        Vec3 way = to.subtract(from);
        flying.entityData.set(DATA_X, (float) way.x);
        flying.entityData.set(DATA_Y, (float) way.y);
        flying.entityData.set(DATA_Z, (float) way.z);
        flying.entityData.set(DATA_TIME, 20 + (int) (way.length() * 0.6));
        level.addFreshEntity(flying);
    }

    /** Lays an item on the ground that glows, never disappears and can't be destroyed. */
    public static void putDown(ServerLevel level, Vec3 at, ItemStack stack) {
        if (stack.isEmpty()) return;
        ItemEntity item = new ItemEntity(level, at.x, at.y + 0.3, at.z, stack);
        item.setDeltaMovement(0.0, 0.1, 0.0);
        item.lifespan = Integer.MAX_VALUE;
        item.setInvulnerable(true);
        item.setGlowingTag(true);
        level.addFreshEntity(item);
        ModSounds.play(level, at, ModSounds.STEAL_LAND, 2.0F, 0.8F);
        level.sendParticles(Magic.dust(Magic.GOLD, 1.5F), at.x, at.y + 0.5, at.z, 25, 0.4, 0.5, 0.4, 0.0);
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 0.5, at.z, 12, 0.2, 0.4, 0.2, 0.08);
    }

    @Override
    public void tick() {
        this.baseTick();
        if (this.start == null) this.start = this.position();
        Vec3 way = new Vec3(this.entityData.get(DATA_X), this.entityData.get(DATA_Y), this.entityData.get(DATA_Z));
        int time = Math.max(1, this.entityData.get(DATA_TIME));
        this.flown++;
        double t = Math.min(1.0, this.flown / (double) time);
        double up = 4.0 * t * (1.0 - t) * (3.0 + way.length() * 0.22);
        this.setPos(this.start.x + way.x * t, this.start.y + way.y * t + up, this.start.z + way.z * t);
        if (this.level() instanceof ServerLevel level) {
            if (this.flown < time) return;
            putDown(level, this.end == null ? this.position() : this.end, this.getItem().copy());
            this.discard();
        } else {
            for (int i = 0; i < 2; i++) {
                this.level().addParticle(Magic.dust(i == 0 ? Magic.GOLD : Magic.LIGHT_GOLD, 1.2F),
                        this.getRandomX(0.6), this.getRandomY(), this.getRandomZ(0.6), 0.0, 0.0, 0.0);
            }
        }
    }

    // ------------------------------------------------------------------ entity basics

    @Override
    protected Item getDefaultItem() {
        return Items.DIAMOND_SWORD;
    }

    @Override
    protected boolean canHitEntity(Entity e) {
        return false;
    }

    @Override
    public boolean canUsePortal(boolean ignorePassenger) {
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_X, 0.0F);
        builder.define(DATA_Y, 0.0F);
        builder.define(DATA_Z, 0.0F);
        builder.define(DATA_TIME, 40);
    }

    @Override
    public void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        Vec3 to = this.end == null ? this.position() : this.end;
        out.putDouble("EndX", to.x);
        out.putDouble("EndY", to.y);
        out.putDouble("EndZ", to.z);
    }

    @Override
    public void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        double y = in.getDoubleOr("EndY", -10000.0);
        if (y > -9999.0) this.end = new Vec3(in.getDoubleOr("EndX", 0.0), y, in.getDoubleOr("EndZ", 0.0));
        this.flown = 100000; // the game was closed while it was flying: it lands right away
    }
}
