package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModSounds;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The Sentinel King: four times as big as a Sentinel. The King Wizard calls him out of the ground of his arena. */
public class SentinelKing extends Sentinel {
    public static final double BIGGER = 4.0;
    private static final int RISE_TICKS = 90;

    public SentinelKing(EntityType<? extends SentinelKing> type, Level level) {
        super(type, level);
        this.xpReward = 0;
        this.setBase(Attributes.MAX_HEALTH, Config.SENTINEL_KING_HEALTH.get());
        this.setHealth(this.getMaxHealth());
        this.bossBar.setName(Component.translatable("entity.cosmicwizard.sentinel_king"));
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Sentinel.createAttributes()
                .add(Attributes.ARMOR, 14.0)
                .add(Attributes.FOLLOW_RANGE, 128.0)
                .add(Attributes.MOVEMENT_SPEED, 0.34)
                .add(Attributes.STEP_HEIGHT, 2.0)
                .add(Attributes.SCALE, SIZE * BIGGER);
    }

    /** He starts below the ground and slowly comes out. */
    public static SentinelKing rise(ServerLevel level, Vec3 spot, Vec3 lookAt) {
        SentinelKing king = new SentinelKing(CosmicWizardMod.SENTINEL_KING.get(), level);
        float yRot = Magic.yRotOf(lookAt.subtract(spot));
        king.snapTo(spot.x, spot.y, spot.z, yRot, 0.0F);
        king.yBodyRot = king.yHeadRot = yRot;
        king.turnToStone();
        king.riseFromTheGround(HEIGHT * BIGGER + 1.0, RISE_TICKS);
        king.wakeUp(50); // as soon as he is up
        level.addFreshEntity(king);
        return king;
    }

    @Override
    double size() { return BIGGER; }

    @Override
    double fistDamage() { return Config.SENTINEL_KING_FIST.get(); }

    @Override
    double waveDamage() { return Config.SENTINEL_KING_WAVE.get(); }

    @Override
    double waveReach() { return 40.0; }

    @Override
    BossEvent.BossBarColor barColor() { return BossEvent.BossBarColor.YELLOW; }

    @Override
    protected BlockState stone() { return Blocks.GOLD_BLOCK.defaultBlockState(); }

    @Override
    protected Component getTypeName() { return Component.translatable("entity.cosmicwizard.sentinel_king"); }

    @Override
    protected void whileWaking(ServerLevel level, int done) {
        if (done % 10 != 1) return;
        this.play(ModSounds.SENTINEL_STEP, 3.0F, 0.4F);
        Magic.ring(level, this.position(), 9.0, new BlockParticleOption(ParticleTypes.BLOCK, this.stone()), 60);
    }

    /** No hit is too big for him. */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return super.hurtServer(level, source, source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) ? amount : Math.min(amount, 60.0F));
    }

    public boolean canBeFought() { return this.isAlive() && this.isAwake() && !this.isBusy(); }
}
