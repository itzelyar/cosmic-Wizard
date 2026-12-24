package com.cosmicwizard.story;

import com.cosmicwizard.CosmicWizardMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The empire of the King Wizard: a dimension of its own between the stars (data/cosmicwizard/dimension/king_realm.json).
 * It is empty. His castle (97 x 97 blocks) and the star road are put there by this class the first time they are needed:
 * one piece after the other in the background, or all at once if somebody is faster.
 */
public final class KingRealm {
    private KingRealm() {}

    public static final ResourceKey<Level> KEY = ResourceKey.create(Registries.DIMENSION, CosmicWizardMod.id("king_realm"));

    /** You stand on this height everywhere: on the road, in the courtyard and in the throne hall. */
    public static final int FLOOR = 85;
    /** The star road starts here, 190 blocks in front of the gate. North (-z) is the way to the castle. */
    public static final Vec3 ROAD_START = new Vec3(0.5, FLOOR, 186.5);
    /** The middle of the courtyard, and the place in the sky above it where you fall out of the portal. */
    public static final Vec3 COURT = new Vec3(0.5, FLOOR, -31.5);
    public static final Vec3 SKY = new Vec3(0.5, FLOOR + 38.0, -31.5);
    /** In front of the big door of the throne hall. */
    public static final Vec3 KEEP_DOOR = new Vec3(0.5, FLOOR + 1.0, -49.5);
    public static final Vec3 THRONE = new Vec3(0.5, FLOOR + 4.0, -78.0);
    /** The middle of the arena behind the castle, where the last fight happens, and the place where you arrive. */
    public static final Vec3 ARENA = new Vec3(0.5, FLOOR, -189.5);
    public static final Vec3 ARENA_START = new Vec3(0.5, FLOOR, -159.5);
    public static final double ARENA_SIZE = 44.0;
    /** The inside of the throne hall begins north of this line. */
    public static final double HALL_Z = -54.0;

    /** One structure file, where it goes, how wide it is, and a block that tells us that it is already there. */
    private record Piece(String file, int x, int y, int z, int sizeX, int sizeZ, BlockPos marker) {}

    private static final int BASE = FLOOR - 25;
    private static final Piece[] PIECES = {
            castle("king_castle_00", 0, 0), castle("king_castle_10", 49, 0), castle("king_castle_01", 0, 49), castle("king_castle_11", 49, 49),
            road(0), road(1), road(2), road(3)};

    private static Piece castle(String file, int x, int z) {
        // the marker is in the hollow rock below the floor, where nobody sees it
        return new Piece(file, x - 48, BASE, z - 96, 49, 49, new BlockPos(x - 48 + (x == 0 ? 40 : 8), FLOOR - 3, z - 96 + (z == 0 ? 40 : 8)));
    }

    private static Piece road(int number) {
        return new Piece("star_road", -4, FLOOR - 5, 1 + number * 48, 9, 48, new BlockPos(0, FLOOR - 1, 1 + number * 48 + 4));
    }

    private static MinecraftServer builtFor;   // the server (world) that the next two numbers belong to
    private static int next;                   // the piece that comes next
    private static boolean building;
    private static boolean cleaned;           // the place where a dragon has been in version 2.0.0
    private static int arenaRow;              // the row of the arena that comes next

    public static ServerLevel get(MinecraftServer server) { return server.getLevel(KEY); }

    public static boolean isHere(Level level) { return level.dimension() == KEY; }

    private static void checkServer(MinecraftServer server) {
        if (builtFor == server) return;
        builtFor = server;
        next = 0;
        building = false;
        cleaned = false;
        arenaRow = 0;
    }

    /** Somebody will need the castle soon. */
    public static void startBuilding(MinecraftServer server) {
        checkServer(server);
        building = true;
    }

    /** Every tick: one piece per second, so the game doesn't stop. */
    public static void tick(MinecraftServer server) {
        checkServer(server);
        if (!building || next >= PIECES.length && arenaRow >= ARENA_ROWS || server.getTickCount() % 20 != 0) return;
        ServerLevel level = get(server);
        if (level == null) building = false;
        else if (next < PIECES.length) buildNext(level);
        else for (int i = 0; i < 6; i++) buildArena(level);
    }

    /** Everything has to be there now. */
    public static void finish(ServerLevel level) {
        checkServer(level.getServer());
        while (next < PIECES.length) buildNext(level);
    }

    /** The arena has to be there now. */
    public static void finishArena(ServerLevel level) {
        checkServer(level.getServer());
        while (arenaRow < ARENA_ROWS) buildArena(level);
    }

    public static boolean isInArena(Vec3 place) { return Math.hypot(place.x - ARENA.x, place.z - ARENA.z) < 75.0; }

    // ------------------------------------------------------------------ the arena: a round island behind the castle

    private static final int ARENA_ROWS = 93;
    private static final BlockPos ARENA_MARKER = new BlockPos(0, FLOOR - 3, -190);

    private static void buildArena(ServerLevel level) {
        if (arenaRow >= ARENA_ROWS) return;
        if (arenaRow == 0 && level.getBlockState(ARENA_MARKER).is(Blocks.BEDROCK)) { // it is there since an earlier visit
            arenaRow = ARENA_ROWS;
            return;
        }
        int dz = arenaRow++ - 46;
        for (int dx = -46; dx <= 46; dx++) {
            double r = Math.sqrt(dx * dx + dz * dz);
            if (r > 46.0) continue;
            int x = dx, z = -190 + dz;
            int down = 2 + (int) (13.0 * Math.pow(Math.max(0.0, 1.0 - r / 46.5), 0.6) + Math.sin(x * 0.9) + Math.cos(z * 1.1 + x * 0.3));
            for (int y = 1; y <= down; y++) put(level, x, FLOOR - 1 - y, z, (x * 7 + z * 13 + y * 5 & 7) < 2 ? Blocks.OBSIDIAN : Blocks.BLACKSTONE);
            put(level, x, FLOOR - 1, z, arenaFloor(dx, dz, r));
            if (r > 44.5) { // the wall around it
                put(level, x, FLOOR, z, Blocks.QUARTZ_BLOCK);
                put(level, x, FLOOR + 1, z, Blocks.QUARTZ_BLOCK);
                put(level, x, FLOOR + 2, z, (dx + dz & 3) == 0 ? Blocks.GOLD_BLOCK : Blocks.QUARTZ_BLOCK);
            }
            for (int i = 0; i < 12; i++) { // twelve pillars: hide behind them
                double a = Math.PI * 2.0 * (i + 0.5) / 12.0;
                double px = dx - Math.cos(a) * 36.0, pz = dz - Math.sin(a) * 36.0;
                if (Math.abs(px) > 1.5 || Math.abs(pz) > 1.5) continue;
                boolean middle = Math.abs(px) <= 0.5 && Math.abs(pz) <= 0.5;
                for (int y = 0; y < 11; y++) put(level, x, FLOOR + y, z, y == 0 || y == 9 ? Blocks.GOLD_BLOCK : y == 10 ? (middle ? Blocks.SEA_LANTERN : Blocks.QUARTZ_BLOCK) : Blocks.QUARTZ_PILLAR);
            }
        }
        if (arenaRow == ARENA_ROWS) level.setBlock(ARENA_MARKER, Blocks.BEDROCK.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Dark stone with golden rings and a big star. */
    private static Block arenaFloor(int dx, int dz, double r) {
        if (r > 43.0 && r < 44.5 || Math.abs(r - 30.0) < 0.6 || Math.abs(r - 5.0) < 0.6) return Blocks.GOLD_BLOCK;
        if (r < 1.5) return Blocks.SEA_LANTERN;
        double part = Math.PI / 4.0, a = Math.abs(((Math.atan2(dz, dx) % part) + part * 1.5) % part - part * 0.5); // 0 = in the direction of a point of the star
        double point = 30.0 * (1.0 - a / (part * 0.5) * 0.72);
        if (r > 5.0 && r < 30.0 && Math.abs(r - point) < 0.8 + a * 4.0) return Blocks.GOLD_BLOCK;
        if (r < 30.0 && r < point) return (dx + dz & 1) == 0 ? Blocks.OBSIDIAN : Blocks.AMETHYST_BLOCK;
        return (Math.floorDiv(dx, 3) + Math.floorDiv(dz, 3) & 1) == 0 ? Blocks.BLACKSTONE : Blocks.DEEPSLATE;
    }

    private static void put(ServerLevel level, int x, int y, int z, Block block) {
        level.setBlock(new BlockPos(x, y, z), block.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    /**
     * In version 2.0.0 the game thought that this is The End, and put an ender dragon and its portal of bedrock here.
     * The dragon goes, the portal goes, and the pieces of the castle and the road it has destroyed are built again.
     */
    private static boolean isDragonPlace(ServerLevel level) {
        if (cleaned) return false;
        cleaned = true;
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                for (int y = 1; y < 140; y++) {
                    BlockState state = level.getBlockState(new BlockPos(x, y, z));
                    if (state.is(Blocks.BEDROCK) || state.is(Blocks.END_PORTAL)) return true;
                }
            }
        }
        return false;
    }

    private static void cleanDragonPlace(ServerLevel level) {
        if (!isDragonPlace(level)) return;
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                for (int y = 1; y < 140; y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        for (int i : new int[] {2, 3, 4}) level.setBlock(PIECES[i].marker(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    /** No dragon belongs to this empire. */
    public static void removeDragons(ServerLevel level) {
        for (EnderDragon dragon : level.getEntitiesOfClass(EnderDragon.class, new AABB(ARENA, ROAD_START).inflate(300.0))) dragon.discard();
    }

    private static void buildNext(ServerLevel level) {
        if (next == 0) cleanDragonPlace(level);
        Piece piece = PIECES[next++];
        for (int x = piece.x() >> 4; x <= piece.x() + piece.sizeX() - 1 >> 4; x++) {
            for (int z = piece.z() >> 4; z <= piece.z() + piece.sizeZ() - 1 >> 4; z++) level.getChunk(x, z);
        }
        if (!level.getBlockState(piece.marker()).isAir()) return; // it is there since an earlier visit
        BlockPos at = new BlockPos(piece.x(), piece.y(), piece.z());
        StructureTemplate template = level.getServer().getStructureManager().getOrCreate(CosmicWizardMod.id(piece.file()));
        template.placeInWorld(level, at, at, new StructurePlaceSettings(), level.getRandom(), Block.UPDATE_CLIENTS);
        if (level.getBlockState(piece.marker()).isAir()) level.setBlock(piece.marker(), Blocks.BEDROCK.defaultBlockState(), Block.UPDATE_CLIENTS);
    }
}
