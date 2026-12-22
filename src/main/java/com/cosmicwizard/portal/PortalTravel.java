package com.cosmicwizard.portal;

import com.cosmicwizard.Config;
import com.cosmicwizard.entity.CosmicWizard;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Everything about travelling through star portals: who may travel, where you land safely, and the teleport itself. */
public final class PortalTravel {
    private PortalTravel() {}

    /** After a trip, star portals ignore you for this long, so you don't bounce back and forth. */
    public static final int TRAVEL_COOLDOWN = 40;

    /** entity -> server tick when it may use a star portal again */
    private static final Map<UUID, Integer> COOLDOWNS = new HashMap<>();

    /** A place to go: which dimension and where. */
    public record Destination(ServerLevel level, Vec3 pos) {}

    // ------------------------------------------------------------------ who may travel

    public static boolean canTravel(Entity e) {
        if (!e.isAlive() || e.isSpectator() || !e.canUsePortal(false)) return false; // bosses like the Wither say no here
        if (CosmicWizard.isCosmic(e)) return false; // the Wizard and his own magic
        if (!(e instanceof LivingEntity || e instanceof ItemEntity || e instanceof ExperienceOrb || e instanceof Projectile)) return false;
        return !onCooldown(e);
    }

    private static boolean onCooldown(Entity e) {
        Integer until = COOLDOWNS.get(e.getUUID());
        if (until == null || !(e.level() instanceof ServerLevel level)) return false;
        int left = until - level.getServer().getTickCount();
        return left > 0 && left <= TRAVEL_COOLDOWN; // more than that = left over from another world
    }

    private static void startCooldown(Entity e, MinecraftServer server) {
        int now = server.getTickCount();
        if (COOLDOWNS.size() > 256) COOLDOWNS.values().removeIf(until -> until <= now || until > now + TRAVEL_COOLDOWN);
        COOLDOWNS.put(e.getUUID(), now + TRAVEL_COOLDOWN);
    }

    // ------------------------------------------------------------------ travelling

    /** Moves an entity (and its riders) to a spot in any dimension. Returns the entity on the other side, or null. */
    public static Entity travel(Entity e, ServerLevel to, Vec3 pos, float yRot) {
        startCooldown(e, to.getServer());
        // thrown things keep flying in the direction the exit looks, everything else stands still
        Vec3 motion = Vec3.ZERO;
        if (e instanceof Projectile || e instanceof ItemEntity) {
            motion = Vec3.directionFromRotation(0.0F, yRot).scale(e.getDeltaMovement().length());
        }
        Entity moved = e.teleport(new TeleportTransition(to, pos, motion, yRot, e.getXRot(), TeleportTransition.PLACE_PORTAL_TICKET));
        if (moved != null) moved.resetFallDistance();
        return moved;
    }

    // ------------------------------------------------------------------ dimensions

    /** The dimension with this id ("minecraft:the_nether"), or null if there is none (or the text is nonsense). */
    public static ServerLevel dimension(MinecraftServer server, String id) {
        Identifier key = Identifier.tryParse(id.trim());
        if (key == null) return null;
        ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, key);
        return server.getLevel(dimension);
    }

    /** Is the Star Portal Core allowed to go there? (config: blockedDimensions) */
    public static boolean coreMayReach(ServerLevel level) {
        String id = level.dimension().identifier().toString();
        for (String blocked : Config.CORE_BLOCKED_DIMENSIONS.get()) {
            if (blocked.trim().equals(id)) return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ landing safely

    private static void loadChunk(ServerLevel level, double x, double z) {
        level.getChunk(Mth.floor(x) >> 4, Mth.floor(z) >> 4);
    }

    /** The wanted spot, or the first free spot above it if that one is inside blocks. */
    public static Vec3 safeSpot(ServerLevel level, Vec3 wanted, float width, float height) {
        loadChunk(level, wanted.x, wanted.z);
        if (level.noCollision(boxAt(wanted, width, height))) return wanted;
        for (int up = 1; up <= 96; up++) {
            Vec3 higher = new Vec3(wanted.x, Mth.floor(wanted.y) + up, wanted.z);
            if (higher.y >= level.getMaxY()) break;
            if (level.noCollision(boxAt(higher, width, height))) return higher;
        }
        return wanted;
    }

    private static AABB boxAt(Vec3 feet, float width, float height) {
        double half = width / 2.0 - 0.01;
        return new AABB(feet.x - half, feet.y + 0.01, feet.z - half, feet.x + half, feet.y + height, feet.z + half);
    }

    // ------------------------------------------------------------------ where a portal punch sends you

    /** Picks one of the config's punchDestinations. Null only if nothing at all worked. */
    public static Destination punchDestination(ServerLevel from, Vec3 origin, RandomSource random) {
        List<? extends String> options = Config.PUNCH_DESTINATIONS.get();
        String pick = options.isEmpty() ? "same" : options.get(random.nextInt(options.size()));
        if (!pick.trim().equals("same")) {
            ServerLevel to = dimension(from.getServer(), pick);
            if (to != null && to != from) {
                return new Destination(to, landingIn(to, from, origin));
            }
        }
        return somewhereElse(from, origin, random);
    }

    /** Same dimension: a dry, solid place between the config's minimum and maximum distance. */
    private static Destination somewhereElse(ServerLevel level, Vec3 origin, RandomSource random) {
        int min = Config.PUNCH_MIN_DISTANCE.get();
        int max = Math.max(min + 1, Config.PUNCH_MAX_DISTANCE.get());
        for (int tries = 0; tries < 32; tries++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double distance = min + random.nextDouble() * (max - min);
            int x = Mth.floor(origin.x + Math.cos(angle) * distance);
            int z = Mth.floor(origin.z + Math.sin(angle) * distance);
            BlockPos ground = findGround(level, x, z, Mth.floor(origin.y));
            if (ground != null) return new Destination(level, Vec3.atBottomCenterOf(ground));
        }
        return null;
    }

    /** Another dimension: the matching place there, or a small obsidian platform if nothing is safe. */
    private static Vec3 landingIn(ServerLevel to, ServerLevel from, Vec3 origin) {
        if (to.dimension() == Level.END) {
            BlockPos feet = new BlockPos(100, 49, 0); // where End portals drop you too
            makePlatform(to, feet);
            return Vec3.atBottomCenterOf(feet);
        }
        double scale = from.dimensionType().coordinateScale() / to.dimensionType().coordinateScale();
        int x = Mth.floor(origin.x * scale), z = Mth.floor(origin.z * scale);
        int startY = Mth.clamp(Mth.floor(origin.y), to.getMinY() + 8, to.getMinY() + to.dimensionType().logicalHeight() - 12);
        for (int radius = 0; radius <= 24; radius += 3) {
            for (int dx = -radius; dx <= radius; dx += 3) {
                for (int dz = -radius; dz <= radius; dz += 3) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue; // only the edge, the inside was checked before
                    BlockPos ground = findGround(to, x + dx, z + dz, startY);
                    if (ground != null) return Vec3.atBottomCenterOf(ground);
                }
            }
        }
        BlockPos feet = new BlockPos(x, startY, z);
        loadChunk(to, x, z);
        makePlatform(to, feet);
        return Vec3.atBottomCenterOf(feet);
    }

    /** The feet position of a safe place to stand in this column, or null. */
    private static BlockPos findGround(ServerLevel level, int x, int z, int nearY) {
        if (!level.getWorldBorder().isWithinBounds(new BlockPos(x, nearY, z))) return null;
        loadChunk(level, x, z);
        if (!level.dimensionType().hasCeiling()) {
            BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            return canStandAt(level, top) ? top : null;
        }
        // dimensions with a roof (the Nether): look up and down from the start height
        int bottom = level.getMinY() + 5, roof = level.getMinY() + level.dimensionType().logicalHeight() - 8;
        for (int d = 0; d < roof - bottom; d++) {
            for (int y : new int[] {nearY + d, nearY - d}) {
                if (y < bottom || y > roof) continue;
                BlockPos pos = new BlockPos(x, y, z);
                if (canStandAt(level, pos)) return pos;
            }
        }
        return null;
    }

    private static boolean canStandAt(ServerLevel level, BlockPos feet) {
        BlockPos floor = feet.below();
        if (floor.getY() <= level.getMinY()) return false;
        BlockState ground = level.getBlockState(floor);
        return ground.isFaceSturdy(level, floor, Direction.UP) && !ground.is(Blocks.MAGMA_BLOCK) && !ground.is(Blocks.CACTUS)
                && isFree(level, feet) && isFree(level, feet.above());
    }

    private static boolean isFree(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty()
                && !state.is(Blocks.FIRE) && !state.is(Blocks.SOUL_FIRE);
    }

    /** 5x5 obsidian with 3 blocks of air above. */
    private static void makePlatform(ServerLevel level, BlockPos feet) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                level.setBlockAndUpdate(feet.offset(dx, -1, dz), Blocks.OBSIDIAN.defaultBlockState());
                for (int dy = 0; dy < 3; dy++) {
                    level.setBlockAndUpdate(feet.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                }
            }
        }
    }
}
