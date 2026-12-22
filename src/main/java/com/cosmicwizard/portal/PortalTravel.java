package com.cosmicwizard.portal;

import com.cosmicwizard.Config;
import com.cosmicwizard.entity.CosmicWizard;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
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

    /** Loads a chunk right now (and generates it if nobody has ever been there). */
    public static void loadChunk(ServerLevel level, double x, double z) {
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

    /** A trip that is planned while he still charges his punch, so the game can already load that place. */
    public record Plan(ServerLevel level, int x, int z, int nearY) {}

    /**
     * Picks one of the config's punchDestinations and starts loading that place in the background.
     * here and fight = where the fight is right now, home and origin = where his mansion is.
     */
    public static Plan plan(ServerLevel here, Vec3 fight, ServerLevel home, Vec3 origin, RandomSource random) {
        Plan plan = null;
        if (here == home) {
            List<? extends String> options = Config.PUNCH_DESTINATIONS.get();
            String pick = options.isEmpty() ? "same" : options.get(random.nextInt(options.size()));
            ServerLevel to = pick.trim().equals("same") ? null : dimension(here.getServer(), pick);
            if (to != null && to != here) plan = otherDimension(to, here, origin, random);
        }
        // "same", or: from another dimension the next punch always brings you back
        if (plan == null) plan = farAway(home, origin, here == home ? fight : null, random);
        keepLoaded(plan.level(), new Vec3(plan.x(), plan.nearY(), plan.z()), 2);
        return plan;
    }

    /** Between the config's minimum and maximum distance from his mansion, on dry land and not close to the fight. */
    private static Plan farAway(ServerLevel level, Vec3 origin, Vec3 notHere, RandomSource random) {
        int min = Config.PUNCH_MIN_DISTANCE.get();
        int max = Math.max(min + 1, Config.PUNCH_MAX_DISTANCE.get());
        int x = 0, z = 0;
        for (int tries = 0; tries < 60; tries++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double distance = min + random.nextDouble() * (max - min);
            x = Mth.floor(origin.x + Math.cos(angle) * distance);
            z = Mth.floor(origin.z + Math.sin(angle) * distance);
            if (!level.getWorldBorder().isWithinBounds(new BlockPos(x, Mth.floor(origin.y), z))) continue;
            if (notHere != null) {
                double dx = x - notHere.x, dz = z - notHere.z;
                if (dx * dx + dz * dz < min * (double) min * 0.5) continue;
            }
            if (!isWater(level, x, z)) break;
        }
        return new Plan(level, x, z, Mth.floor(origin.y));
    }

    /** Ocean or river? This only looks at the biome map, so nothing has to be generated for it. */
    private static boolean isWater(ServerLevel level, int x, int z) {
        Holder<Biome> biome = level.getUncachedNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(level.getSeaLevel()), QuartPos.fromBlock(z));
        return biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER);
    }

    private static Plan otherDimension(ServerLevel to, ServerLevel from, Vec3 origin, RandomSource random) {
        double angle = random.nextDouble() * Math.PI * 2.0;
        if (to.dimension() == Level.END) { // on the main island, between the towers and the edge
            double distance = 52.0 + random.nextDouble() * 14.0;
            return new Plan(to, Mth.floor(Math.cos(angle) * distance), Mth.floor(Math.sin(angle) * distance), 62);
        }
        double scale = from.dimensionType().coordinateScale() / to.dimensionType().coordinateScale();
        double distance = 100.0 + random.nextDouble() * 150.0;
        return new Plan(to, Mth.floor(origin.x * scale + Math.cos(angle) * distance), Mth.floor(origin.z * scale + Math.sin(angle) * distance), Mth.floor(origin.y));
    }

    /** The end of the trip: the safe place that is closest to the planned one, or a small platform if there is none. Null if it is outside the world. */
    public static Destination land(Plan plan) {
        ServerLevel to = plan.level();
        int x = plan.x(), z = plan.z();
        int startY = Mth.clamp(plan.nearY(), to.getMinY() + 8, to.getMinY() + to.dimensionType().logicalHeight() - 12);
        for (int pass = 0; pass < 2; pass++) { // first look for a place with enough room to fight, then take any
            for (int radius = 0; radius <= 24; radius += 3) {
                for (int dx = -radius; dx <= radius; dx += 3) {
                    for (int dz = -radius; dz <= radius; dz += 3) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue; // only the edge, the inside was checked before
                        BlockPos ground = findGround(to, x + dx, z + dz, startY, pass == 0);
                        if (ground != null) return new Destination(to, Vec3.atBottomCenterOf(ground));
                    }
                }
            }
        }
        BlockPos feet = new BlockPos(x, startY, z);
        if (to.dimension() == Level.END) {
            feet = new BlockPos(100, 49, 0); // where End portals drop you too
        } else if (!to.dimensionType().hasCeiling()) {
            loadChunk(to, x, z); // on top of the water
            feet = new BlockPos(x, Math.max(startY, to.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z)), z);
        }
        if (!to.getWorldBorder().isWithinBounds(feet)) return null;
        loadChunk(to, feet.getX(), feet.getZ());
        makePlatform(to, feet);
        return new Destination(to, Vec3.atBottomCenterOf(feet));
    }

    /** Keeps a place loaded and awake for the next 15 seconds, even if no player is there. */
    public static void keepLoaded(ServerLevel level, Vec3 pos, int radius) {
        level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(BlockPos.containing(pos)), radius);
    }

    /** The feet position of a safe place to stand in this column, or null. */
    private static BlockPos findGround(ServerLevel level, int x, int z, int nearY, boolean roomy) {
        if (!level.getWorldBorder().isWithinBounds(new BlockPos(x, nearY, z))) return null;
        loadChunk(level, x, z);
        if (!level.dimensionType().hasCeiling()) {
            BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            return canStandAt(level, top) && (!roomy || isRoomy(level, top)) ? top : null;
        }
        // dimensions with a roof (the Nether): look up and down from the start height
        int bottom = level.getMinY() + 5, roof = level.getMinY() + level.dimensionType().logicalHeight() - 8;
        for (int d = 0; d < roof - bottom; d++) {
            for (int y : new int[] {nearY + d, nearY - d}) {
                if (y < bottom || y > roof) continue;
                BlockPos pos = new BlockPos(x, y, z);
                if (canStandAt(level, pos) && (!roomy || isRoomy(level, pos))) return pos;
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

    /** Not in a tiny hole: air above and on at least three sides. */
    private static boolean isRoomy(ServerLevel level, BlockPos feet) {
        for (int up = 2; up <= 5; up++) {
            if (!isFree(level, feet.offset(0, up, 0))) return false;
        }
        int open = 0;
        for (int step = -3; step <= 3; step += 6) {
            if (isFree(level, feet.offset(step, 1, 0))) open++;
            if (isFree(level, feet.offset(0, 1, step))) open++;
        }
        return open >= 3;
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
