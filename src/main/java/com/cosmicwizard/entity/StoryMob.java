package com.cosmicwizard.entity;

import com.cosmicwizard.ModSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.RegistryObject;

/** Somebody who has something to say: the King Wizard and the Dark Lord. What they say appears above your hotbar. */
public abstract class StoryMob extends Monster {
    private static final EntityDataAccessor<Integer> DATA_STORY_POSE = SynchedEntityData.defineId(StoryMob.class, EntityDataSerializers.INT);

    private Component line;
    private int lineLeft;

    // client: smooth animations
    public int poseFrom, poseTo;
    public float poseBlend = 1.0F, poseBlendO = 1.0F;

    protected StoryMob(EntityType<? extends StoryMob> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_STORY_POSE, 0);
    }

    public int getStoryPose() { return this.entityData.get(DATA_STORY_POSE); }

    protected void setStoryPose(int pose) {
        if (this.getStoryPose() != pose) this.entityData.set(DATA_STORY_POSE, pose);
    }

    /** The color of his words. */
    protected abstract int voice();

    /** Every tick on the server. */
    protected abstract void tickStory(ServerLevel level);

    // ------------------------------------------------------------------ talking

    /** Everybody near him can read it for so many ticks. */
    protected void say(String key, int ticks, Object... args) {
        MutableComponent text = Component.translatable("story.cosmicwizard." + key, args);
        this.line = text.withStyle(s -> s.withColor(this.voice()));
        this.lineLeft = ticks;
        this.showLine();
    }

    /** Only for one player, for example because he has hit him. */
    protected void sayTo(ServerPlayer player, String key) {
        if (this.lineLeft <= 0) player.sendOverlayMessage(Component.translatable("story.cosmicwizard." + key).withStyle(s -> s.withColor(this.voice())));
    }

    protected boolean isTalking() { return this.lineLeft > 0; }

    private void showLine() {
        if (this.level() instanceof ServerLevel level) {
            for (ServerPlayer player : level.players()) {
                if (player.distanceTo(this) < 64.0F) player.sendOverlayMessage(this.line);
            }
        }
    }

    // ------------------------------------------------------------------ every tick

    @Override
    public void tick() {
        super.tick();
        this.yBodyRot = this.getYRot(); // the whole body turns, not only the head
        if (this.level() instanceof ServerLevel level) {
            if (this.lineLeft > 0 && --this.lineLeft % 20 == 0 && this.lineLeft > 0) this.showLine(); // the game hides it after three seconds
            if (this.isAlive()) this.tickStory(level);
        } else {
            int pose = this.getStoryPose();
            if (pose != this.poseTo) {
                this.poseFrom = this.tickCount <= 2 ? pose : this.poseTo;
                this.poseTo = pose;
                this.poseBlend = 0.0F;
            }
            this.poseBlendO = this.poseBlend;
            this.poseBlend = Math.min(1.0F, this.poseBlend + 0.17F);
        }
    }

    // ------------------------------------------------------------------ helpers

    protected void turnTo(Vec3 place, float speed) {
        Vec3 way = place.subtract(this.position());
        if (way.x * way.x + way.z * way.z < 0.01) return;
        float turn = Mth.clamp(Mth.wrapDegrees(Magic.yRotOf(way) - this.getYRot()), -speed, speed);
        this.setYRot(this.getYRot() + turn);
        this.yHeadRot = this.getYRot();
        double flat = Math.sqrt(way.x * way.x + way.z * way.z);
        this.setXRot((float) Mth.clamp(-Mth.atan2(way.y, flat) * Mth.RAD_TO_DEG, -40.0, 40.0));
    }

    protected void play(RegistryObject<SoundEvent> sound, float volume, float pitch) {
        ModSounds.play(this.level(), this.position().add(0.0, this.getBbHeight() * 0.5, 0.0), sound, volume, pitch);
    }

    protected ServerPlayer nearest(ServerLevel level, double range) {
        ServerPlayer best = null;
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || !player.isAlive() || player.distanceTo(this) > range) continue;
            if (best == null || player.distanceToSqr(this) < best.distanceToSqr(this)) best = player;
        }
        return best;
    }

    /** As long as nobody can see him, nobody can hit him either. */
    @Override
    public boolean isPickable() {
        return !this.isInvisible() && super.isPickable();
    }

    @Override
    public void checkDespawn() {
        // he never disappears
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canUsePortal(boolean ignorePassenger) {
        return false;
    }
}
