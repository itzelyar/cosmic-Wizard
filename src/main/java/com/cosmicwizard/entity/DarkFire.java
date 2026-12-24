package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Fire that goes on by itself after the Dark Lord has made it. It only consists of particles, so it never burns down anything. */
abstract class DarkFire {
    int age;
    final Set<UUID> hit = new HashSet<>();

    /** Every tick. True = it is over. */
    abstract boolean tick(DarkLord lord, ServerLevel level);

    static double fire() { return Config.LORD_FIRE_DAMAGE.get(); }

    /** A ring of fire that runs over the ground. Jump over it! */
    static final class Wave extends DarkFire {
        private final Vec3 middle;
        private final double reach;

        Wave(Vec3 middle, double reach) {
            this.middle = middle;
            this.reach = reach;
        }

        @Override
        boolean tick(DarkLord lord, ServerLevel level) {
            double r = 1.0 + ++this.age * 0.5;
            if (this.age % 2 == 0) Magic.ring(level, this.middle, r, ParticleTypes.FLAME, (int) (r * 5.0));
            for (LivingEntity e : lord.enemies(level, this.middle, r + 1.0, 3.0)) {
                double off = Magic.flatDistance(e.position(), this.middle) - r;
                if (Math.abs(off) > 0.7 + e.getBbWidth() * 0.3 || e.getY() - Magic.floorUnder(level, e.position()).y > 0.35 || !this.hit.add(e.getUUID())) continue;
                lord.burn(level, e, fire(), 3.0F);
                Magic.knockAway(e, Magic.flat(e.position().subtract(this.middle)), 0.6, 0.45);
            }
            return r > this.reach;
        }
    }

    /** It follows you slowly and pulls you in. */
    static final class Tornado extends DarkFire {
        private Vec3 at;

        Tornado(Vec3 at) { this.at = at; }

        @Override
        boolean tick(DarkLord lord, ServerLevel level) {
            this.age++;
            LivingEntity enemy = lord.enemy();
            if (enemy != null) {
                Vec3 way = Magic.flat(enemy.position().subtract(this.at)), next = this.at.add(way.scale(0.17));
                next = Magic.floorUnder(level, next.add(0.0, 1.2, 0.0), 4);
                if (!Magic.isSolid(level, BlockPos.containing(next.x, next.y + 0.5, next.z))) this.at = next;
            }
            for (int i = 0; i < 7; i++) {
                double y = i * 0.75, a = this.age * 0.6 + i * 0.9, r = 0.4 + y * 0.32;
                level.sendParticles(ParticleTypes.FLAME, this.at.x + Math.cos(a) * r, this.at.y + y, this.at.z + Math.sin(a) * r, 1, 0.05, 0.05, 0.05, 0.01);
                if (i % 3 == 0) level.sendParticles(ParticleTypes.LARGE_SMOKE, this.at.x - Math.cos(a) * r, this.at.y + y, this.at.z - Math.sin(a) * r, 1, 0.05, 0.05, 0.05, 0.0);
            }
            if (this.age % 14 == 0) ModSounds.play(level, this.at, ModSounds.FIRE_SHOOT, 0.7F, 0.5F);
            if (this.age % 5 == 0) {
                for (LivingEntity e : lord.enemies(level, this.at, 5.0, 5.0)) {
                    double distance = Magic.flatDistance(e.position(), this.at);
                    if (distance < 1.7 + e.getBbWidth() * 0.4) {
                        if (this.age % 10 == 0) lord.burn(level, e, fire() * 0.6, 2.0F);
                    } else if (lord.mayPull(e)) {
                        e.setDeltaMovement(e.getDeltaMovement().scale(0.6).add(Magic.flat(this.at.subtract(e.position())).scale(0.32)));
                        e.hurtMarked = true;
                    }
                }
            }
            return this.age > 160;
        }
    }

    /** The fire of his sword flies on after a cut. */
    static final class Blade extends DarkFire {
        private final Vec3 way;
        private Vec3 at;

        Blade(Vec3 at, Vec3 way) {
            this.at = at;
            this.way = way;
        }

        @Override
        boolean tick(DarkLord lord, ServerLevel level) {
            this.at = this.at.add(this.way.scale(0.85));
            Vec3 side = new Vec3(-this.way.z, 0.0, this.way.x);
            for (double d = -1.6; d <= 1.6; d += 0.4) {
                Vec3 p = this.at.add(side.scale(d)).add(this.way.scale(-Math.abs(d) * 0.5));
                level.sendParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 1, 0.0, 0.05, 0.0, 0.0);
            }
            for (LivingEntity e : lord.enemies(level, this.at.subtract(0.0, 1.0, 0.0), 1.7, 2.4)) {
                if (!this.hit.add(e.getUUID())) continue;
                lord.burn(level, e, fire(), 3.0F);
                Magic.knockAway(e, this.way, 0.5, 0.25);
            }
            return ++this.age > 30 || Magic.isSolid(level, BlockPos.containing(this.at));
        }
    }

    /** A cage of fire around you that gets smaller and smaller, and then it explodes. Run through it as early as you can. */
    static final class Cage extends DarkFire {
        private static final int END = 74;
        private final Vec3 middle;

        Cage(Vec3 middle) { this.middle = middle; }

        @Override
        boolean tick(DarkLord lord, ServerLevel level) {
            this.age++;
            double r = this.age < 22 ? 5.5 : 5.5 - (this.age - 22) * 0.085;
            if (this.age % 2 == 0) {
                for (int y = 0; y < 3; y++) Magic.ring(level, this.middle.add(0.0, y * 0.9, 0.0), r, ParticleTypes.FLAME, 20 + (int) (r * 3.0));
            }
            if (this.age > 22 && this.age % 8 == 0) {
                for (LivingEntity e : lord.enemies(level, this.middle, r + 1.0, 4.0)) {
                    if (Math.abs(Magic.flatDistance(e.position(), this.middle) - r) < 0.8) lord.burn(level, e, fire() * 0.4, 2.0F);
                }
            }
            if (this.age < END) return false;
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.middle.x, this.middle.y + 0.8, this.middle.z, 1, 0.0, 0.0, 0.0, 0.0);
            level.sendParticles(ParticleTypes.FLAME, this.middle.x, this.middle.y + 0.8, this.middle.z, 120, 0.8, 0.8, 0.8, 0.2);
            ModSounds.play(level, this.middle, ModSounds.FIRE_EXPLODE, 2.0F, 0.7F);
            for (LivingEntity e : lord.enemies(level, this.middle, 3.2, 4.0)) lord.burn(level, e, fire() * 2.0, 5.0F);
            return true;
        }
    }

    /** A burning rock falls down on the ring. */
    static final class Meteor extends DarkFire {
        private static final int FALL = 26;
        private final Vec3 at;

        Meteor(Vec3 at) { this.at = at; }

        @Override
        boolean tick(DarkLord lord, ServerLevel level) {
            this.age++;
            if (this.age % 5 == 1) Magic.ring(level, this.at, 2.7, ParticleTypes.FLAME, 22);
            double high = (FALL - this.age) * 0.55;
            level.sendParticles(ParticleTypes.LAVA, this.at.x, this.at.y + high, this.at.z, 2, 0.2, 0.2, 0.2, 0.0);
            level.sendParticles(ParticleTypes.FLAME, this.at.x, this.at.y + high, this.at.z, 12, 0.35, 0.35, 0.35, 0.01);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, this.at.x, this.at.y + high + 0.8, this.at.z, 3, 0.25, 0.4, 0.25, 0.0);
            if (this.age < FALL) return false;
            level.sendParticles(ParticleTypes.EXPLOSION, this.at.x, this.at.y + 0.5, this.at.z, 3, 0.8, 0.3, 0.8, 0.0);
            level.sendParticles(ParticleTypes.FLAME, this.at.x, this.at.y + 0.4, this.at.z, 50, 0.8, 0.3, 0.8, 0.14);
            ModSounds.play(level, this.at, ModSounds.FIRE_EXPLODE, 1.2F, 0.9F);
            for (LivingEntity e : lord.enemies(level, this.at, 2.7, 3.5)) {
                lord.burn(level, e, fire(), 4.0F);
                Magic.knockAway(e, Magic.flat(e.position().subtract(this.at)), 0.6, 0.4);
            }
            return true;
        }
    }
}
