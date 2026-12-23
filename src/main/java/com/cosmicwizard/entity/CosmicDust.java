package com.cosmicwizard.entity;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The cosmic dust in the middle of the mansion. Every stone Wizard and the Sentinel leave a piece of it when they die:
 * it flies here and goes round and round in a circle. When the last statue is dead, all the pieces come together and
 * turn into {@link SoulWizard}.
 */
public class CosmicDust extends Entity {
    /** So long the pieces need to come together after the last one has arrived. */
    public static final int GATHER_TICKS = 90;
    private static final double RADIUS = 2.9, HEIGHT = 2.3;
    /** So long a piece flies until it is here. */
    private static final int FLIGHT = 50;
    /** A statue that can't be found for this many seconds is gone (somebody has removed it). */
    private static final int LOST_AFTER = 15;

    /** How many pieces will come, how many are already here, and have they started to come together? */
    private static final EntityDataAccessor<Integer> DATA_PIECES = SynchedEntityData.defineId(CosmicDust.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_HERE = SynchedEntityData.defineId(CosmicDust.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_GATHERS = SynchedEntityData.defineId(CosmicDust.class, EntityDataSerializers.BOOLEAN);

    /** Statues that are still standing, and for how many seconds nobody has seen them. */
    private final Map<UUID, Integer> standing = new LinkedHashMap<>();
    private int waitTicks;
    /** Both sides count this, so the server doesn't have to send it. */
    private int gatherTicks;

    public CosmicDust(EntityType<? extends CosmicDust> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    /** floor = the middle of the hall. From now on these statues send their dust to it when they die. */
    static void start(ServerLevel level, Vec3 floor, List<StatueMob> statues) {
        CosmicDust dust = new CosmicDust(CosmicWizardMod.COSMIC_DUST.get(), level);
        dust.snapTo(floor.x, floor.y, floor.z, 0.0F, 0.0F);
        for (StatueMob statue : statues) {
            dust.standing.put(statue.getUUID(), 0);
            statue.belongTo(dust);
        }
        dust.entityData.set(DATA_PIECES, statues.size());
        level.addFreshEntity(dust);
    }

    // ------------------------------------------------------------------ where the pieces are

    public int getPieces() { return Math.max(1, this.entityData.get(DATA_PIECES)); }

    public int getPiecesHere() { return this.entityData.get(DATA_HERE); }

    /** 0 = they still go round in a big circle, 1 = they have come together. */
    public float getGathering(float partialTick) {
        return this.entityData.get(DATA_GATHERS) ? Mth.clamp((this.gatherTicks + partialTick) / GATHER_TICKS, 0.0F, 1.0F) : 0.0F;
    }

    /** Where piece number `index` is, seen from the middle of the floor. Both sides calculate it in the same way. */
    public Vec3 pieceAt(int index, double time, float gathering) {
        double g = gathering * gathering;
        double angle = index * Math.PI * 2.0 / this.getPieces() + time * 0.075 + g * 24.0;
        double r = RADIUS * (1.0 - g);
        double up = HEIGHT + Math.sin(time * 0.09 + index * 1.7) * 0.4 * (1.0 - g) - g * 0.5;
        return new Vec3(Math.cos(angle) * r, up, Math.sin(angle) * r);
    }

    // ------------------------------------------------------------------ a statue has died

    void collect(ServerLevel level, StatueMob statue) {
        if (this.standing.remove(statue.getUUID()) == null) return;
        int index = this.getPieces() - this.standing.size() - 1;
        Vec3 end = this.position().add(this.pieceAt(index, level.getGameTime() + FLIGHT, 0.0F));
        CosmicEnergy.sendHome(level, statue.chest(), this, end, FLIGHT);
        this.waitTicks = 0;
    }

    /** A piece has arrived. */
    void arrive(ServerLevel level) {
        int here = Math.min(this.getPieces(), this.getPiecesHere() + 1);
        this.entityData.set(DATA_HERE, here);
        ModSounds.play(level, this.position().add(0.0, HEIGHT, 0.0), ModSounds.DUST_ARRIVE, 2.0F, 0.6F + 0.6F * here / this.getPieces());
        this.tell(level, Component.translatable("message.cosmicwizard.dust.arrives", here, this.getPieces()));
    }

    // ------------------------------------------------------------------ every tick

    @Override
    public void tick() {
        super.tick();
        if (this.entityData.get(DATA_GATHERS)) this.gatherTicks++;
        if (!(this.level() instanceof ServerLevel level)) {
            this.sparkle();
            return;
        }
        if (this.entityData.get(DATA_GATHERS)) {
            float progress = this.getGathering(0.0F);
            if (this.gatherTicks % 12 == 1) ModSounds.play(level, this.position().add(0.0, HEIGHT, 0.0), ModSounds.RISE, 1.4F + progress, 0.7F + progress);
            if (this.gatherTicks < GATHER_TICKS) return;
            Vec3 c = this.position().add(0.0, HEIGHT - 0.5, 0.0);
            level.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 3, 0.4, 0.4, 0.4, 0.0);
            level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 80, 0.2, 0.2, 0.2, 0.3);
            SoulWizard.appear(level, this.position());
            this.discard();
            return;
        }
        if (this.tickCount % 20 == 0) this.lookForStatues(level);
        // everybody is dead: wait until the last pieces are here (but not forever)
        if (this.standing.isEmpty() && (this.getPiecesHere() >= this.getPieces() || ++this.waitTicks > FLIGHT * 3)) {
            this.entityData.set(DATA_HERE, this.getPieces());
            this.entityData.set(DATA_GATHERS, true);
            ModSounds.play(level, this.position().add(0.0, HEIGHT, 0.0), ModSounds.DUST_GATHER, 3.0F, 0.8F);
            this.tell(level, Component.translatable("message.cosmicwizard.dust.gathers"));
        }
    }

    /** A statue that was removed without dying can't send its dust. It must not stop the others forever. */
    private void lookForStatues(ServerLevel level) {
        List<UUID> lost = new ArrayList<>();
        for (Map.Entry<UUID, Integer> entry : this.standing.entrySet()) {
            boolean there = level.getEntity(entry.getKey()) instanceof StatueMob;
            entry.setValue(there ? 0 : entry.getValue() + 1);
            if (entry.getValue() > LOST_AFTER) lost.add(entry.getKey());
        }
        for (UUID id : lost) {
            this.standing.remove(id);
            this.arrive(level);
        }
    }

    /** Client: a trail behind every piece, and a thin ring of dust where they fly. */
    private void sparkle() {
        double time = this.level().getGameTime();
        float gathering = this.getGathering(0.0F);
        for (int i = 0; i < this.getPiecesHere(); i++) {
            for (int back = 0; back < 3; back++) {
                Vec3 p = this.position().add(this.pieceAt(i, time - back * 0.7, gathering));
                this.level().addParticle(Magic.dust(Magic.anyColor(this.random), 1.5F - back * 0.3F),
                        p.x + (this.random.nextDouble() - 0.5) * 0.3, p.y + (this.random.nextDouble() - 0.5) * 0.3, p.z + (this.random.nextDouble() - 0.5) * 0.3, 0.0, 0.0, 0.0);
            }
        }
        for (int i = 0; i < 2; i++) {
            double angle = this.random.nextDouble() * Math.PI * 2.0, r = RADIUS * (1.0 - gathering * gathering);
            this.level().addParticle(Magic.dust(Magic.GOLD, 0.7F), getX() + Math.cos(angle) * r, getY() + HEIGHT, getZ() + Math.sin(angle) * r, 0.0, 0.0, 0.0);
        }
        if (gathering > 0.0F) { // light shoots up from the floor
            this.level().addParticle(ParticleTypes.END_ROD, getX() + (this.random.nextDouble() - 0.5) * 2.0, getY() + 0.2, getZ() + (this.random.nextDouble() - 0.5) * 2.0, 0.0, 0.08 + gathering * 0.15, 0.0);
        }
    }

    private void tell(ServerLevel level, Component text) {
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(this) < 64.0 * 64.0) player.sendOverlayMessage(text);
        }
    }

    // ------------------------------------------------------------------ entity basics

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_PIECES, 1);
        builder.define(DATA_HERE, 0);
        builder.define(DATA_GATHERS, false);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        out.putInt("Pieces", this.getPieces());
        out.putInt("Here", this.getPiecesHere());
        StringBuilder ids = new StringBuilder();
        for (UUID id : this.standing.keySet()) ids.append(id).append(' ');
        out.putString("Standing", ids.toString().trim());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        this.entityData.set(DATA_PIECES, in.getIntOr("Pieces", 1));
        this.entityData.set(DATA_HERE, in.getIntOr("Here", 0));
        this.standing.clear();
        for (String id : in.getStringOr("Standing", "").split(" ")) {
            if (id.length() == 36) this.standing.put(UUID.fromString(id), 0);
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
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
