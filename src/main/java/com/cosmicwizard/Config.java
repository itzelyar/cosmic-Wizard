package com.cosmicwizard;

import net.minecraft.world.BossEvent;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;

/**
 * All the numbers of the mod in one place. Players change them in config/cosmicwizard-common.toml
 * (the game creates that file the first time it starts with the mod). 20 ticks = 1 second.
 */
public final class Config {
    private Config() {}

    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder();

    // ------------------------------------------------------------------ boss
    static { B.comment("The boss in general").push("boss"); }
    public static final ForgeConfigSpec.DoubleValue PHASE1_HEALTH = B
            .comment("Health of the Wizard (phase 1, diamond armor). 2 = one heart")
            .defineInRange("phase1Health", 120.0, 1.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue PHASE2_HEALTH = B
            .comment("Health of The Cosmic Wizard (phase 2)")
            .defineInRange("phase2Health", 250.0, 1.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue START_DISTANCE = B
            .comment("The fight starts when a survival player he can see comes this close (or hits him)")
            .defineInRange("startDistance", 14.0, 2.0, 48.0);
    public static final ForgeConfigSpec.DoubleValue LEASH_DISTANCE = B
            .comment("How far he goes from the middle of the fight. If you run away further than this (and 20 more blocks), he goes home")
            .defineInRange("fightRadius", 40.0, 8.0, 128.0);
    public static final ForgeConfigSpec.IntValue RESET_SECONDS = B
            .comment("If nobody fights him for this long, he heals and goes back to phase 1. 0 = never")
            .defineInRange("resetAfterSeconds", 300, 0, 86400);
    public static final ForgeConfigSpec.BooleanValue SHOW_ARMOR = B
            .comment("He always has the protection of full diamond armor. true = you can also see the armor on him")
            .define("showDiamondArmor", false);
    public static final ForgeConfigSpec.EnumValue<BossEvent.BossBarColor> PHASE1_BAR_COLOR = B
            .comment("Boss bar color in phase 1")
            .defineEnum("phase1BarColor", BossEvent.BossBarColor.YELLOW);
    public static final ForgeConfigSpec.EnumValue<BossEvent.BossBarColor> PHASE2_BAR_COLOR = B
            .comment("Boss bar color in phase 2")
            .defineEnum("phase2BarColor", BossEvent.BossBarColor.BLUE);
    public static final ForgeConfigSpec.DoubleValue SOUND_VOLUME = B
            .comment("Volume of all boss and portal sounds (1.0 = normal, 0.0 = off).",
                    "The sounds themselves can be replaced with a resource pack: assets/cosmicwizard/sounds.json")
            .defineInRange("soundVolume", 1.0, 0.0, 4.0);
    static { B.pop(); }

    // ------------------------------------------------------------------ phase 1
    static { B.comment("Phase 1: the golden shield").push("shield"); }
    public static final ForgeConfigSpec.DoubleValue SHIELD_STRENGTH = B
            .comment("How much damage the shield can take until it breaks. It repairs itself if nobody hits it for 4 seconds")
            .defineInRange("strength", 40.0, 1.0, 10000.0);
    public static final ForgeConfigSpec.IntValue SHIELD_MIN_HITS = B
            .comment("It always takes at least this many hits to break it, even with the strongest weapon")
            .defineInRange("minimumHits", 4, 1, 100);
    public static final ForgeConfigSpec.DoubleValue SHIELD_COOLDOWN = B
            .comment("Seconds until a broken shield comes back. He is stunned for that long (at most 2 seconds)")
            .defineInRange("comeBackSeconds", 1.0, 0.1, 120.0);
    public static final ForgeConfigSpec.DoubleValue STUNNED_DAMAGE = B
            .comment("While the shield is broken your hits do this many times their damage (1.0 = normal)")
            .defineInRange("stunnedDamageFactor", 2.0, 1.0, 100.0);
    static { B.pop(); }

    static { B.comment("Phase 1: ice prison + fireball").push("ice_and_fire"); }
    public static final ForgeConfigSpec.IntValue ICE_WARNING = B
            .comment("Warning time in ticks: the snow ring follows you, then stays put for the last 8 ticks (move!)")
            .defineInRange("iceWarningTicks", 26, 10, 200);
    public static final ForgeConfigSpec.DoubleValue ICE_SECONDS = B
            .comment("How long the ice holds you if nothing breaks it")
            .defineInRange("iceSeconds", 3.0, 0.5, 30.0);
    public static final ForgeConfigSpec.DoubleValue FIREBALL_DAMAGE = B
            .comment("Damage of a direct fireball hit (things next to it take half)")
            .defineInRange("fireballDamage", 15.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue FIREBALL_BURN = B
            .comment("Seconds you burn after a fireball hit")
            .defineInRange("fireballBurnSeconds", 3.0, 0.0, 60.0);
    static { B.pop(); }

    static { B.comment("Both phases: lightning").push("lightning"); }
    public static final ForgeConfigSpec.IntValue LIGHTNING_STRIKES = B
            .comment("Strikes per attack (2 more when he is below half health or in phase 2)")
            .defineInRange("strikes", 5, 1, 50);
    public static final ForgeConfigSpec.IntValue LIGHTNING_WARNING = B
            .comment("Ticks between the spark ring on the ground and the strike")
            .defineInRange("warningTicks", 18, 5, 200);
    public static final ForgeConfigSpec.DoubleValue LIGHTNING_DAMAGE = B
            .comment("Damage per strike")
            .defineInRange("damage", 9.0, 0.0, 1000.0);
    static { B.pop(); }

    static { B.comment("Both phases: he rips blocks out of the ground and slams them into you.",
            "They are only copies, the real blocks stay where they are").push("cosmic_blocks"); }
    public static final ForgeConfigSpec.IntValue SLAM_BLOCKS = B
            .comment("Block slam: how many blocks rise around you")
            .defineInRange("blocksPerSlam", 6, 1, 24);
    public static final ForgeConfigSpec.DoubleValue SLAM_BLOCKS_DAMAGE = B
            .comment("Block slam: damage when they hit you (all together count as one hit)")
            .defineInRange("slamDamage", 14.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.IntValue SLAM_BLOCKS_WARNING = B
            .comment("Block slam: warning time in ticks. The ring on the ground stops following you for the last 8 ticks")
            .defineInRange("slamWarningTicks", 28, 10, 200);
    public static final ForgeConfigSpec.IntValue THROWN_BLOCKS = B
            .comment("Lunge + block throw combo: how many blocks he throws after the lunge")
            .defineInRange("blocksPerThrow", 4, 1, 20);
    public static final ForgeConfigSpec.DoubleValue THROWN_BLOCKS_DAMAGE = B
            .comment("Lunge + block throw combo: damage of each thrown block")
            .defineInRange("throwDamage", 7.0, 0.0, 1000.0);
    static { B.pop(); }

    // ------------------------------------------------------------------ phase 2
    static { B.comment("Phase 2: The Cosmic Wizard").push("cosmic_wizard"); }
    public static final ForgeConfigSpec.DoubleValue FLY_SPEED = B
            .comment("How fast he flies, in blocks per tick (0.9 = 18 blocks per second)")
            .defineInRange("flySpeed", 0.9, 0.1, 3.0);

    public static final ForgeConfigSpec.DoubleValue PUNCH_DAMAGE = B
            .comment("Damage of the portal punch (block it with a shield and no portal opens)")
            .defineInRange("punchDamage", 10.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue PUNCH_COOLDOWN = B
            .comment("Seconds between two portal punches")
            .defineInRange("punchCooldownSeconds", 16.0, 1.0, 600.0);
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> PUNCH_DESTINATIONS = B
            .comment("Where a portal punch can send you. One is picked at random; write one twice to make it more likely.",
                    "\"same\" = far away in the same dimension, or any dimension id.",
                    "If the fight is already in another dimension, the next punch always sends you back")
            .defineListAllowEmpty("punchDestinations",
                    List.of("same", "same", "minecraft:the_nether", "minecraft:the_end"), Config::isDestination);
    public static final ForgeConfigSpec.IntValue PUNCH_MIN_DISTANCE = B
            .comment("\"same\": you land at least this many blocks away from his mansion")
            .defineInRange("minimumDistance", 400, 4, 100000);
    public static final ForgeConfigSpec.IntValue PUNCH_MAX_DISTANCE = B
            .comment("\"same\": you land at most this many blocks away from his mansion")
            .defineInRange("maximumDistance", 900, 5, 100000);
    public static final ForgeConfigSpec.BooleanValue FOLLOW_PLAYER = B
            .comment("true = the portal closes behind you and he comes after you through a star of his own.",
                    "false = he stays where he is and a way back opens next to you")
            .define("followsYou", true);
    public static final ForgeConfigSpec.IntValue HOME_PORTAL_SECONDS = B
            .comment("When he goes home or dies far away from his mansion, he leaves a star that leads back to it, so you never get stuck.",
                    "It closes when you use it, or after this many seconds. 0 = it never closes until you use it")
            .defineInRange("wayHomeSeconds", 600, 0, 86400);

    public static final ForgeConfigSpec.DoubleValue WALL_SLAM_DAMAGE = B
            .comment("Telekinetic wall slam: damage when you hit the wall (exactly this much on every difficulty, armor still helps)")
            .defineInRange("wallSlamDamage", 50.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue WALL_SLAM_COOLDOWN = B
            .comment("Seconds between two wall slams")
            .defineInRange("wallSlamCooldownSeconds", 18.0, 1.0, 600.0);
    public static final ForgeConfigSpec.IntValue WALL_SLAM_WARNING = B
            .comment("Ticks until the magic beam has you. Hide behind something or get 14 blocks away and it breaks")
            .defineInRange("wallSlamWarningTicks", 26, 5, 200);
    public static final ForgeConfigSpec.DoubleValue WALL_SLAM_ESCAPE = B
            .comment("Hit him for this much damage while the beam charges or while he holds you, and he lets go")
            .defineInRange("wallSlamEscapeDamage", 6.0, 0.1, 10000.0);

    public static final ForgeConfigSpec.DoubleValue LUNGE_DAMAGE = B
            .comment("Damage of the lunge")
            .defineInRange("lungeDamage", 8.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue LUNGE_KNOCKBACK = B
            .comment("How hard the lunge knocks you away (2.4 = about 20 blocks)")
            .defineInRange("lungeKnockback", 2.4, 0.0, 10.0);
    public static final ForgeConfigSpec.DoubleValue COMBO_CHANCE = B
            .comment("How often he throws blocks right after a lunge (0.0 = never, 1.0 = always)")
            .defineInRange("lungeComboChance", 0.5, 0.0, 1.0);

    public static final ForgeConfigSpec.IntValue BARRAGE_STARS = B
            .comment("Stars shot by the star barrage")
            .defineInRange("barrageStars", 7, 1, 40);
    public static final ForgeConfigSpec.DoubleValue STAR_DAMAGE = B
            .comment("Damage of each star (exactly this much on every difficulty, armor still helps)")
            .defineInRange("damagePerStar", 10.0, 0.0, 1000.0);
    static { B.pop(); }

    // ------------------------------------------------------------------ the item
    static { B.comment("The Star Portal Core (the item he drops)").push("star_portal_core"); }
    public static final ForgeConfigSpec.DoubleValue CORE_COOLDOWN = B
            .comment("Seconds between two portals")
            .defineInRange("cooldownSeconds", 10.0, 0.0, 3600.0);
    public static final ForgeConfigSpec.IntValue CORE_DURABILITY_COST = B
            .comment("Durability used per portal (the core has 100). 0 = it never wears out")
            .defineInRange("durabilityPerPortal", 1, 0, 100);
    public static final ForgeConfigSpec.IntValue CORE_PORTAL_SECONDS = B
            .comment("How long a portal (and its way back) stays open")
            .defineInRange("portalSeconds", 30, 3, 3600);
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> CORE_BLOCKED_DIMENSIONS = B
            .comment("Dimensions the core can't reach, for example [\"minecraft:the_end\"]. Empty = every dimension works")
            .defineListAllowEmpty("blockedDimensions", List.of(), o -> o instanceof String);
    static { B.pop(); }

    public static final ForgeConfigSpec SPEC = B.build();

    private static boolean isDestination(Object o) {
        return o instanceof String s && !s.isBlank();
    }

    public static int ticks(ForgeConfigSpec.DoubleValue seconds) {
        return Math.max(1, (int) Math.round(seconds.get() * 20.0));
    }
}
