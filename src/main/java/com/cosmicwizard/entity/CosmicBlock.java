package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModDamage;
import com.cosmicwizard.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * A piece of the ground, 1x1x1 to 3x3x3 blocks big, that the Wizard rips out with cosmic magic.
 * It is only a copy: the real blocks stay where they are. Either it floats up out of the ground first and waits,
 * or he throws it right away. It shatters when it hits somebody or something.
 */
public class CosmicBlock extends ThrowableProjectile {
    /** The block in the middle of the top (for the splinters, and if the others can't be seen). */
    private static final EntityDataAccessor<BlockState> DATA_BLOCK = SynchedEntityData.defineId(CosmicBlock.class, EntityDataSerializers.BLOCK_STATE);
    /** The lowest corner of the copied piece. The client looks up the blocks by itself, they are still there. */
    private static final EntityDataAccessor<BlockPos> DATA_SOURCE = SynchedEntityData.defineId(CosmicBlock.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Integer> DATA_SIZE = SynchedEntityData.defineId(CosmicBlock.class, EntityDataSerializers.INT);
    /** False while it floats. */
    private static final EntityDataAccessor<Boolean> DATA_FLYING = SynchedEntityData.defineId(CosmicBlock.class, EntityDataSerializers.BOOLEAN);

    /** A floating piece slows down by this factor every tick. */
    private static final double SLOWS_DOWN = 0.88;

    private float damage;
    private boolean everyHitCounts;
    private int flyingTicks;
    private int keepUntil;           // > 0: a player carries it, see carry
    private BlockState[] cells;

    public CosmicBlock(EntityType<? extends CosmicBlock> type, Level level) {
        super(type, level);
    }

    // ------------------------------------------------------------------ making one

    /** 1, 2 or 3, as big as the config allows. */
    public static int randomSize(RandomSource random) {
        return 1 + random.nextInt(Config.BIGGEST_BLOCK.get());
    }

    /**
     * Block slam: rips a copy of the ground below `floor` out. It floats up until its lower side is `rise` blocks above
     * the floor, and waits there until somebody calls {@link #launch}.
     */
    public static CosmicBlock lift(ServerLevel level, LivingEntity owner, Vec3 floor, int size, double rise, float damage) {
        CosmicBlock block = create(level, owner, floor, size, damage);
        int real = block.getSize();
        BlockPos corner = block.getSource();
        block.setPos(corner.getX() + real * 0.5, floor.y - real + 0.03, corner.getZ() + real * 0.5);
        block.setDeltaMovement(0.0, (rise + real) * (1.0 - SLOWS_DOWN), 0.0);
        level.addFreshEntity(block);
        return block;
    }

    /** Block throw: a copy of the ground below `floor` flies out of his hand right away. Each of them hurts, even right after another hit. */
    public static void fling(ServerLevel level, LivingEntity owner, Vec3 floor, Vec3 hand, Vec3 at, int size, float speed, float damage) {
        CosmicBlock block = create(level, owner, floor, size, damage);
        block.everyHitCounts = true;
        block.setPos(hand.x, hand.y - 0.49 * block.getSize(), hand.z);
        block.launch(at, speed);
        level.addFreshEntity(block);
    }

    private static CosmicBlock create(ServerLevel level, LivingEntity owner, Vec3 floor, int size, float damage) {
        CosmicBlock block = new CosmicBlock(CosmicWizardMod.COSMIC_BLOCK.get(), level);
        BlockPos ground = BlockPos.containing(floor.x, floor.y - 0.5, floor.z);
        BlockState top = level.getBlockState(ground);
        while (size > 1 && !isMostlySolid(level, cornerOf(ground, size), size)) size--; // a thin floor? then a smaller piece
        block.setOwner(owner);
        block.damage = damage;
        block.entityData.set(DATA_BLOCK, isGood(level, ground, top) ? top : Blocks.CRYING_OBSIDIAN.defaultBlockState());
        block.entityData.set(DATA_SOURCE, cornerOf(ground, size));
        block.entityData.set(DATA_SIZE, size);
        return block;
    }

    private static BlockPos cornerOf(BlockPos ground, int size) {
        return ground.offset(-(size / 2), 1 - size, -(size / 2));
    }

    /** Can this block be drawn as a flying block? No chests, no water, no air. */
    static boolean isGood(Level level, BlockPos pos, BlockState state) {
        return !state.isAir() && state.getRenderShape() == RenderShape.MODEL && !state.hasBlockEntity()
                && !state.getCollisionShape(level, pos).isEmpty();
    }

    private static boolean isMostlySolid(Level level, BlockPos corner, int size) {
        int good = 0;
        for (int i = 0; i < size * size * size; i++) {
            BlockPos pos = corner.offset(i % size, i / (size * size), i / size % size);
            if (isGood(level, pos, level.getBlockState(pos))) good++;
        }
        return good * 2 >= size * size * size;
    }

    /** The blocks of this piece: index = x + z * size + y * size * size. Missing ones are air. */
    public BlockState[] getCells() {
        if (this.cells != null) return this.cells;
        int size = this.getSize(), found = 0;
        BlockPos corner = this.getSource();
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState[] result = new BlockState[size * size * size];
        for (int i = 0; i < result.length; i++) {
            BlockPos pos = corner.offset(i % size, i / (size * size), i / size % size);
            BlockState state = this.level().getBlockState(pos);
            result[i] = size > 1 && isGood(this.level(), pos, state) ? state : air;
            if (!result[i].isAir()) found++;
        }
        if (found == 0) java.util.Arrays.fill(result, this.getBlock());
        this.cells = result;
        return result;
    }

    // ------------------------------------------------------------------ flying and hitting

    /** A player with the Cosmic Staff picks up a copy of this block. He has to call {@link #carry} every tick, or it falls apart. */
    static CosmicBlock pickUp(ServerLevel level, LivingEntity player, BlockPos pos, float damage) {
        CosmicBlock block = create(level, player, new Vec3(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5), 1, damage);
        block.everyHitCounts = true;
        block.setPos(pos.getX() + 0.5, pos.getY() + 0.05, pos.getZ() + 0.5);
        block.keepUntil = 10;
        level.addFreshEntity(block);
        return block;
    }

    void carry(Vec3 speed) {
        this.setDeltaMovement(speed);
        this.keepUntil = this.tickCount + 10;
    }

    private boolean isForgotten() {
        return !this.isFlying() && this.tickCount > (this.keepUntil > 0 ? this.keepUntil : 240);
    }

    /** Off it goes. */
    public void launch(Vec3 at, float speed) {
        if (this.isRemoved() || this.isFlying()) return;
        Vec3 way = at.subtract(this.getBoundingBox().getCenter());
        this.entityData.set(DATA_FLYING, true);
        this.shoot(way.x, way.y, way.z, speed, 0.0F);
        ModSounds.play(this.level(), this.position(), ModSounds.BLOCK_THROW, 0.9F, 1.05F - this.getSize() * 0.15F + this.random.nextFloat() * 0.2F);
    }

    /** The magic is gone: a piece that still floats falls apart. */
    public void drop() {
        if (!this.isFlying() && this.level() instanceof ServerLevel level) this.shatter(level);
    }

    @Override
    public void tick() {
        this.baseTick();
        Vec3 v = this.getDeltaMovement();
        if (this.isFlying()) {
            this.flyingTicks++;
            if (this.level() instanceof ServerLevel level && this.crashes(level, v)) return;
            this.setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
        } else {
            this.setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
            this.setDeltaMovement(v.scale(SLOWS_DOWN));
        }
        if (this.level() instanceof ServerLevel level) {
            // nobody launched it, or it flew into nothing
            if (this.flyingTicks > 60 || this.isForgotten()) this.shatter(level);
            return;
        }
        for (int i = 0; i < 1 + this.getSize(); i++) {
            this.level().addParticle(Magic.dust(i == 0 ? Magic.DEEP_GOLD : Magic.GOLD, 1.1F),
                    this.getRandomX(0.7), this.getRandomY(), this.getRandomZ(0.7), 0.0, 0.0, 0.0);
        }
    }

    /** Checks the way of this tick in small steps: does it hit somebody, or does its middle hit a block? */
    private boolean crashes(ServerLevel level, Vec3 v) {
        AABB box = this.getBoundingBox();
        List<LivingEntity> around = level.getEntitiesOfClass(LivingEntity.class, box.expandTowards(v).inflate(1.0),
                e -> this.getOwner() instanceof Player player ? StaffMagic.mayHurt(player, e) : CosmicWizard.canHit(e));
        int steps = Math.max(1, (int) Math.ceil(v.length() / 0.4));
        for (int i = 1; i <= steps; i++) {
            Vec3 way = v.scale(i / (double) steps);
            AABB there = box.move(way.x, way.y, way.z);
            boolean hit = Magic.isSolid(level, BlockPos.containing(there.getCenter()));
            for (LivingEntity e : around) hit |= there.intersects(e.getBoundingBox());
            if (!hit) continue;
            // it is a whole piece of the ground: everybody it touches gets hit
            this.setPos(getX() + way.x, getY() + way.y, getZ() + way.z);
            AABB reach = there.inflate(0.45);
            for (LivingEntity e : around) {
                if (reach.intersects(e.getBoundingBox())) this.crash(level, e);
            }
            this.shatter(level);
            return true;
        }
        return false;
    }

    private void crash(ServerLevel level, LivingEntity e) {
        if (this.everyHitCounts) e.invulnerableTime = 0;
        if (!e.hurtServer(level, ModDamage.source(level, ModDamage.COSMIC_BLOCK, this, this.getOwner()), this.damage)) return;
        Vec3 push = Magic.flat(this.getDeltaMovement()).scale(0.35 + this.getSize() * 0.12);
        e.push(push.x, 0.22, push.z);
        e.hurtMarked = true;
    }

    private void shatter(ServerLevel level) {
        if (this.isRemoved()) return;
        int size = this.getSize();
        double half = size * 0.5;
        ModSounds.play(level, this.position(), ModSounds.BLOCK_SHATTER, 0.8F + size * 0.3F, 1.05F - size * 0.13F + this.random.nextFloat() * 0.2F);
        List<BlockState> kinds = new ArrayList<>();
        for (BlockState state : this.getCells()) {
            if (!state.isAir() && !kinds.contains(state)) kinds.add(state);
        }
        for (int i = 0; i < Math.min(3, kinds.size()); i++) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, kinds.get(i)), getX(), getY() + half, getZ(), 40 * size / Math.min(3, kinds.size()), 0.35 * size, 0.35 * size, 0.35 * size, 0.14);
        }
        if (size > 1) level.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + half, getZ(), size, half * 0.5, half * 0.5, half * 0.5, 0.0);
        level.sendParticles(Magic.dust(Magic.GOLD, 1.4F), getX(), getY() + half, getZ(), 8 * size, 0.4 * size, 0.4 * size, 0.4 * size, 0.0);
        this.discard();
    }

    // ------------------------------------------------------------------ entity basics

    public BlockState getBlock() { return this.entityData.get(DATA_BLOCK); }

    public BlockPos getSource() { return this.entityData.get(DATA_SOURCE); }

    /** 1, 2 or 3 blocks in each direction. */
    public int getSize() { return this.entityData.get(DATA_SIZE); }

    public boolean isFlying() { return this.entityData.get(DATA_FLYING); }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        EntityDimensions one = super.getDimensions(pose);
        return this.entityData == null ? one : one.scale(this.getSize()); // null = it is just being made
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if (DATA_SIZE.equals(accessor)) this.refreshDimensions();
        if (!DATA_FLYING.equals(accessor)) this.cells = null;
    }

    @Override
    protected double getDefaultGravity() {
        return 0.0;
    }

    @Override
    protected boolean canHitEntity(Entity e) {
        return false; // it looks for its victims by itself, see crashes()
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        this.flyingTicks = 1000; // a piece from an old save falls apart
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_BLOCK, Blocks.CRYING_OBSIDIAN.defaultBlockState());
        builder.define(DATA_SOURCE, BlockPos.ZERO);
        builder.define(DATA_SIZE, 1);
        builder.define(DATA_FLYING, false);
    }
}
