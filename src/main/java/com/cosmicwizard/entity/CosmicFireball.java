package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModDamage;
import com.cosmicwizard.ModSounds;
import com.cosmicwizard.story.KingRealm;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** His fireball: very high damage, an explosion, breaks the ice prison, never makes fire. Only the one from a Cosmic Staff breaks blocks. */
public class CosmicFireball extends ThrowableProjectile {
    private static final double BLAST_RADIUS = 3.0;
    /** How big it is drawn (1 = his normal fireball). */
    private static final EntityDataAccessor<Float> DATA_SIZE = SynchedEntityData.defineId(CosmicFireball.class, EntityDataSerializers.FLOAT);
    private static final float SUPER_SIZE = 1.8F;
    /** Only for the super fireball of a player. */
    private float superDamage = 40.0F;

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

    /** The super fireball of the Cosmic Staff: one big ball with a big explosion. */
    static void shootSuper(ServerLevel level, ServerPlayer owner, Vec3 from, Vec3 direction, float damage) {
        CosmicFireball ball = new CosmicFireball(CosmicWizardMod.COSMIC_FIREBALL.get(), level);
        ball.setOwner(owner);
        ball.entityData.set(DATA_SIZE, SUPER_SIZE);
        ball.superDamage = damage;
        ball.setPos(from.x, from.y - ball.getBbHeight() * 0.5, from.z);
        ball.shoot(direction.x, direction.y, direction.z, 1.6F, 0.0F);
        level.addFreshEntity(ball);
    }

    public float getSize() { return this.entityData.get(DATA_SIZE); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_SIZE, 1.0F);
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
        if (this.getOwner() instanceof Player player) return super.canHitEntity(e) && StaffMagic.mayHurt(player, e) && !(e instanceof IcePrison);
        return super.canHitEntity(e) && !CosmicWizard.isCosmic(e); // flies through the ice and hits who is inside
    }

    @Override
    protected void onHit(HitResult result) {
        if (!(this.level() instanceof ServerLevel level) || this.isRemoved()) return;
        Entity direct = result instanceof EntityHitResult hit ? hit.getEntity() : null;
        Player player = this.getOwner() instanceof Player p ? p : null; // from the Cosmic Staff
        float damage = player == null ? Config.FIREBALL_DAMAGE.get().floatValue() : this.superDamage;
        double radius = player == null ? BLAST_RADIUS : Config.STAFF_FIREBALL_RADIUS.get();
        if (direct != null) this.hit(level, direct, damage);

        Vec3 c = this.position().add(0.0, 0.45, 0.0);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(radius),
                near -> player == null ? CosmicWizard.canHit(near) : StaffMagic.isFoe(player, near))) {
            if (e != direct && e.getBoundingBox().getCenter().distanceTo(c) <= radius) this.hit(level, e, damage * 0.5F);
        }
        IcePrison.shatterNear(level, c, 2.0);
        this.explode(level, c, player != null);
        ModSounds.play(level, c, ModSounds.FIRE_EXPLODE, 2.0F, 1.0F);
        if (player != null) {
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 1, 0.0, 0.0, 0.0, 0.0);
            level.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 130, 0.8, 0.8, 0.8, 0.28);
            level.sendParticles(Magic.dust(Magic.GOLD, 2.0F), c.x, c.y, c.z, 60, radius * 0.5, radius * 0.4, radius * 0.5, 0.0);
        }
        level.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 4, 0.7, 0.7, 0.7, 0.0);
        level.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 70, 0.5, 0.5, 0.5, 0.16);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 15, 0.6, 0.6, 0.6, 0.03);
        this.discard();
    }

    /** The explosion itself only breaks blocks and makes the noise. Who gets hurt is decided in onHit, so you and your friends are safe. */
    private static final ExplosionDamageCalculator HURTS_NOBODY = new ExplosionDamageCalculator() {
        @Override
        public boolean shouldDamageEntity(Explosion explosion, Entity entity) { return false; }

        @Override
        public float getKnockbackMultiplier(Entity entity) { return 0.0F; }
    };

    private void explode(ServerLevel level, Vec3 c, boolean fromStaff) {
        float power = fromStaff ? Config.STAFF_FIREBALL_POWER.get().floatValue() : 0.0F;
        boolean breaks = power > 0.0F && !KingRealm.isHere(level); // without his arena there would be no last fight
        level.explode(this, null, HURTS_NOBODY, c.x, c.y, c.z, breaks ? power : 2.5F, false,
                breaks ? Level.ExplosionInteraction.BLOCK : Level.ExplosionInteraction.NONE);
    }

    private void hit(ServerLevel level, Entity e, float damage) {
        e.invulnerableTime = 0; // he throws several in a row, each of them hurts
        e.hurtServer(level, ModDamage.source(level, ModDamage.FIREBALL, this, this.getOwner()), damage);
    }
}
