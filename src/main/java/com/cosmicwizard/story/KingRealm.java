package com.cosmicwizard.story;

import com.cosmicwizard.CosmicWizardMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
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

    public static ServerLevel get(MinecraftServer server) { return server.getLevel(KEY); }

    public static boolean isHere(Level level) { return level.dimension() == KEY; }

    private static void checkServer(MinecraftServer server) {
        if (builtFor == server) return;
        builtFor = server;
        next = 0;
        building = false;
    }

    /** Somebody will need the castle soon. */
    public static void startBuilding(MinecraftServer server) {
        checkServer(server);
        building = true;
    }

    /** Every tick: one piece per second, so the game doesn't stop. */
    public static void tick(MinecraftServer server) {
        checkServer(server);
        if (!building || next >= PIECES.length || server.getTickCount() % 20 != 0) return;
        ServerLevel level = get(server);
        if (level == null) building = false;
        else buildNext(level);
    }

    /** Everything has to be there now. */
    public static void finish(ServerLevel level) {
        checkServer(level.getServer());
        while (next < PIECES.length) buildNext(level);
    }

    private static void buildNext(ServerLevel level) {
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
