package com.cosmicwizard.entity;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModDamage;
import com.cosmicwizard.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * A block that the Wizard rips out of the ground with cosmic magic. It is only a copy, the real block stays where it is.
 * Either it floats up out of the ground first and waits, or he throws it right away. It shatters when it hits something.
 */
public class CosmicBlock extends ThrowableProjectile {
    private static final EntityDataAccessor<BlockState> DATA_BLOCK = SynchedEntityData.defineId(CosmicBlock.class, EntityDataSerializers.BLOCK_STATE);
    /** False while it floats. */
    private static final EntityDataAccessor<Boolean> DATA_FLYING = SynchedEntityData.defineId(CosmicBlock.class, EntityDataSerializers.BOOLEAN);

    private static final int PURPLE = 0xA45CFF;
    /** A floating block slows down by this factor every tick. */
    private static final double SLOWS_DOWN = 0.88;

    private float damage;
    private boolean everyHitCounts;
    private int flyingTicks;

    public CosmicBlock(EntityType<? extends CosmicBlock> type, Level level) {
        super(type, level);
    }

    /**
     * Block slam: rips a copy of the block below `floor` out of the ground. It floats up (rise = how high) and waits
     * until somebody calls {@link #launch}.
     */
    public static CosmicBlock lift(ServerLevel level, LivingEntity owner, Vec3 floor, double rise, float damage) {
        CosmicBlock block = create(level, owner, floor, damage);
        block.setPos(floor.x, floor.y - 0.95, floor.z);
        block.setDeltaMovement(0.0, rise * (1.0 - SLOWS_DOWN), 0.0);
        level.addFreshEntity(block);
        return block;
    }

    /** Block throw: a copy of the block below `floor` flies out of his hand right away. Each of them hurts, even right after another hit. */
    public static void fling(ServerLevel level, LivingEntity owner, Vec3 floor, Vec3 hand, Vec3 at, float speed, float damage) {
        CosmicBlock block = create(level, owner, floor, damage);
        block.everyHitCounts = true;
        block.setPos(hand.x, hand.y - 0.49, hand.z);
        block.launch(at, speed);
        level.addFreshEntity(block);
    }

    private static CosmicBlock create(ServerLevel level, LivingEntity owner, Vec3 floor, float damage) {
        CosmicBlock block = new CosmicBlock(CosmicWizardMod.COSMIC_BLOCK.get(), level);
        block.setOwner(owner);
        block.entityData.set(DATA_BLOCK, blockBelow(level, floor));
        block.damage = damage;
        return block;
    }

    /** Which block to copy: the one you stand on, or crying obsidian if that one can't be drawn as a flying block. */
    private static BlockState blockBelow(ServerLevel level, Vec3 floor) {
        BlockPos pos = BlockPos.containing(floor.x, floor.y - 0.5, floor.z);
        BlockState state = level.getBlockState(pos);
        boolean good = !state.isAir() && state.getRenderShape() == RenderShape.MODEL && !state.hasBlockEntity()
                && !state.getCollisionShape(level, pos).isEmpty();
        return good ? state : Blocks.CRYING_OBSIDIAN.defaultBlockState();
    }

    /** Off it goes. */
    public void launch(Vec3 at, float speed) {
        if (this.isRemoved() || this.isFlying()) return;
        Vec3 way = at.subtract(this.getBoundingBox().getCenter());
        this.entityData.set(DATA_FLYING, true);
        this.shoot(way.x, way.y, way.z, speed, 0.0F);
        ModSounds.play(this.level(), this.position(), ModSounds.BLOCK_THROW, 0.9F, 0.8F + this.random.nextFloat() * 0.3F);
    }

    /** The magic is gone: a block that still floats falls apart. */
    public void drop() {
        if (!this.isFlying() && this.level() instanceof ServerLevel level) this.shatter(level);
    }

    @Override
    public void tick() {
        if (this.isFlying()) {
            super.tick();
            this.flyingTicks++;
        } else {
            this.baseTick();
            Vec3 v = this.getDeltaMovement();
            this.setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
            this.setDeltaMovement(v.scale(SLOWS_DOWN));
        }
        if (this.level() instanceof ServerLevel level) {
            // nobody launched it, or it flew into nothing
            if (this.flyingTicks > 60 || (!this.isFlying() && this.tickCount > 240)) this.shatter(level);
            return;
        }
        for (int i = 0; i < 2; i++) {
            this.level().addParticle(new DustParticleOptions(i == 0 ? PURPLE : StarPortal.BLUE, 1.1F),
                    this.getRandomX(0.7), this.getRandomY(), this.getRandomZ(0.7), 0.0, 0.0, 0.0);
        }
    }

    @Override
    protected double getDefaultGravity() {
        return 0.0;
    }

    @Override
    protected boolean canHitEntity(Entity e) {
        return super.canHitEntity(e) && !CosmicWizard.isCosmic(e);
    }

    @Override
    protected void onHit(HitResult result) {
        if (!(this.level() instanceof ServerLevel level) || this.isRemoved()) return;
        Entity direct = result instanceof EntityHitResult hit ? hit.getEntity() : null;
        // it is a whole block: everybody it touches gets hit
        List<LivingEntity> touched = level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(0.45), CosmicWizard::canHit);
        for (LivingEntity e : touched) this.crash(level, e);
        if (direct != null && !touched.contains(direct)) this.crash(level, direct);
        this.shatter(level);
    }

    private void crash(ServerLevel level, Entity e) {
        if (this.everyHitCounts) e.invulnerableTime = 0;
        if (!e.hurtServer(level, ModDamage.source(level, ModDamage.COSMIC_BLOCK, this, this.getOwner()), this.damage)) return;
        Vec3 v = this.getDeltaMovement();
        double length = Math.sqrt(v.x * v.x + v.z * v.z);
        if (length > 0.01) e.push(v.x / length * 0.45, 0.2, v.z / length * 0.45);
        e.hurtMarked = true;
    }

    private void shatter(ServerLevel level) {
        if (this.isRemoved()) return;
        ModSounds.play(level, this.position(), ModSounds.BLOCK_SHATTER, 1.0F, 0.8F + this.random.nextFloat() * 0.3F);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, this.getBlock()), getX(), getY() + 0.5, getZ(), 40, 0.35, 0.35, 0.35, 0.12);
        level.sendParticles(new DustParticleOptions(PURPLE, 1.4F), getX(), getY() + 0.5, getZ(), 10, 0.4, 0.4, 0.4, 0.0);
        this.discard();
    }

    // ------------------------------------------------------------------ entity basics

    public BlockState getBlock() { return this.entityData.get(DATA_BLOCK); }

    public boolean isFlying() { return this.entityData.get(DATA_FLYING); }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        this.flyingTicks = 1000; // a block from an old save falls apart
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_BLOCK, Blocks.CRYING_OBSIDIAN.defaultBlockState());
        builder.define(DATA_FLYING, false);
    }
}
