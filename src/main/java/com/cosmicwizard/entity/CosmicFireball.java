package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModDamage;
import com.cosmicwizard.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** His fireball: very high damage, a small explosion, breaks the ice prison, never breaks blocks. Every fireball counts. */
public class CosmicFireball extends ThrowableProjectile {
    private static final double BLAST_RADIUS = 3.0;

    public CosmicFireball(EntityType<? extends CosmicFireball> type, Level level) {
        super(type, level);
    }

    public static void shoot(ServerLevel level, LivingEntity owner, Vec3 from, Vec3 at, float speed) {
        CosmicFireball ball = new CosmicFireball(CosmicWizardMod.COSMIC_FIREBALL.get(), level);
        ball.setOwner(owner);
        ball.setPos(from.x, from.y - ball.getBbHeight() * 0.5, from.z);
        Vec3 way = at.subtract(from);
        ball.shoot(way.x, way.y, way.z, speed, 0.0F);
        level.addFreshEntity(ball);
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
            for (int i = 0; i < 4; i++) {
                double x = getX() + (this.random.nextDouble() - 0.5) * 0.7;
                double y = getY() + this.random.nextDouble() * 0.9;
                double z = getZ() + (this.random.nextDouble() - 0.5) * 0.7;
                this.level().addParticle(ParticleTypes.FLAME, x, y, z, 0.0, 0.02, 0.0);
            }
            this.level().addParticle(Magic.dust(Magic.GOLD, 1.3F), getX(), getY() + 0.45, getZ(), 0.0, 0.0, 0.0);
            this.level().addParticle(ParticleTypes.SMOKE, getX(), getY() + 0.45, getZ(), 0.0, 0.03, 0.0);
        } else if (this.tickCount > 100) {
            this.discard();
        }
    }

    @Override
    protected boolean canHitEntity(Entity e) {
        return super.canHitEntity(e) && !CosmicWizard.isCosmic(e); // flies through the ice and hits who is inside
    }

    @Override
    protected void onHit(HitResult result) {
        if (!(this.level() instanceof ServerLevel level) || this.isRemoved()) return;
        Entity direct = result instanceof EntityHitResult hit ? hit.getEntity() : null;
        float damage = Config.FIREBALL_DAMAGE.get().floatValue();
        if (direct != null) this.burn(level, direct, damage);

        Vec3 c = this.position().add(0.0, 0.45, 0.0);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(BLAST_RADIUS), CosmicWizard::canHit)) {
            if (e != direct && e.getBoundingBox().getCenter().distanceTo(c) <= BLAST_RADIUS) this.burn(level, e, damage * 0.5F);
        }
        IcePrison.shatterNear(level, c, 2.0);
        ModSounds.play(level, c, ModSounds.FIRE_EXPLODE, 2.0F, 1.0F);
        level.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 4, 0.7, 0.7, 0.7, 0.0);
        level.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 70, 0.5, 0.5, 0.5, 0.16);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 15, 0.6, 0.6, 0.6, 0.03);
        this.discard();
    }

    private void burn(ServerLevel level, Entity e, float damage) {
        e.invulnerableTime = 0; // he throws several in a row, each of them hurts
        if (e.hurtServer(level, ModDamage.source(level, ModDamage.FIREBALL, this, this.getOwner()), damage)) {
            e.igniteForSeconds(Config.FIREBALL_BURN.get().floatValue());
        }
    }
}
