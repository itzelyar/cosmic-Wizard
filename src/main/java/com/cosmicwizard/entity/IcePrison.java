package com.cosmicwizard.entity;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModSounds;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * A block of ice around its victim. Whoever is inside can't walk or jump until it melts, until the fireball
 * hits it, or until a friend breaks it (3 hits). A mob inside can't do anything at all: no walking, no attacking, no
 * shooting, no exploding. If the ice catches nobody it is only a burst of spikes.
 */
public class IcePrison extends Entity {
    /** How big it is drawn (1 = player). */
    private static final EntityDataAccessor<Float> DATA_SIZE = SynchedEntityData.defineId(IcePrison.class, EntityDataSerializers.FLOAT);
    /** True if somebody is inside (draws the big block of ice, not only the spikes). */
    private static final EntityDataAccessor<Boolean> DATA_FULL = SynchedEntityData.defineId(IcePrison.class, EntityDataSerializers.BOOLEAN);

    /** True if a player has made it: his hits go through the ice and hurt who is inside. */
    private static final EntityDataAccessor<Boolean> DATA_OPEN = SynchedEntityData.defineId(IcePrison.class, EntityDataSerializers.BOOLEAN);

    private static final Identifier FROZEN = CosmicWizardMod.id("ice_prison");
    private static final AttributeModifier CANT_MOVE = new AttributeModifier(FROZEN, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    private UUID victim;
    private boolean stopped;       // the victim is a mob and we have switched it off
    private int life = 14;
    private int hits;

    public IcePrison(EntityType<? extends IcePrison> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    /** Freezes the victim. With victim == null only spikes shoot out of the ground. */
    public static IcePrison spawn(ServerLevel level, Vec3 pos, LivingEntity victim, int ticks) {
        IcePrison ice = new IcePrison(CosmicWizardMod.ICE_PRISON.get(), level);
        Vec3 at = victim == null ? pos : victim.position();
        ice.snapTo(at.x, at.y, at.z, level.getRandom().nextInt(4) * 90.0F, 0.0F);
        if (victim != null) {
            ice.victim = victim.getUUID();
            ice.life = ticks;
            ice.entityData.set(DATA_FULL, true);
            ice.entityData.set(DATA_SIZE, Math.max(1.0F, Math.max(victim.getBbWidth() / 0.65F, victim.getBbHeight() / 1.85F)));
            victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 4));
        }
        if (victim instanceof Mob mob && !mob.isNoAi()) {
            mob.setNoAi(true); // it stops in the middle of whatever it is doing. See remove() for the end of it
            ice.stopped = true;
        }
        level.addFreshEntity(ice);
        ModSounds.play(level, at, ModSounds.ICE_FREEZE, 1.6F, victim == null ? 1.4F : 0.9F);
        level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y + 1.0, at.z, 50, 0.6, 1.0, 0.6, 0.12);
        return ice;
    }

    /** Made by a player with the Cosmic Staff: you can hit your frozen enemy, and he forgets you as long as he is frozen. */
    IcePrison letHitsThrough() {
        this.entityData.set(DATA_OPEN, true);
        return this;
    }

    /** The fireball breaks every ice prison it explodes next to. */
    public static void shatterNear(ServerLevel level, Vec3 pos, double radius) {
        for (IcePrison ice : level.getEntitiesOfClass(IcePrison.class, new AABB(pos, pos).inflate(radius))) {
            ice.shatter(level);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel level)) return;
        if (--this.life <= 0) {
            this.shatter(level);
            return;
        }
        if (this.victim == null) return;
        LivingEntity inside = level.getEntity(this.victim) instanceof LivingEntity e ? e : null;
        if (inside == null && this.tickCount < 20) return; // the world was just loaded, it will be here in a moment
        if (inside instanceof Mob mob) this.keepStill(mob);
        if (inside == null || !inside.isAlive() || inside.distanceTo(this) > 3.0F) {
            this.shatter(level); // teleported away or died
            return;
        }
        // legs frozen: no walking, no jumping
        hold(inside.getAttribute(Attributes.MOVEMENT_SPEED));
        hold(inside.getAttribute(Attributes.JUMP_STRENGTH));
        inside.setTicksFrozen(Math.min(130, Math.max(inside.getTicksFrozen(), 60) + 6)); // frost on the screen, but no freeze damage
        if (inside.position().distanceToSqr(this.position()) > 0.3) {
            inside.teleportTo(this.getX(), this.getY(), this.getZ()); // something pushed them: back into the ice
            inside.setDeltaMovement(Vec3.ZERO);
        }
        if (this.tickCount % 5 == 0) {
            level.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + 1.2, getZ(), 3, 0.5, 0.8, 0.5, 0.01);
        }
    }

    /** It forgets whatever it wanted to do. */
    static void calm(Mob mob) {
        mob.setTarget(null);
        mob.getNavigation().stop();
        if (mob instanceof Creeper creeper) creeper.setSwellDir(-1); // or it would explode
    }

    private void keepStill(Mob mob) {
        calm(mob);
        mob.setDeltaMovement(Vec3.ZERO);
        // endermen teleport away when something hits them: back into the ice
        if (mob.isAlive() && mob.distanceTo(this) > 0.5F) mob.teleportTo(this.getX(), this.getY(), this.getZ());
    }

    private static void hold(AttributeInstance attribute) {
        if (attribute != null && !attribute.hasModifier(FROZEN)) attribute.addTransientModifier(CANT_MOVE);
    }

    private static void free(AttributeInstance attribute) {
        if (attribute != null) attribute.removeModifier(FROZEN);
    }

    public void shatter(ServerLevel level) {
        if (this.isRemoved()) return;
        ModSounds.play(level, this.position(), ModSounds.ICE_SHATTER, this.victim == null ? 0.7F : 1.5F, 1.0F);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()),
                getX(), getY() + 1.0, getZ(), this.victim == null ? 25 : 70, 0.5, 0.9, 0.5, 0.1);
        this.discard();
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        // whatever removes the ice, the victim can always move again
        if (this.victim != null && this.level() instanceof ServerLevel level && level.getEntity(this.victim) instanceof LivingEntity inside) {
            free(inside.getAttribute(Attributes.MOVEMENT_SPEED));
            free(inside.getAttribute(Attributes.JUMP_STRENGTH));
            inside.removeEffect(MobEffects.SLOWNESS);
            if (this.stopped && inside instanceof Mob mob && reason != Entity.RemovalReason.UNLOADED_TO_CHUNK) mob.setNoAi(false);
        }
        super.remove(reason);
    }

    // ------------------------------------------------------------------ friends can break it

    @Override
    public boolean isPickable() {
        return this.isAlive() && this.isFull() && !this.entityData.get(DATA_OPEN);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        Entity attacker = source.getEntity();
        if (!this.isFull() || attacker == null || CosmicWizard.isCosmic(attacker)) return false;
        ModSounds.play(level, this.position(), ModSounds.ICE_SHATTER, 0.6F, 1.6F);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState()),
                getX(), getY() + 1.2, getZ(), 10, 0.4, 0.5, 0.4, 0.05);
        if (attacker.getUUID().equals(this.victim)) return false; // you are frozen solid, you can't free yourself
        this.hits++;
        if (this.hits >= 3) this.shatter(level);
        return true;
    }

    // ------------------------------------------------------------------ entity basics

    public float getSize() { return this.entityData.get(DATA_SIZE); }

    public boolean isFull() { return this.entityData.get(DATA_FULL); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_SIZE, 1.0F);
        builder.define(DATA_FULL, false);
        builder.define(DATA_OPEN, false);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        // the game was closed: the ice stays for one more second, then it lets go of whoever is inside
        String id = in.getStringOr("Victim", "");
        this.victim = id.length() == 36 ? UUID.fromString(id) : null;
        this.stopped = in.getBooleanOr("Stopped", false);
        this.life = this.victim == null ? 1 : 30;
        this.entityData.set(DATA_FULL, this.victim != null);
        this.entityData.set(DATA_OPEN, in.getBooleanOr("Open", false));
        this.entityData.set(DATA_SIZE, (float) in.getDoubleOr("Size", 1.0));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        out.putString("Victim", this.victim == null ? "" : this.victim.toString());
        out.putBoolean("Stopped", this.stopped);
        out.putBoolean("Open", this.entityData.get(DATA_OPEN));
        out.putDouble("Size", this.getSize());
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
