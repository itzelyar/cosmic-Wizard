package com.cosmicwizard.entity;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * The golden shield in front of a player who holds the Cosmic Staff up. This is only what you see: the blocking itself is
 * done by the game, because the staff counts as a shield while you use it (see CosmicWizardMod, BLOCKS_ATTACKS).
 */
public class StaffShield extends Entity {
    private static final EntityDataAccessor<Integer> DATA_OWNER = SynchedEntityData.defineId(StaffShield.class, EntityDataSerializers.INT);
    /** 1 = whole, close to 0 = full of cracks. */
    private static final EntityDataAccessor<Float> DATA_POWER = SynchedEntityData.defineId(StaffShield.class, EntityDataSerializers.FLOAT);
    /** Entity id of the attacker it turns to for a moment, -1 = it looks where you look. */
    private static final EntityDataAccessor<Integer> DATA_FOCUS = SynchedEntityData.defineId(StaffShield.class, EntityDataSerializers.INT);
    private static final byte EVENT_HIT = 100;

    private int focusTicks;
    /** Client: flashes after a hit. */
    public int flash;

    public StaffShield(EntityType<? extends StaffShield> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.noPhysics = true;
    }

    private static StaffShield of(ServerLevel level, Player player) {
        for (StaffShield shield : level.getEntitiesOfClass(StaffShield.class, player.getBoundingBox().inflate(6.0))) {
            if (shield.isOwner(player)) return shield;
        }
        return null;
    }

    static void raise(ServerLevel level, ServerPlayer player) {
        if (of(level, player) != null) return;
        StaffShield shield = new StaffShield(CosmicWizardMod.STAFF_SHIELD.get(), level);
        shield.snapTo(player.getX(), player.getY(), player.getZ(), 0.0F, 0.0F);
        shield.entityData.set(DATA_OWNER, player.getId());
        shield.entityData.set(DATA_POWER, 1.0F - StaffMagic.shieldDamage(player, level.getGameTime()));
        level.addFreshEntity(shield);
        ModSounds.play(level, player.position(), ModSounds.SHIELD_UP, 0.9F, 1.2F);
    }

    /** It has blocked something. */
    static void hit(ServerLevel level, ServerPlayer player, Entity attacker, boolean broken) {
        float power = 1.0F - StaffMagic.shieldDamage(player, level.getGameTime());
        ModSounds.play(level, player.position(), ModSounds.SHIELD_HIT, 1.0F, 0.8F + power * 0.4F);
        if (power < 0.8F) ModSounds.play(level, player.position(), ModSounds.SHIELD_CRACK, 1.2F, 1.3F - power * 0.5F);
        StaffShield shield = of(level, player);
        if (broken) {
            ModSounds.play(level, player.position(), ModSounds.SHIELD_SHATTER, 1.4F, 0.8F);
            ModSounds.play(level, player.position(), ModSounds.SHIELD_BREAK, 1.6F, 1.2F);
            Vec3 c = player.getEyePosition().add(player.getLookAngle().scale(1.3));
            level.sendParticles(Magic.dust(Magic.GOLD, 1.8F), c.x, c.y, c.z, 70, 0.8, 0.8, 0.8, 0.0);
            level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 30, 0.5, 0.5, 0.5, 0.15);
            if (shield != null) shield.discard();
            return;
        }
        if (shield == null) return;
        shield.entityData.set(DATA_POWER, power);
        shield.entityData.set(DATA_FOCUS, attacker == null ? -1 : attacker.getId());
        shield.focusTicks = 12;
        level.broadcastEntityEvent(shield, EVENT_HIT);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.flash > 0) this.flash--;
        if (!(this.level() instanceof ServerLevel level)) return;
        if (!(this.getOwner() instanceof ServerPlayer player) || !player.isAlive() || !(StaffMagic.isLunging(player)
                || player.isUsingItem() && player.getUseItem().is(CosmicWizardMod.COSMIC_STAFF.get()))) {
            this.discard();
            return;
        }
        this.setPos(player.getX(), player.getY(), player.getZ());
        if (this.focusTicks > 0 && --this.focusTicks == 0) this.entityData.set(DATA_FOCUS, -1);
        if (this.tickCount % 5 == 0) this.entityData.set(DATA_POWER, 1.0F - StaffMagic.shieldDamage(player, level.getGameTime()));
    }

    public Entity getOwner() { return this.level().getEntity(this.entityData.get(DATA_OWNER)); }

    private boolean isOwner(Player player) { return this.entityData.get(DATA_OWNER) == player.getId(); }

    public float getPower() { return this.entityData.get(DATA_POWER); }

    /** Where the shield is, seen from the eyes of its owner: to the attacker for a moment, otherwise where he looks. */
    public Vec3 direction(Entity owner, float partialTick) {
        Entity focus = this.level().getEntity(this.entityData.get(DATA_FOCUS));
        if (focus != null && focus != owner) {
            Vec3 way = focus.getEyePosition(partialTick).subtract(owner.getEyePosition(partialTick));
            if (way.lengthSqr() > 0.01) return way.normalize();
        }
        return owner.getViewVector(partialTick);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_HIT) this.flash = 6;
        else super.handleEntityEvent(id);
    }

    // ------------------------------------------------------------------ entity basics

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_OWNER, -1);
        builder.define(DATA_POWER, 1.0F);
        builder.define(DATA_FOCUS, -1);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        // from an old save: it has no owner, so it disappears in the first tick
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }

    @Override
    public boolean canUsePortal(boolean ignorePassenger) { return false; }

    @Override
    public boolean displayFireAnimation() { return false; }
}
