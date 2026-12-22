package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModDamage;
import com.cosmicwizard.ModSounds;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A small shooting star from the star barrage of phase 2. Flies straight, so keep moving sideways. */
public class StarBolt extends ThrowableProjectile {
    public StarBolt(EntityType<? extends StarBolt> type, Level level) {
        super(type, level);
    }

    public static void shoot(ServerLevel level, LivingEntity owner, Vec3 from, Vec3 at, float speed) {
        StarBolt star = new StarBolt(CosmicWizardMod.STAR_BOLT.get(), level);
        star.setOwner(owner);
        star.setPos(from.x, from.y - star.getBbHeight() * 0.5, from.z);
        Vec3 way = at.subtract(from);
        star.shoot(way.x, way.y, way.z, speed, 1.0F);
        level.addFreshEntity(star);
        ModSounds.play(level, from, ModSounds.STAR_SHOOT, 1.0F, 1.2F + level.getRandom().nextFloat() * 0.3F);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected double getDefaultGravity() {
        return 0.0;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            this.level().addParticle(new DustParticleOptions(StarPortal.BLUE, 1.0F), getX(), getY() + 0.22, getZ(), 0.0, 0.0, 0.0);
            this.level().addParticle(new DustParticleOptions(StarPortal.LIGHT_BLUE, 0.6F), xo, yo + 0.22, zo, 0.0, 0.0, 0.0);
        } else if (this.tickCount > 80) {
            this.discard();
        }
    }

    @Override
    protected boolean canHitEntity(Entity e) {
        return super.canHitEntity(e) && !CosmicWizard.isCosmic(e);
    }

    @Override
    protected void onHit(HitResult result) {
        if (!(this.level() instanceof ServerLevel level) || this.isRemoved()) return;
        if (result instanceof EntityHitResult hit) {
            Entity e = hit.getEntity();
            e.invulnerableTime = 0; // every single star counts, even if another one hit a moment ago
            e.hurtServer(level, ModDamage.source(level, ModDamage.STAR, this, this.getOwner()), Config.STAR_DAMAGE.get().floatValue());
        }
        ModSounds.play(level, this.position(), ModSounds.STAR_HIT, 0.8F, 1.4F);
        level.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 0.22, getZ(), 10, 0.1, 0.1, 0.1, 0.08);
        level.sendParticles(new DustParticleOptions(StarPortal.BLUE, 1.0F), getX(), getY() + 0.22, getZ(), 10, 0.2, 0.2, 0.2, 0.0);
        this.discard();
    }
}
