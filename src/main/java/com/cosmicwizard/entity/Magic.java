package com.cosmicwizard.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Small tools that the Wizard, the statues and the Sentinel share. His magic is golden:
 * change the colors here and everything changes with them. (Only the star portals are blue, see StarPortal.)
 */
final class Magic {
    private Magic() {}

    static final int GOLD = 0xFFC83C;
    static final int LIGHT_GOLD = 0xFFEBB0;
    static final int DEEP_GOLD = 0xFF9A24;
    static final int WHITE = 0xFFFFFF;
    /** The colors of cosmic dust. */
    static final int[] COLORS = {GOLD, LIGHT_GOLD, DEEP_GOLD, WHITE, 0xE0A020};

    static DustParticleOptions dust(int color, float size) {
        return new DustParticleOptions(color, size);
    }

    static int anyColor(RandomSource random) {
        return COLORS[random.nextInt(COLORS.length)];
    }

    // ------------------------------------------------------------------ directions

    /** The same direction without up and down, length 1 (or zero). */
    static Vec3 flat(Vec3 v) {
        Vec3 f = new Vec3(v.x, 0.0, v.z);
        return f.lengthSqr() < 1.0E-4 ? Vec3.ZERO : f.normalize();
    }

    /** The yaw somebody has who looks in this direction. */
    static float yRotOf(Vec3 direction) {
        return (float) (Mth.atan2(direction.z, direction.x) * Mth.RAD_TO_DEG) - 90.0F;
    }

    static double flatDistance(Vec3 a, Vec3 b) {
        double dx = a.x - b.x, dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    // ------------------------------------------------------------------ the world around

    static boolean isSolid(ServerLevel level, BlockPos pos) {
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    /** The floor below this spot (at most 6 blocks down). */
    static Vec3 floorUnder(ServerLevel level, Vec3 pos) {
        return floorUnder(level, pos, 6);
    }

    /** The floor below this spot, at most this many blocks down. If there is none: the spot itself. */
    static Vec3 floorUnder(ServerLevel level, Vec3 pos, int blocks) {
        BlockPos p = BlockPos.containing(pos.x, pos.y + 0.2, pos.z);
        for (int i = 0; i < blocks; i++) {
            BlockPos below = p.below();
            if (isSolid(level, below)) return new Vec3(pos.x, p.getY(), pos.z);
            p = below;
        }
        return pos;
    }

    /** Nothing solid between two points. */
    static boolean isClear(ServerLevel level, Vec3 from, Vec3 to, Entity who) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who)).getType() == HitResult.Type.MISS;
    }

    /** Everybody the Wizard may hit, in a round area on the ground. */
    static List<LivingEntity> near(ServerLevel level, Vec3 center, double radius, double height) {
        AABB area = new AABB(center, center).inflate(radius + 1.0, height, radius + 1.0);
        List<LivingEntity> result = new ArrayList<>();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, area, CosmicWizard::canHit)) {
            if (flatDistance(e.position(), center) <= radius + e.getBbWidth() * 0.3) result.add(e);
        }
        return result;
    }

    // ------------------------------------------------------------------ dust

    static void ring(ServerLevel level, Vec3 center, double radius, ParticleOptions type, int count) {
        for (int i = 0; i < count; i++) {
            double a = Math.PI * 2.0 * i / count;
            level.sendParticles(type, center.x + Math.cos(a) * radius, center.y + 0.15, center.z + Math.sin(a) * radius, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    /** A dotted line that shows where something will go. */
    static void dottedLine(ServerLevel level, Vec3 from, Vec3 direction, double length, int color) {
        for (double d = 1.2; d < length; d += 0.9) {
            Vec3 p = from.add(direction.scale(d));
            level.sendParticles(dust(color, 0.8F), p.x, p.y, p.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    /** Two golden strands that wind around each other. power 0 to 1: how far they reach and how bright they are. */
    static void beam(ServerLevel level, Vec3 from, Vec3 to, float power, int time) {
        Vec3 way = to.subtract(from);
        double length = way.length();
        Vec3 step = way.normalize(), side = flat(new Vec3(-step.z, 0.0, step.x));
        for (double d = 0.0; d < length * Math.min(1.0, power * 1.5); d += 0.6) {
            double twist = d * 1.1 - time * 0.5;
            for (int strand = -1; strand <= 1; strand += 2) {
                double s = Math.sin(twist) * 0.22 * strand, u = Math.cos(twist) * 0.22 * strand;
                level.sendParticles(dust(strand < 0 ? DEEP_GOLD : LIGHT_GOLD, 0.7F + power * 0.6F),
                        from.x + step.x * d + side.x * s, from.y + step.y * d + u, from.z + step.z * d + side.z * s, 1, 0.0, 0.0, 0.0, 0.0);
            }
        }
    }

    // ------------------------------------------------------------------ pushing and hurting

    /** Moves somebody with magic. Players move on their own computer, so it has to be told every tick. */
    static void drag(LivingEntity victim, Vec3 speed) {
        victim.setDeltaMovement(speed);
        victim.hurtMarked = true;
        victim.resetFallDistance();
    }

    static void knockAway(LivingEntity victim, Vec3 direction, double strength, double up) {
        victim.setDeltaMovement(direction.x * strength, up, direction.z * strength);
        victim.hurtMarked = true;
    }

    /** A hit that always counts, even if another one landed a moment ago. */
    static boolean hitAgain(ServerLevel level, LivingEntity victim, DamageSource source, double damage) {
        victim.invulnerableTime = 0;
        return victim.hurtServer(level, source, (float) damage);
    }
}
