package com.cosmicwizard.entity;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModSounds;
import com.cosmicwizard.portal.PortalTravel;
import com.cosmicwizard.portal.StarShape;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * A blue star-shaped portal. Walk (or fall, or get punched) into the star and you come out at its target,
 * in this dimension or in another one. It works for players, mobs, items and arrows, but not for bosses.
 *
 * It closes after its lifetime. A portal can also open a "way back": a second star next to the place where you
 * arrive that leads back here, so nobody gets stuck on the other side.
 */
public class StarPortal extends Entity {
    /** Size (1 = normal, about 3 x 3 blocks). */
    private static final EntityDataAccessor<Float> DATA_SIZE = SynchedEntityData.defineId(StarPortal.class, EntityDataSerializers.FLOAT);
    /** True while it shrinks away. */
    private static final EntityDataAccessor<Boolean> DATA_CLOSING = SynchedEntityData.defineId(StarPortal.class, EntityDataSerializers.BOOLEAN);

    /** True if it lies on the ground like a hole. Only decoration. */
    private static final EntityDataAccessor<Boolean> DATA_FLAT = SynchedEntityData.defineId(StarPortal.class, EntityDataSerializers.BOOLEAN);

    public static final int OPEN_TICKS = 12;
    public static final int CLOSE_TICKS = 10;
    /** You can walk in a bit before the last inner star is open. */
    private static final int USABLE_TICKS = 8;
    public static final int BLUE = 0x3FA9FF, LIGHT_BLUE = 0xBFE6FF;

    private String targetDimension = "";    // empty = only decoration, goes nowhere
    private Vec3 target = Vec3.ZERO;
    private float targetYRot;
    private int life = 100;                 // ticks until it closes, -1 = stays open
    private int wayBackLife;                // != 0: open a way back for this many ticks (-1 = until used)
    private boolean wayBackOpened;
    private int wayBackSleep;               // the way back sleeps for this many ticks, see onlyIfHeForgets
    private int asleep;                     // > 0: nobody can see or use this star yet
    private String closesAfter = "";        // UUID: shortly after this entity used it, the portal closes
    private boolean closesAfterUse;         // shortly after any player used it, the portal closes
    private UUID pulled;                    // the victim of a portal punch: gets pulled in
    private int pullTicks;
    private UUID victim;                    // the same victim, remembered for the Wizard who wants to follow
    private boolean victimArrived;

    /** How long it has been closing. Counted on both sides (the client uses it for the animation). */
    public int closingTicks;

    public StarPortal(EntityType<? extends StarPortal> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    // ------------------------------------------------------------------ opening one

    /**
     * Opens a portal. feet = the ground below the star, yRot = the direction it looks at.
     * With to == null it is only a decoration.
     */
    public static StarPortal open(ServerLevel level, Vec3 feet, float yRot, float size, ServerLevel to, Vec3 target, float targetYRot, int life) {
        StarPortal portal = place(level, feet, yRot, size, to, target, targetYRot, life);
        Vec3 c = portal.center();
        ModSounds.play(level, c, ModSounds.PORTAL_OPEN, size < 0.8F ? 0.6F : 1.4F, size < 0.8F ? 1.7F : 1.1F);
        level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, (int) (24 * size), 0.6 * size, 0.7 * size, 0.6 * size, 0.06);
        return portal;
    }

    /** A star that lies on the ground (or in the sky). It doesn't do anything by itself, see story/Story. */
    public static StarPortal openOnTheGround(ServerLevel level, Vec3 middle, float size, int life) {
        StarPortal portal = open(level, middle, 0.0F, size, null, Vec3.ZERO, 0.0F, life);
        portal.entityData.set(DATA_FLAT, true);
        return portal;
    }

    private static StarPortal place(ServerLevel level, Vec3 feet, float yRot, float size, ServerLevel to, Vec3 target, float targetYRot, int life) {
        StarPortal portal = new StarPortal(CosmicWizardMod.STAR_PORTAL.get(), level);
        portal.snapTo(feet.x, feet.y, feet.z, yRot, 0.0F);
        portal.entityData.set(DATA_SIZE, size);
        portal.life = life;
        if (to != null) {
            portal.targetDimension = to.dimension().identifier().toString();
            portal.target = target;
            portal.targetYRot = targetYRot;
        }
        level.addFreshEntity(portal);
        return portal;
    }

    /** Also open a portal back next to the place where people arrive. ticks: how long it stays, -1 = until someone goes back. */
    public StarPortal withWayBack(int ticks) {
        this.wayBackLife = ticks;
        return this;
    }

    /**
     * The Wizard comes after you, so normally there is no way back. But maybe he can't: you closed the game in that very
     * moment, or you are a spectator now. That's why the way back is there, but it sleeps. When he arrives, it disappears
     * ({@link #heIsHere}). If he doesn't, it opens after this many ticks, and you never get stuck on the other side.
     */
    public StarPortal onlyIfHeForgets(int ticks) {
        this.wayBackSleep = ticks;
        return this;
    }

    /** The Wizard has followed somebody to this place: the sleeping stars around here are not needed. */
    static void heIsHere(ServerLevel level, Vec3 place) {
        for (StarPortal star : level.getEntitiesOfClass(StarPortal.class, new AABB(place, place).inflate(48.0), star -> star.asleep > 0)) star.discard();
    }

    /** It closes a few seconds after the first player has used it. */
    public StarPortal closeAfterUse() {
        this.closesAfterUse = true;
        return this;
    }

    /** Pull this entity in right away (portal punch). */
    public void pullIn(Entity victim) {
        this.pulled = victim.getUUID();
        this.victim = victim.getUUID();
        this.pullTicks = 0;
    }

    /** True as soon as the victim of the punch has come out on the other side. */
    public boolean hasVictimArrived() { return this.victimArrived; }

    /** True if the victim got away. */
    public boolean hasVictimEscaped() { return !this.victimArrived && this.pulled == null; }

    /** Start closing. */
    public void close() {
        if (this.isClosing()) return;
        this.entityData.set(DATA_CLOSING, true);
        ModSounds.play(level(), center(), ModSounds.PORTAL_CLOSE, 0.8F, 1.2F);
    }

    // ------------------------------------------------------------------ every tick

    @Override
    public void tick() {
        super.tick();
        if (this.isClosing()) {
            this.closingTicks++;
            if (this.closingTicks >= CLOSE_TICKS && !this.level().isClientSide()) this.discard();
            return;
        }
        if (!(this.level() instanceof ServerLevel level)) {
            this.sparkle();
            return;
        }
        if (this.asleep > 0) {
            if (--this.asleep > 0) return;
            StarPortal awake = open(level, this.position(), this.getYRot(), 1.0F, PortalTravel.dimension(level.getServer(), this.targetDimension),
                    this.target, this.targetYRot, this.life);
            awake.closesAfter = this.closesAfter;
            this.discard();
            return;
        }
        if (this.life > 0 && --this.life == 0) {
            this.close();
            return;
        }
        if (this.targetDimension.isEmpty()) return;
        this.pullVictim(level);
        if (this.tickCount < USABLE_TICKS) return; // still opening
        AABB area = this.getBoundingBox().inflate(1.0);
        for (Entity e : level.getEntities(this, area, PortalTravel::canTravel)) {
            if (this.touches(e)) this.send(level, e);
        }
    }

    /** Is the entity in the star, or does it fly through it in this tick? */
    private boolean touches(Entity e) {
        float size = this.getSize();
        Vec3 offset = e.getBoundingBox().getCenter().subtract(this.center());
        if (Math.abs(offset.y) > 1.45 * size + e.getBbHeight() * 0.5) return false;
        Vec3 out = this.facing();
        double side = Math.abs(offset.x * out.z - offset.z * out.x);
        if (side > 1.2 * size + e.getBbWidth() * 0.4) return false;
        double depth = offset.dot(out);
        double next = depth + e.getDeltaMovement().dot(out);
        return Math.abs(depth) < 0.3 + e.getBbWidth() * 0.5 || depth * next < 0.0;
    }

    private void send(ServerLevel here, Entity traveller) {
        ServerLevel to = PortalTravel.dimension(here.getServer(), this.targetDimension);
        if (to == null) { // that dimension is gone
            this.close();
            return;
        }
        String id = traveller.getUUID().toString();
        float width = traveller.getBbWidth(), height = traveller.getBbHeight();
        Vec3 from = traveller.position();
        Vec3 spot = PortalTravel.safeSpot(to, this.target, width, height);
        Entity arrived = PortalTravel.travel(traveller, to, spot, this.targetYRot);
        if (arrived == null) return;
        if (traveller.getUUID().equals(this.victim)) this.victimArrived = true;

        travelEffects(here, from.add(0.0, height * 0.5, 0.0));
        travelEffects(to, spot.add(0.0, height * 0.5, 0.0));
        if (this.wayBackLife != 0 && !this.wayBackOpened) {
            this.wayBackOpened = true;
            this.openWayBack(here, to, spot, id);
        }
        boolean done = this.closesAfter.equals(id) || (this.closesAfterUse && traveller instanceof Player);
        if (done && (this.life < 0 || this.life > 200)) this.life = 200; // stays open 10 more seconds for friends
    }

    private static void travelEffects(ServerLevel level, Vec3 pos) {
        ModSounds.play(level, pos, ModSounds.PORTAL_TRAVEL, 1.0F, 1.2F);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.x, pos.y, pos.z, 40, 0.3, 0.6, 0.3, 0.1);
        level.sendParticles(new DustParticleOptions(BLUE, 1.4F), pos.x, pos.y, pos.z, 20, 0.4, 0.7, 0.4, 0.0);
    }

    /** The way back: a star 3 blocks from the place where the first traveller arrived. */
    private void openWayBack(ServerLevel here, ServerLevel to, Vec3 arrival, String traveller) {
        float back = this.targetYRot + 180.0F; // behind you if there is room
        float yRot = back;
        for (float turn : new float[] {0.0F, 45.0F, -45.0F, 90.0F, -90.0F, 135.0F, -135.0F, 180.0F}) {
            Vec3 test = arrival.add(Vec3.directionFromRotation(0.0F, back + turn).scale(3.0));
            if (to.noCollision(new AABB(test.x - 0.6, test.y + 0.1, test.z - 0.6, test.x + 0.6, test.y + 2.2, test.z + 0.6))) {
                yRot = back + turn;
                break;
            }
        }
        Vec3 feet = arrival.add(Vec3.directionFromRotation(0.0F, yRot).scale(3.0));
        // it leads to a spot in front of this portal
        Vec3 home = this.position().add(this.facing().scale(2.0));
        StarPortal portal = this.wayBackSleep > 0
                ? place(to, feet, yRot + 180.0F, 0.0F, here, home, this.getYRot(), this.wayBackLife)
                : open(to, feet, yRot + 180.0F, 1.0F, here, home, this.getYRot(), this.wayBackLife);
        portal.asleep = this.wayBackSleep;
        portal.closesAfter = traveller;
    }

    private void pullVictim(ServerLevel level) {
        if (this.pulled == null) return;
        Entity victim = level.getEntity(this.pulled);
        this.pullTicks++;
        if (victim == null || !victim.isAlive() || victim.distanceTo(this) > 9.0F) {
            this.pulled = null; // got away
            return;
        }
        Vec3 way = this.center().subtract(victim.getBoundingBox().getCenter());
        if (way.length() < 1.2 || this.pullTicks > 10) {
            this.pulled = null;
            this.send(level, victim);
            return;
        }
        victim.setDeltaMovement(way.normalize().scale(0.75));
        victim.hurtMarked = true;
    }

    /** Client: blue sparks along the edge of the star. */
    private void sparkle() {
        float size = this.getSize() * Math.min(1.0F, this.tickCount / (float) OPEN_TICKS);
        if (size <= 0.0F) return; // it sleeps
        Vec3 c = this.center(), out = this.facing();
        for (int i = 0; i < 3; i++) {
            float[] p = StarShape.randomEdgePoint(this.random);
            if (this.isFlat()) {
                this.level().addParticle(new DustParticleOptions(this.random.nextInt(4) == 0 ? LIGHT_BLUE : BLUE, 1.0F), getX() + p[0] * size, getY() + 0.1, getZ() + p[1] * size, 0.0, 0.05, 0.0);
                continue;
            }
            double x = c.x + out.z * p[0] * size, y = c.y + p[1] * size, z = c.z - out.x * p[0] * size;
            this.level().addParticle(new DustParticleOptions(this.random.nextInt(4) == 0 ? LIGHT_BLUE : BLUE, 0.8F), x, y, z, 0.0, 0.0, 0.0);
            if (this.random.nextInt(8) == 0) {
                double push = (this.random.nextDouble() - 0.5) * 0.08;
                this.level().addParticle(ParticleTypes.END_ROD, x, y, z, out.x * push, 0.01, out.z * push);
            }
        }
    }

    // ------------------------------------------------------------------ small helpers

    public float getSize() { return this.entityData.get(DATA_SIZE); }

    public boolean isFlat() { return this.entityData.get(DATA_FLAT); }

    public boolean isClosing() { return this.entityData.get(DATA_CLOSING); }

    /** The middle of the star. */
    public Vec3 center() {
        return this.position().add(0.0, StarShape.CENTER_Y * this.getSize(), 0.0);
    }

    /** The direction the star looks at (flat, length 1). */
    public Vec3 facing() {
        float angle = this.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(angle), 0.0, Mth.cos(angle));
    }

    // ------------------------------------------------------------------ entity basics

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_SIZE, 1.0F);
        builder.define(DATA_CLOSING, false);
        builder.define(DATA_FLAT, false);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        out.putString("TargetDimension", this.targetDimension);
        out.putDouble("TargetX", this.target.x);
        out.putDouble("TargetY", this.target.y);
        out.putDouble("TargetZ", this.target.z);
        out.putDouble("TargetYRot", this.targetYRot);
        out.putDouble("Size", this.getSize());
        out.putBoolean("Flat", this.isFlat());
        out.putInt("Life", this.life);
        out.putInt("WayBackLife", this.wayBackLife);
        out.putBoolean("WayBackOpened", this.wayBackOpened);
        out.putInt("WayBackSleep", this.wayBackSleep);
        out.putInt("Asleep", this.asleep);
        out.putString("ClosesAfter", this.closesAfter);
        out.putBoolean("ClosesAfterUse", this.closesAfterUse);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        this.targetDimension = in.getStringOr("TargetDimension", "");
        this.target = new Vec3(in.getDoubleOr("TargetX", 0.0), in.getDoubleOr("TargetY", 0.0), in.getDoubleOr("TargetZ", 0.0));
        this.targetYRot = (float) in.getDoubleOr("TargetYRot", 0.0);
        this.entityData.set(DATA_SIZE, (float) in.getDoubleOr("Size", 1.0));
        this.entityData.set(DATA_FLAT, in.getBooleanOr("Flat", false));
        this.life = in.getIntOr("Life", 200);
        if (this.life == 0) this.life = 1; // it was just closing when the game was closed
        this.wayBackLife = in.getIntOr("WayBackLife", 0);
        this.wayBackOpened = in.getBooleanOr("WayBackOpened", false);
        this.wayBackSleep = in.getIntOr("WayBackSleep", 0);
        this.asleep = in.getIntOr("Asleep", 0);
        this.closesAfter = in.getStringOr("ClosesAfter", "");
        this.closesAfterUse = in.getBooleanOr("ClosesAfterUse", false);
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
