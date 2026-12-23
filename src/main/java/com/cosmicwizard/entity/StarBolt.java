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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A small golden star. The Cosmic Wizard shoots many of them at once (star barrage), an awakened Wizard statue
 * shoots one at a time, and so does a player with the star shower of the Cosmic Staff. It flies straight, so keep moving sideways.
 */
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
            this.level().addParticle(Magic.dust(Magic.GOLD, 1.0F), getX(), getY() + 0.22, getZ(), 0.0, 0.0, 0.0);
            this.level().addParticle(Magic.dust(Magic.LIGHT_GOLD, 0.6F), xo, yo + 0.22, zo, 0.0, 0.0, 0.0);
        } else if (this.tickCount > 80) {
            this.discard();
        }
    }

    @Override
    protected boolean canHitEntity(Entity e) {
        if (!super.canHitEntity(e)) return false;
        if (this.getOwner() instanceof StatueWizard friend && friend.isFriend()) return e instanceof LivingEntity living && friend.mayFight(living);
        if (this.getOwner() instanceof Player player) return StaffMagic.mayHurt(player, e); // from a Cosmic Staff
        if (CosmicWizard.isCosmic(e)) return false;
        return !(this.getOwner() instanceof StatueWizard) || e instanceof Player; // the statues only fight against you
    }

    @Override
    protected void onHit(HitResult result) {
        if (!(this.level() instanceof ServerLevel level) || this.isRemoved()) return;
        if (result instanceof EntityHitResult hit) {
            Entity e = hit.getEntity();
            if (this.getOwner() instanceof StatueWizard friend && friend.isFriend()) {
                e.invulnerableTime = 0; // eight of them shoot at the same enemy
                e.hurtServer(level, ModDamage.source(level, ModDamage.GOLDEN_BOLT, this, friend), Config.STAFF_WIZARD_DAMAGE.get().floatValue());
            } else if (this.getOwner() instanceof StatueWizard) {
                e.hurtServer(level, ModDamage.source(level, ModDamage.GOLDEN_BOLT, this, this.getOwner()), Config.STATUE_DAMAGE.get().floatValue());
            } else {
                e.invulnerableTime = 0; // every single star counts, even if another one hit a moment ago
                e.hurtServer(level, ModDamage.source(level, ModDamage.STAR, this, this.getOwner()),
                        (this.getOwner() instanceof Player ? Config.STAFF_STAR_DAMAGE : Config.STAR_DAMAGE).get().floatValue());
            }
        }
        ModSounds.play(level, this.position(), ModSounds.STAR_HIT, 0.8F, 1.4F);
        level.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 0.22, getZ(), 10, 0.1, 0.1, 0.1, 0.08);
        level.sendParticles(Magic.dust(Magic.GOLD, 1.0F), getX(), getY() + 0.22, getZ(), 10, 0.2, 0.2, 0.2, 0.0);
        this.discard();
    }
}
