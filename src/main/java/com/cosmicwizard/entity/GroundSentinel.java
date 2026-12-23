package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * A Sentinel that the Cosmic Soul Wizard builds out of the ground: every part of its body is a real block from the place
 * where it was built (grass and dirt, netherrack, the floor of his mansion...). They are copies, the ground stays whole.
 *
 * It fights like the real {@link Sentinel}, but it is smaller and weaker, and it has no boss bar.
 */
public class GroundSentinel extends Sentinel {
    /** How big it is, compared to the real one. */
    public static final double SMALLER = 0.7;
    /** So long the blocks need to fly together. */
    public static final int BUILD_TICKS = 44;
    private static final int FALL_APART_TICKS = 26;

    /** Which block each part of its body is made of. */
    private static final EntityDataAccessor<BlockState> DATA_CHEST = SynchedEntityData.defineId(GroundSentinel.class, EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<BlockState> DATA_BELLY = SynchedEntityData.defineId(GroundSentinel.class, EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<BlockState> DATA_HEAD = SynchedEntityData.defineId(GroundSentinel.class, EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<BlockState> DATA_ARMS = SynchedEntityData.defineId(GroundSentinel.class, EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<BlockState> DATA_FISTS = SynchedEntityData.defineId(GroundSentinel.class, EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<BlockState> DATA_LEGS = SynchedEntityData.defineId(GroundSentinel.class, EntityDataSerializers.BLOCK_STATE);
    private static final List<EntityDataAccessor<BlockState>> PARTS = List.of(DATA_CHEST, DATA_BELLY, DATA_HEAD, DATA_ARMS, DATA_FISTS, DATA_LEGS);
    /** Numbers of the parts, used by the renderer. */
    public static final int CHEST = 0, BELLY = 1, HEAD = 2, ARMS = 3, FISTS = 4, LEGS = 5;

    private boolean hasBlocks;

    public GroundSentinel(EntityType<? extends GroundSentinel> type, Level level) {
        super(type, level);
        this.xpReward = 40;
        this.setBase(Attributes.MAX_HEALTH, Config.GROUND_SENTINEL_HEALTH.get());
        this.setHealth(this.getMaxHealth());
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Sentinel.createAttributes()
                .add(Attributes.ARMOR, 6.0)
                .add(Attributes.ARMOR_TOUGHNESS, 0.0)
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.SCALE, SIZE * SMALLER);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        BlockState stone = Blocks.ANDESITE.defaultBlockState();
        for (EntityDataAccessor<BlockState> part : PARTS) builder.define(part, stone);
    }

    // ------------------------------------------------------------------ building one

    /** A place next to you with enough room for it, or null. */
    static Vec3 findPlace(ServerLevel level, Vec3 near) {
        Vec3 spot = findRoom(level, near, SMALLER);
        return spot != null && fits(level, spot, SMALLER) ? spot : null;
    }

    /** The blocks of the ground fly together at this place. After BUILD_TICKS it is alive. */
    static void build(ServerLevel level, Vec3 spot, Vec3 lookAt, SoulWizard master) {
        GroundSentinel sentinel = new GroundSentinel(CosmicWizardMod.GROUND_SENTINEL.get(), level);
        float yRot = Magic.yRotOf(lookAt.subtract(spot));
        sentinel.snapTo(spot.x, spot.y, spot.z, yRot, 0.0F);
        sentinel.yBodyRot = yRot;
        sentinel.yHeadRot = yRot;
        sentinel.setMaster(master.getUUID());
        sentinel.takeBlocks(level);
        sentinel.turnToStone();
        sentinel.wakeUp(BUILD_TICKS);
        level.addFreshEntity(sentinel);
    }

    /** Looks at the ground below: the chest is the block it stands on, everything else is picked from the blocks around it. */
    private void takeBlocks(ServerLevel level) {
        this.hasBlocks = true;
        BlockPos ground = BlockPos.containing(Magic.floorUnder(level, this.position()).add(0.0, -0.5, 0.0));
        List<BlockState> found = new ArrayList<>();
        for (int i = 0; i < 5 * 5 * 3; i++) {
            BlockPos pos = ground.offset(i % 5 - 2, -(i / 25), i / 5 % 5 - 2);
            BlockState state = level.getBlockState(pos);
            if (isWholeBlock(level, pos, state)) found.add(state);
        }
        if (found.isEmpty()) return; // it hangs in the air: then it is made of stone
        BlockState below = level.getBlockState(ground);
        for (EntityDataAccessor<BlockState> part : PARTS) {
            boolean chest = part == DATA_CHEST && isWholeBlock(level, ground, below);
            this.entityData.set(part, chest ? below : found.get(this.random.nextInt(found.size())));
        }
    }

    private static boolean isWholeBlock(ServerLevel level, BlockPos pos, BlockState state) {
        return CosmicBlock.isGood(level, pos, state) && state.isFaceSturdy(level, pos, Direction.UP) && state.isFaceSturdy(level, pos, Direction.DOWN);
    }

    public BlockState getBlock(int part) { return this.entityData.get(PARTS.get(part)); }

    // ------------------------------------------------------------------ smaller and weaker

    @Override
    double size() { return SMALLER; }

    @Override
    double fistDamage() { return Config.GROUND_SENTINEL_FIST.get(); }

    @Override
    double waveDamage() { return Config.GROUND_SENTINEL_WAVE.get(); }

    @Override
    double waveReach() { return Config.SHOCKWAVE_RADIUS.get() * SMALLER; }

    @Override
    boolean hasBossBar() { return false; }

    @Override
    protected BlockState stone() { return this.getBlock(CHEST); }

    @Override
    protected Component getTypeName() { return Component.translatable("entity.cosmicwizard.ground_sentinel"); }

    @Override
    public void tick() {
        if (!this.hasBlocks && this.level() instanceof ServerLevel level) this.takeBlocks(level); // summoned with a command, or the game was closed
        super.tick();
    }

    /** The ground shakes while the blocks fly together. */
    @Override
    protected void whileWaking(ServerLevel level, int done) {
        if (done % 8 == 1) {
            this.play(ModSounds.SENTINEL_STEP, 1.6F, 0.6F + done * 0.01F);
            this.play(ModSounds.BLOCK_THROW, 1.0F, 0.6F + done * 0.01F);
        }
        Vec3 p = this.position();
        BlockState block = this.getBlock(this.random.nextInt(PARTS.size()));
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, block), p.x, p.y + 0.1, p.z, 14, 1.4, 0.1, 1.4, 0.15);
        if (done % 2 == 0) Magic.ring(level, p, 2.6 - done * 0.03, Magic.dust(Magic.anyColor(this.random), 1.4F), 16);
    }

    @Override
    protected void onAwake(ServerLevel level) {
        this.play(ModSounds.STATUE_WAKE, 2.0F, 0.7F);
        this.play(ModSounds.SENTINEL_ROAR, 1.6F, 1.3F);
    }

    // ------------------------------------------------------------------ death: the blocks fall down

    @Override
    protected float poseSpeed(int pose) { return this.deathTime > 0 ? 0.25F : super.poseSpeed(pose); }

    @Override
    protected void tickDeath() {
        this.deathTime++;
        if (!(this.level() instanceof ServerLevel level)) return;
        this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
        this.setStatuePose(POSE_STAND); // lets its arms sink
        if (this.deathTime == 2) this.play(ModSounds.SENTINEL_SLAM, 1.4F, 1.1F);
        if (this.deathTime < FALL_APART_TICKS || this.isRemoved()) return;
        Vec3 p = this.position().add(0.0, 0.5, 0.0);
        for (int part = 0; part < PARTS.size(); part++) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, this.getBlock(part)), p.x, p.y, p.z, 45, 1.2, 0.35, 1.2, 0.12);
        }
        level.sendParticles(Magic.dust(Magic.GOLD, 1.8F), p.x, p.y, p.z, 30, 1.2, 0.5, 1.2, 0.0);
        this.play(ModSounds.BLOCK_SHATTER, 1.8F, 0.7F);
        this.remove(Entity.RemovalReason.KILLED);
    }

    /** 0 = in one piece, 1 = all blocks lie on the ground. */
    public float fallingApart(float partialTick) {
        return this.deathTime <= 0 ? 0.0F : Mth.clamp((this.deathTime + partialTick) / FALL_APART_TICKS, 0.0F, 1.0F);
    }
}
