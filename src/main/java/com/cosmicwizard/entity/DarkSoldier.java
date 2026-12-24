package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModSounds;
import com.cosmicwizard.portal.PortalTravel;
import com.cosmicwizard.story.FinalFight;
import com.cosmicwizard.story.Story;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * A soldier in the army of the Dark Lord. They stand in his castle and don't do anything to you, until he fights you:
 * then all of them do. When he is your friend, they fight for you. They are never saved: he calls new ones.
 */
public class DarkSoldier extends StoryMob {
    private Vec3 post = Vec3.ZERO;   // where this one stands
    private int swing, pause = 20, lost;
    private boolean fights;

    public DarkSoldier(EntityType<? extends DarkSoldier> type, Level level) {
        super(type, level);
        this.xpReward = 5;
        AttributeInstance max = this.getAttribute(Attributes.MAX_HEALTH);
        if (max != null) max.setBaseValue(Config.SOLDIER_HEALTH.get());
        this.setHealth(this.getMaxHealth());
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 40.0).add(Attributes.ARMOR, 8.0).add(Attributes.ATTACK_DAMAGE, 10.0)
                .add(Attributes.MOVEMENT_SPEED, 0.29).add(Attributes.FOLLOW_RANGE, 48.0).add(Attributes.KNOCKBACK_RESISTANCE, 0.3)
                .add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.SCALE, 1.05);
    }

    /** They come out of the fire, up to 12 blocks from this place. */
    static void call(ServerLevel level, Vec3 near, int count, double from, double to) {
        for (int i = 0; i < count; i++) {
            Vec3 spot = PortalTravel.spotNear(level, near, from, to, level.getRandom());
            if (spot == null) return;
            DarkSoldier soldier = new DarkSoldier(CosmicWizardMod.DARK_SOLDIER.get(), level);
            soldier.post = spot;
            soldier.snapTo(spot.x, spot.y, spot.z, Magic.yRotOf(near.subtract(spot)) + 180.0F, 0.0F);
            level.addFreshEntity(soldier);
            level.sendParticles(ParticleTypes.FLAME, spot.x, spot.y + 1.0, spot.z, 30, 0.3, 0.7, 0.3, 0.05);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, spot.x, spot.y + 1.0, spot.z, 10, 0.3, 0.7, 0.3, 0.02);
        }
    }

    static List<DarkSoldier> around(ServerLevel level, Vec3 place, double range) {
        return level.getEntitiesOfClass(DarkSoldier.class, Story.around(place, range), LivingEntity::isAlive);
    }

    /** They disappear in smoke. */
    public void leave(ServerLevel level) {
        level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1.0, getZ(), 20, 0.3, 0.7, 0.3, 0.02);
        this.discard();
    }

    /** True if this one fights against players right now. */
    public boolean isEnemy() { return this.fights; }

    @Override
    protected int voice() { return 0xFF8A3A; }

    @Override
    protected void tickStory(ServerLevel level) {
        DarkLord lord = null;
        for (DarkLord l : level.getEntitiesOfClass(DarkLord.class, Story.around(this.position(), 70.0))) {
            if (lord == null || l.distanceTo(this) < lord.distanceTo(this)) lord = l;
        }
        if (lord == null || lord.isInvisible()) { // nobody to fight for
            if (++this.lost > 60) this.leave(level);
            return;
        }
        this.lost = 0;
        this.fights = lord.isFighting();
        LivingEntity enemy = this.fights ? this.nearestEnemy(level) : lord.isFriend() ? FinalFight.nearestEnemy(level, this.position()) : null;
        this.setTarget(enemy);
        if (enemy == null) {
            this.swing = 0;
            this.standAround(level, lord);
            return;
        }
        this.fight(level, enemy);
    }

    private LivingEntity nearestEnemy(ServerLevel level) {
        ServerPlayer best = null;
        for (ServerPlayer player : level.players()) {
            if (CosmicWizard.canHit(player) && player.distanceTo(this) < 40.0F && (best == null || player.distanceTo(this) < best.distanceTo(this))) best = player;
        }
        return best;
    }

    private void standAround(ServerLevel level, DarkLord lord) {
        this.setStoryPose(DarkLord.POSE_IDLE);
        Vec3 place = lord.isFriend() ? lord.position() : this.post;
        double distance = this.position().distanceTo(place);
        if (distance > (lord.isFriend() ? 6.0 : 1.2)) {
            if (this.tickCount % 10 == 0) this.getNavigation().moveTo(place.x, place.y, place.z, 1.0);
            return;
        }
        this.getNavigation().stop();
        ServerPlayer near = this.nearest(level, 9.0);
        if (near != null) this.turnTo(near.getEyePosition(), 6.0F);
    }

    private void fight(ServerLevel level, LivingEntity enemy) {
        double reach = 2.6 + enemy.getBbWidth() * 0.5, distance = Magic.flatDistance(this.position(), enemy.position());
        if (this.swing == 0) {
            this.turnTo(enemy.getEyePosition(), 16.0F);
            this.setStoryPose(DarkLord.POSE_IDLE);
            if (distance > reach - 0.4) {
                if ((this.tickCount + this.getId()) % 6 == 0) this.getNavigation().moveTo(enemy, 1.15);
            } else {
                this.getNavigation().stop();
            }
            if (--this.pause <= 0 && distance < reach) this.swing = 1;
            return;
        }
        this.swing++;
        if (this.swing < 12) {
            this.setStoryPose(DarkLord.POSE_SLASH_READY);
            this.turnTo(enemy.getEyePosition(), 10.0F);
            return;
        }
        if (this.swing == 12) {
            this.setStoryPose(DarkLord.POSE_SLASH);
            this.play(ModSounds.STEAL_STAB, 0.7F, 1.1F);
            if (distance < reach + 0.4 && Math.abs(enemy.getY() - this.getY()) < 3.0 + enemy.getBbHeight()) {
                double damage = Config.SOLDIER_DAMAGE.get() * (this.fights ? 1.0 : 0.3);
                if (enemy.hurtServer(level, this.damageSources().mobAttack(this), (float) damage)) Magic.knockAway(enemy, Magic.flat(enemy.position().subtract(this.position())), 0.35, 0.2);
            }
        }
        if (this.swing > 20) {
            this.swing = 0;
            this.pause = 14 + this.random.nextInt(22);
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, amount);
        if (source.getEntity() instanceof DarkLord || source.getEntity() instanceof DarkSoldier) return false;
        if (source.getEntity() instanceof ServerPlayer && !this.fights) return false; // your sword doesn't hurt your friends
        return super.hurtServer(level, source, amount);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.STATUE_HURT.get(); }

    @Override
    protected SoundEvent getDeathSound() { return ModSounds.STATUE_DEATH.get(); }
}
