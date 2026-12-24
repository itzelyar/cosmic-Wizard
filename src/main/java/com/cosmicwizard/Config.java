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
    public static final ForgeConfigSpec.DoubleValue LAST_STAND_HEALTH = B
            .comment("When The Cosmic Wizard has only this much health left (10 = 5 hearts), he pulls everybody into his mansion",
                    "for the end of the fight. He can't die before that, no matter how hard you hit. 0 = off")
            .defineInRange("lastStandHealth", 10.0, 0.0, 1000.0);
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

    // ------------------------------------------------------------------ both phases
    static { B.comment("The golden shield (both phases)").push("shield"); }
    public static final ForgeConfigSpec.DoubleValue SHIELD_STRENGTH = B
            .comment("How much damage the shield can take until it breaks. It repairs itself if nobody hits it for 4 seconds")
            .defineInRange("strength", 40.0, 1.0, 10000.0);
    public static final ForgeConfigSpec.IntValue SHIELD_MIN_HITS = B
            .comment("It always takes at least this many hits to break it, even with the strongest weapon")
            .defineInRange("minimumHits", 4, 1, 100);
    public static final ForgeConfigSpec.DoubleValue SHIELD_COOLDOWN = B
            .comment("Seconds until a broken shield comes back. He is stunned for that long (at most 2 seconds)")
            .defineInRange("brokenForSeconds", 2.0, 0.1, 120.0);
    public static final ForgeConfigSpec.DoubleValue STUNNED_DAMAGE = B
            .comment("While the shield is broken your hits do this many times their damage (1.0 = normal)")
            .defineInRange("stunnedDamageFactor", 2.0, 1.0, 100.0);
    public static final ForgeConfigSpec.BooleanValue SHIELD_IN_PHASE_2 = B
            .comment("true = The Cosmic Wizard uses the shield too. He has to lower it while he attacks with his hands")
            .define("alsoInPhase2", true);
    static { B.pop(); }

    static { B.comment("Both phases: fireballs and the ice prison").push("ice_and_fire"); }
    public static final ForgeConfigSpec.DoubleValue ONLY_FIRE_CHANCE = B
            .comment("How often he only throws fireballs, without the ice prison (0.8 = 80%)")
            .defineInRange("onlyFireballsChance", 0.8, 0.0, 1.0);
    public static final ForgeConfigSpec.IntValue FIREBALLS = B
            .comment("How many fireballs he throws in one attack (the Wizard, The Cosmic Wizard and The Cosmic Soul Wizard)")
            .defineInRange("fireballsPerAttack", 1, 1, 20);
    public static final ForgeConfigSpec.DoubleValue FIREBALL_DAMAGE = B
            .comment("Damage of a direct fireball hit (exactly this much on every difficulty, armor still helps). Things next to it take half")
            .defineInRange("fireballHitDamage", 40.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue FIREBALL_BURN = B
            .comment("Seconds you burn after a fireball hit")
            .defineInRange("fireballBurnSeconds", 3.0, 0.0, 60.0);
    public static final ForgeConfigSpec.IntValue ICE_WARNING = B
            .comment("Warning time in ticks: the snow ring follows you, then stays put for the last 8 ticks (move!)")
            .defineInRange("iceWarningTicks", 26, 10, 200);
    public static final ForgeConfigSpec.DoubleValue ICE_SECONDS = B
            .comment("How long the ice holds you if nothing breaks it")
            .defineInRange("iceSeconds", 3.0, 0.5, 30.0);
    static { B.pop(); }

    static { B.comment("Phase 2: telekinesis. He lifts you up with magic and slams you everywhere").push("telekinesis"); }
    public static final ForgeConfigSpec.DoubleValue GRAB_COOLDOWN = B
            .comment("Seconds between two of these attacks")
            .defineInRange("cooldownSeconds", 7.0, 0.0, 600.0);
    public static final ForgeConfigSpec.IntValue GRAB_WARNING = B
            .comment("Ticks until the magic beam has you. Hide behind something or get 16 blocks away and it breaks")
            .defineInRange("warningTicks", 22, 5, 200);
    public static final ForgeConfigSpec.IntValue GRAB_SLAMS = B
            .comment("How many times he slams you: into walls, the ground and the ceiling")
            .defineInRange("slams", 3, 1, 20);
    public static final ForgeConfigSpec.DoubleValue GRAB_DAMAGE = B
            .comment("Damage of every slam except the last one (exactly this much on every difficulty, armor still helps)")
            .defineInRange("slamDamage", 15.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue GRAB_LAST_DAMAGE = B
            .comment("Damage of the last and hardest slam")
            .defineInRange("lastSlamDamage", 50.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue GRAB_ESCAPE = B
            .comment("Hit him for this much damage while the beam charges or while he holds you, and he lets go")
            .defineInRange("escapeDamage", 6.0, 0.1, 10000.0);
    static { B.pop(); }

    static { B.comment("Both phases: the lunge. He rams you and knocks you far away").push("lunge"); }
    public static final ForgeConfigSpec.DoubleValue LUNGE_DAMAGE = B
            .comment("Damage of every lunge")
            .defineInRange("damage", 8.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue LUNGE_KNOCKBACK = B
            .comment("How hard the lunge knocks you away (2.4 = about 20 blocks)")
            .defineInRange("knockback", 2.4, 0.0, 10.0);
    public static final ForgeConfigSpec.IntValue LUNGES = B
            .comment("He lunges 1 to this many times in a row (one less in phase 1)")
            .defineInRange("mostInARow", 3, 1, 20);
    public static final ForgeConfigSpec.DoubleValue COMBO_CHANCE = B
            .comment("Phase 2: how often he throws blocks right after the last lunge (0.0 = never, 1.0 = always)")
            .defineInRange("blockThrowChance", 0.5, 0.0, 1.0);
    static { B.pop(); }

    static { B.comment("Phase 2: he rips blocks out of the ground, from 1x1x1 up to 3x3x3.",
            "They are only copies, the real blocks stay where they are").push("cosmic_blocks"); }
    public static final ForgeConfigSpec.IntValue BIGGEST_BLOCK = B
            .comment("The biggest piece he can lift: 1 = 1x1x1, 2 = 2x2x2, 3 = 3x3x3. The size is random")
            .defineInRange("biggestPiece", 3, 1, 3);
    public static final ForgeConfigSpec.IntValue SLAM_BLOCKS = B
            .comment("Block slam: how many pieces rise around you")
            .defineInRange("piecesPerSlam", 5, 1, 24);
    public static final ForgeConfigSpec.DoubleValue SLAM_BLOCKS_DAMAGE = B
            .comment("Block slam: damage when they hit you (they all hit in the same moment, so together they count as one hit)")
            .defineInRange("slamHitDamage", 40.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.IntValue SLAM_BLOCKS_WARNING = B
            .comment("Block slam: warning time in ticks. The ring on the ground stops following you for the last 8 ticks")
            .defineInRange("slamWarningTicks", 28, 10, 200);
    public static final ForgeConfigSpec.IntValue THROWN_BLOCKS = B
            .comment("After a lunge: how many pieces he throws at you")
            .defineInRange("piecesPerThrow", 4, 1, 20);
    public static final ForgeConfigSpec.DoubleValue THROWN_BLOCKS_DAMAGE = B
            .comment("After a lunge: damage of each thrown piece")
            .defineInRange("throwHitDamage", 40.0, 0.0, 1000.0);
    static { B.pop(); }

    static { B.comment("Both phases: lightning").push("lightning"); }
    public static final ForgeConfigSpec.IntValue LIGHTNING_STRIKES = B
            .comment("Strikes per attack (2 more when he is below half health or in phase 2)")
            .defineInRange("strikes", 5, 1, 50);
    public static final ForgeConfigSpec.IntValue LIGHTNING_WARNING = B
            .comment("Ticks between the golden ring on the ground and the strike")
            .defineInRange("warningTicks", 18, 5, 200);
    public static final ForgeConfigSpec.DoubleValue LIGHTNING_DAMAGE = B
            .comment("Damage per strike")
            .defineInRange("damage", 9.0, 0.0, 1000.0);
    static { B.pop(); }

    // ------------------------------------------------------------------ phase 2
    static { B.comment("Phase 2: he hits you with his bare hands, again and again").push("hand_combo"); }
    public static final ForgeConfigSpec.ConfigValue<List<? extends Double>> FIST_DAMAGE = B
            .comment("Damage of the 1st, 2nd, 3rd... hit (exactly this much on every difficulty, armor still helps).",
                    "If the combo goes on longer than this list, the last number is used again and again")
            .defineListAllowEmpty("damage", List.of(50.0, 40.0, 30.0, 20.0, 10.0, 20.0), Config::isPositive);
    public static final ForgeConfigSpec.ConfigValue<List<? extends Double>> FIST_CHANCES = B
            .comment("How likely it is that he hits you again after the 1st, 2nd, 3rd... hit (0.4 = 40%).",
                    "If the combo goes on longer than this list, the last number is used again and again")
            .defineListAllowEmpty("chances", List.of(0.4, 0.6, 0.8, 0.9, 0.8), Config::isPositive);
    public static final ForgeConfigSpec.IntValue FIST_MOST_HITS = B
            .comment("The combo is over after this many hits, even if he is lucky")
            .defineInRange("mostHits", 12, 1, 100);
    static { B.pop(); }

    static { B.comment("Phase 2: he takes your weapon out of your hand, stabs you with it and throws it away.",
            "Your weapon is never lost: it lands on solid ground, glows, never disappears, and the chat tells you where it is.",
            "Which items he can take is a tag: data/cosmicwizard/tags/item/can_be_stolen.json").push("weapon_steal"); }
    public static final ForgeConfigSpec.BooleanValue STEAL_ENABLED = B
            .comment("false = he never takes your weapon")
            .define("enabled", true);
    public static final ForgeConfigSpec.DoubleValue STEAL_COOLDOWN = B
            .comment("Seconds until he does it again")
            .defineInRange("cooldownSeconds", 25.0, 1.0, 3600.0);
    public static final ForgeConfigSpec.IntValue STABS = B
            .comment("How many times he stabs you")
            .defineInRange("stabs", 3, 1, 20);
    public static final ForgeConfigSpec.DoubleValue STAB_DAMAGE = B
            .comment("Damage of each stab (exactly this much on every difficulty, armor still helps)")
            .defineInRange("damagePerStab", 20.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.IntValue STEAL_MIN_THROW = B
            .comment("Your weapon lands at least this many blocks away from him")
            .defineInRange("throwAtLeast", 20, 1, 100);
    public static final ForgeConfigSpec.IntValue STEAL_MAX_THROW = B
            .comment("Your weapon lands at most this many blocks away from him")
            .defineInRange("throwAtMost", 50, 1, 100);
    static { B.pop(); }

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
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> DESTINATIONS = B
            .comment("Where a portal punch can send you. One is picked at random; write one twice to make it more likely.",
                    "\"same\" = far away in the dimension of his mansion, or any dimension id")
            .defineListAllowEmpty("portalDestinations",
                    List.of("same", "minecraft:the_nether", "minecraft:the_end"), Config::isDestination);
    public static final ForgeConfigSpec.IntValue PUNCH_MIN_DISTANCE = B
            .comment("\"same\": you land at least this many blocks away from his mansion")
            .defineInRange("minimumDistance", 400, 4, 100000);
    public static final ForgeConfigSpec.IntValue PUNCH_MAX_DISTANCE = B
            .comment("\"same\": you land at most this many blocks away from his mansion")
            .defineInRange("maximumDistance", 900, 5, 100000);
    public static final ForgeConfigSpec.IntValue MINIMUM_AIR = B
            .comment("A portal only takes you to places with at least this many blocks of air around you and him, so you never fight in a tiny hole.",
                    "If there is no such place, he makes one")
            .defineInRange("minimumAir", 200, 2, 1000);
    public static final ForgeConfigSpec.BooleanValue FOLLOW_PLAYER = B
            .comment("true = the portal closes behind you and he comes after you through a star of his own.",
                    "false = he stays where he is and a way back opens next to you")
            .define("followsYou", true);
    public static final ForgeConfigSpec.IntValue HOME_PORTAL_SECONDS = B
            .comment("When he goes home or dies far away from his mansion, he leaves a star that leads back to it, so you never get stuck.",
                    "It closes when you use it, or after this many seconds. 0 = it never closes until you use it")
            .defineInRange("wayHomeSeconds", 600, 0, 86400);
    public static final ForgeConfigSpec.IntValue BARRAGE_STARS = B
            .comment("Stars shot by the star barrage")
            .defineInRange("barrageStars", 7, 1, 40);
    public static final ForgeConfigSpec.DoubleValue STAR_DAMAGE = B
            .comment("Damage of each star (exactly this much on every difficulty, armor still helps)")
            .defineInRange("damagePerStar", 10.0, 0.0, 1000.0);
    static { B.pop(); }

    // ------------------------------------------------------------------ after his death
    static { B.comment("The finale: when he dies, his energy wakes up the statues of his mansion").push("finale"); }
    public static final ForgeConfigSpec.BooleanValue FINALE_ENABLED = B
            .comment("false = the fight is over when he dies")
            .define("enabled", true);
    public static final ForgeConfigSpec.IntValue STATUE_WIZARDS = B
            .comment("If there are no Wizard statues around (an old mansion, or he was summoned somewhere else), this many rise out of the ground")
            .defineInRange("wizards", 6, 0, 30);
    public static final ForgeConfigSpec.DoubleValue STATUE_HEALTH = B
            .comment("Health of each stone Wizard")
            .defineInRange("wizardHealth", 40.0, 1.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue STATUE_DAMAGE = B
            .comment("Damage of their golden bolts (exactly this much on every difficulty, armor still helps)")
            .defineInRange("wizardDamage", 10.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.BooleanValue SENTINEL_ENABLED = B
            .comment("true = the big statue, the Sentinel, wakes up too")
            .define("sentinel", true);
    public static final ForgeConfigSpec.DoubleValue SENTINEL_DELAY = B
            .comment("The Sentinel wakes up this many seconds after the energy has reached it")
            .defineInRange("sentinelWakesUpAfterSeconds", 10.0, 1.0, 600.0);
    public static final ForgeConfigSpec.DoubleValue SENTINEL_HEALTH = B
            .comment("Health of the Sentinel")
            .defineInRange("sentinelHealth", 200.0, 1.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue SHOCKWAVE_DAMAGE = B
            .comment("Damage of the Sentinel's shockwave (exactly this much on every difficulty). Jump over it! Only players can get hurt by it")
            .defineInRange("shockwaveDamage", 40.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue SHOCKWAVE_RADIUS = B
            .comment("How far the shockwave goes, in blocks")
            .defineInRange("shockwaveRadius", 14.0, 2.0, 40.0);
    public static final ForgeConfigSpec.DoubleValue SENTINEL_FIST_DAMAGE = B
            .comment("Damage when the Sentinel slams its fist right on you (exactly this much on every difficulty)")
            .defineInRange("sentinelFistDamage", 80.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.EnumValue<BossEvent.BossBarColor> SENTINEL_BAR_COLOR = B
            .comment("Boss bar color of the Sentinel")
            .defineEnum("sentinelBarColor", BossEvent.BossBarColor.YELLOW);
    static { B.pop(); }

    // ------------------------------------------------------------------ the last fight
    static { B.comment("The Cosmic Soul Wizard: when all statues are dead, their cosmic dust comes together in the middle of the mansion",
            "and he is back. He can do everything The Cosmic Wizard can do (all the settings above count for him too), and more").push("soul_wizard"); }
    public static final ForgeConfigSpec.BooleanValue SOUL_ENABLED = B
            .comment("false = the fight is over when all statues are dead")
            .define("enabled", true);
    public static final ForgeConfigSpec.DoubleValue SOUL_HEALTH = B
            .comment("Health of The Cosmic Soul Wizard")
            .defineInRange("health", 300.0, 1.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue SOUL_PAUSE = B
            .comment("How long he waits between two attacks. 1.0 = like The Cosmic Wizard, 0.6 = 40% less, 0.0 = no pause at all")
            .defineInRange("pauseFactor", 0.6, 0.0, 3.0);
    public static final ForgeConfigSpec.EnumValue<BossEvent.BossBarColor> SOUL_BAR_COLOR = B
            .comment("Boss bar color of The Cosmic Soul Wizard")
            .defineEnum("barColor", BossEvent.BossBarColor.RED);
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> WAVE_SIZES = B
            .comment("How many stone Wizards he calls the 1st, 2nd, 3rd... time.",
                    "The last ones cost him all the energy he has left: after them he dies. Empty = he never calls any and dies like a normal boss")
            .defineListAllowEmpty("stoneWizards", List.of(4, 8, 16, 32), Config::isPositive);
    public static final ForgeConfigSpec.ConfigValue<List<? extends Integer>> WAVE_DAMAGE = B
            .comment("How much of his health he must have lost (in percent) until he calls them the 1st, 2nd, 3rd... time.",
                    "He can't lose more than that before he has called them, no matter how hard you hit")
            .defineListAllowEmpty("atDamagePercent", List.of(0, 50, 75, 95), Config::isPositive);
    public static final ForgeConfigSpec.DoubleValue CALLED_WIZARD_HEALTH = B
            .comment("Health of each stone Wizard he calls (the statues of the mansion have more, see wizardHealth above)")
            .defineInRange("stoneWizardHealth", 20.0, 1.0, 1000.0);
    public static final ForgeConfigSpec.BooleanValue GROUND_SENTINEL_ENABLED = B
            .comment("true = he builds Sentinels out of the blocks in the ground. They are weaker than the real one and have no boss bar")
            .define("buildsSentinels", true);
    public static final ForgeConfigSpec.DoubleValue GROUND_SENTINEL_COOLDOWN = B
            .comment("Seconds until he can build the next one. He never has more than one at a time")
            .defineInRange("sentinelCooldownSeconds", 35.0, 1.0, 3600.0);
    public static final ForgeConfigSpec.DoubleValue GROUND_SENTINEL_HEALTH = B
            .comment("Health of a Sentinel made of blocks (the real one has 200)")
            .defineInRange("sentinelHealth", 80.0, 1.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue GROUND_SENTINEL_FIST = B
            .comment("Damage when it slams its fist right on you (the real one: 80)")
            .defineInRange("sentinelFistDamage", 40.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue GROUND_SENTINEL_WAVE = B
            .comment("Damage of its shockwave (the real one: 40). Jump over it!")
            .defineInRange("sentinelShockwaveDamage", 20.0, 0.0, 1000.0);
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

    // ------------------------------------------------------------------ cosmic staff
    static { B.comment("The Cosmic Staff: crafted with the cosmic dust of the Cosmic Soul Wizard").push("cosmic_staff"); }
    public static final ForgeConfigSpec.DoubleValue STAFF_ICE_DAMAGE = B
            .comment("Ice: damage when it freezes somebody")
            .defineInRange("iceDamage", 6.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_ICE_SECONDS = B
            .comment("How long your enemies are frozen")
            .defineInRange("iceSeconds", 5.0, 0.5, 60.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_ICE_RADIUS = B
            .comment("It freezes every enemy this close to the place you look at (blocks)")
            .defineInRange("iceRadius", 3.0, 0.5, 16.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_ICE_COOLDOWN = B
            .comment("Seconds until you can use it again")
            .defineInRange("iceCooldownSeconds", 6.0, 0.0, 3600.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_FIREBALL_DAMAGE = B
            .comment("Super fireball: damage of a direct hit. Everybody else in the explosion gets half")
            .defineInRange("fireballDamage", 40.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.BooleanValue STAFF_FIREBALL_FIRE = B
            .comment("The super fireball sets the ground around its explosion on fire")
            .define("fireballMakesFire", true);
    public static final ForgeConfigSpec.DoubleValue STAFF_FIREBALL_RADIUS = B
            .comment("How big the explosion is (it never breaks blocks)")
            .defineInRange("fireballRadius", 4.5, 0.5, 16.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_FIREBALL_COOLDOWN = B
            .comment("Seconds until you can shoot again")
            .defineInRange("fireballCooldownSeconds", 2.0, 0.0, 3600.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_SHIELD_STRENGTH = B
            .comment("Golden shield: so much damage it blocks until it breaks. If nothing hits it for 4 seconds, it repairs itself")
            .defineInRange("shieldStrength", 100.0, 1.0, 100000.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_SHIELD_COOLDOWN = B
            .comment("Seconds until you can use it again after it broke, disappeared, or you put it away")
            .defineInRange("shieldCooldownSeconds", 5.0, 0.0, 3600.0);
    public static final ForgeConfigSpec.IntValue STAFF_LIGHTNING_BOLTS = B
            .comment("Lightning: bolts in a row")
            .defineInRange("boltsInARow", 6, 1, 100);
    public static final ForgeConfigSpec.DoubleValue STAFF_LIGHTNING_DAMAGE = B
            .comment("Damage per bolt")
            .defineInRange("lightningDamage", 10.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_LIGHTNING_COOLDOWN = B
            .comment("Seconds until you can use it again")
            .defineInRange("lightningCooldownSeconds", 8.0, 0.0, 3600.0);
    public static final ForgeConfigSpec.IntValue STAFF_WIZARDS = B
            .comment("How many stone Wizards you call with a new staff")
            .defineInRange("stoneWizards", 8, 1, 64);
    public static final ForgeConfigSpec.IntValue STAFF_WIZARDS_PER_DUST = B
            .comment("Every Cosmic Dust you put into the staff in an anvil calls so many more")
            .defineInRange("moreWizardsPerDust", 1, 0, 64);
    public static final ForgeConfigSpec.IntValue STAFF_MOST_WIZARDS = B
            .comment("A staff never calls more than this. Very many of them can make the game slow")
            .defineInRange("maximumStoneWizards", 64, 1, 200);
    public static final ForgeConfigSpec.DoubleValue STAFF_LUNGE_DAMAGE = B
            .comment("Lunge: damage for every enemy you ram")
            .defineInRange("lungeDamage", 15.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_LUNGE_BLOCKS = B
            .comment("Lunge: how far you fly (blocks)")
            .defineInRange("lungeBlocks", 50.0, 1.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_LUNGE_SPEED = B
            .comment("How fast you fly (blocks per tick)")
            .defineInRange("lungeBlocksPerTick", 3.0, 0.5, 5.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_LUNGE_COOLDOWN = B
            .comment("Seconds until you can lunge again")
            .defineInRange("lungeCooldownSeconds", 3.0, 0.0, 3600.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_WIZARD_SECONDS = B
            .comment("After this many seconds they disappear. You can't call new ones before all of them are dead or gone")
            .defineInRange("stoneWizardSeconds", 32.0, 1.0, 3600.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_WIZARD_HEALTH = B
            .comment("Health of each one")
            .defineInRange("stoneWizardHealth", 40.0, 1.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_WIZARD_DAMAGE = B
            .comment("Damage of their golden bolts")
            .defineInRange("stoneWizardDamage", 10.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_SHIELD_SECONDS = B
            .comment("Golden shield: it disappears after this many seconds")
            .defineInRange("shieldSeconds", 5.0, 0.5, 3600.0);
    public static final ForgeConfigSpec.IntValue STAFF_SHIELD_HITS = B
            .comment("It takes at least so many hits to break it. shieldStrength divided by this is the most that one hit can take")
            .defineInRange("shieldHits", 4, 1, 1000);
    public static final ForgeConfigSpec.DoubleValue STAFF_HOLD_SECONDS = B
            .comment("Pick up: how long you can hold somebody or a block, then the magic ends")
            .defineInRange("pickUpSeconds", 5.0, 0.5, 600.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_KEEP_CHANCE = B
            .comment("How often you still hold it after a slam, in percent. Then the time starts again")
            .defineInRange("keepAfterSlamPercent", 10.0, 0.0, 100.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_SLAM_DAMAGE = B
            .comment("Damage every time you slam somebody into something. Enemies next to it get half")
            .defineInRange("slamDamage", 15.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_BLOCK_DAMAGE = B
            .comment("Damage of a block you slam into somebody")
            .defineInRange("blockSlamDamage", 40.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_PICK_UP_COOLDOWN = B
            .comment("Seconds until you can pick up the next one, after you let go")
            .defineInRange("pickUpCooldownSeconds", 4.0, 0.0, 3600.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_STAR_DAMAGE = B
            .comment("Star shower: damage of each star")
            .defineInRange("starDamage", 10.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.IntValue STAFF_STARS = B
            .comment("How many stars you shoot")
            .defineInRange("stars", 3, 1, 40);
    public static final ForgeConfigSpec.DoubleValue STAFF_STARS_COOLDOWN = B
            .comment("Seconds until you can use it again")
            .defineInRange("starCooldownSeconds", 4.0, 0.0, 3600.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_STEP_RANGE = B
            .comment("Star step (you unlock it with a Star Portal Core in an anvil): how far away your enemy can be, in blocks")
            .defineInRange("stepRange", 30.0, 2.0, 100.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_STEP_SECONDS = B
            .comment("For this many seconds after it your hits on him do more damage")
            .defineInRange("stepBonusSeconds", 2.0, 0.0, 60.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_STEP_FACTOR = B
            .comment("This many times the normal damage")
            .defineInRange("stepDamageFactor", 2.0, 1.0, 100.0);
    public static final ForgeConfigSpec.DoubleValue STAFF_STEP_COOLDOWN = B
            .comment("Seconds until you can use it again")
            .defineInRange("stepCooldownSeconds", 8.0, 0.0, 3600.0);
    public static final ForgeConfigSpec.IntValue STAFF_MOST_DUST = B
            .comment("So much Cosmic Dust fits into a staff (in an anvil)")
            .defineInRange("maximumDust", 4, 0, 1000);
    public static final ForgeConfigSpec.DoubleValue DUST_ICE_SECONDS = B
            .comment("What every Cosmic Dust adds: seconds in the ice")
            .defineInRange("moreIceSecondsPerDust", 1.0, 0.0, 60.0);
    public static final ForgeConfigSpec.DoubleValue DUST_FIREBALL_DAMAGE = B
            .comment("Damage of the super fireball")
            .defineInRange("moreFireballDamagePerDust", 1.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue DUST_SHIELD_SECONDS = B
            .comment("Seconds until the shield disappears")
            .defineInRange("moreShieldSecondsPerDust", 1.0, 0.0, 3600.0);
    public static final ForgeConfigSpec.IntValue DUST_LIGHTNING_BOLTS = B
            .comment("Lightning bolts")
            .defineInRange("moreBoltsPerDust", 1, 0, 100);
    public static final ForgeConfigSpec.DoubleValue DUST_LUNGE_PERCENT = B
            .comment("How much further you fly with the lunge, in percent")
            .defineInRange("moreLungePercentPerDust", 25.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue DUST_KEEP_CHANCE = B
            .comment("Percent more to still hold it after a slam")
            .defineInRange("moreKeepPercentPerDust", 5.0, 0.0, 100.0);
    public static final ForgeConfigSpec.IntValue DUST_STARS = B
            .comment("Stars of the star shower")
            .defineInRange("moreStarsPerDust", 1, 0, 40);
    static { B.pop(); }

    static { B.comment("The story: the King Wizard and the Dark Lord").push("story"); }
    public static final ForgeConfigSpec.IntValue KING_WIZARDS = B
            .comment("So many more Wizards (whole fights, until The Cosmic Soul Wizard and all of his stone Wizards are dead) the King Wizard wants before he fights you")
            .defineInRange("wizardsForTheKing", 4, 1, 100);
    public static final ForgeConfigSpec.DoubleValue BARTER_CHANCE = B
            .comment("How often piglins give you the Compass of the Dark Lord for a gold ingot (0.1 = every tenth time)")
            .defineInRange("piglinCompassChance", 0.1, 0.0, 1.0);
    public static final ForgeConfigSpec.DoubleValue LORD_HEALTH = B
            .comment("Health of the Dark Lord (The Cosmic Soul Wizard has 300). He gives up when only a fifth is left")
            .defineInRange("lordHealth", 800.0, 10.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue LORD_SWORD_DAMAGE = B
            .comment("Damage of his sword when he hits you with it")
            .defineInRange("lordSwordDamage", 25.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue LORD_FIRE_DAMAGE = B
            .comment("Damage of his fire arm: the punch, and everything that burns")
            .defineInRange("lordFireDamage", 20.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue LORD_STAB_DAMAGE = B
            .comment("He holds you with his fire hand and stabs you with his sword")
            .defineInRange("lordStabDamage", 40.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue LORD_HELLFIRE_DAMAGE = B
            .comment("His strongest attack, only when he has lost more than half of his health. Hide behind a wall!")
            .defineInRange("lordHellfireDamage", 60.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue LORD_ESCAPE = B
            .comment("When he holds you, he lets go after you have done this much damage to him")
            .defineInRange("lordEscapeDamage", 45.0, 0.1, 10000.0);
    public static final ForgeConfigSpec.DoubleValue LORD_SHIELD_SECONDS = B
            .comment("How long his fire shield stays. Nothing can hurt him as long as it is there")
            .defineInRange("lordShieldSeconds", 4.0, 0.5, 60.0);
    public static final ForgeConfigSpec.DoubleValue LORD_PAUSE = B
            .comment("How long he waits between two attacks. 1.0 = like in version 2.0.0, 0.5 = half of it")
            .defineInRange("lordPauseFactor", 0.5, 0.0, 5.0);
    public static final ForgeConfigSpec.DoubleValue LORD_FRIEND_FACTOR = B
            .comment("When he fights for you against the King Wizard, his attacks do this many times their normal damage")
            .defineInRange("lordDamageAsFriend", 0.3, 0.0, 100.0);
    public static final ForgeConfigSpec.IntValue LORD_SOLDIERS = B
            .comment("So many soldiers stand in his castle. In the fight he calls so many more, three times. 0 = he has no army")
            .defineInRange("lordSoldiers", 6, 0, 40);
    public static final ForgeConfigSpec.DoubleValue SOLDIER_HEALTH = B
            .comment("Health of each soldier")
            .defineInRange("soldierHealth", 40.0, 1.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue SOLDIER_DAMAGE = B
            .comment("Damage of their swords")
            .defineInRange("soldierDamage", 10.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.BooleanValue KING_BREAKS_ARMOR = B
            .comment("true = when the King Wizard shows you his power, he really breaks your armor and pops all of your totems. It is gone after that!")
            .define("kingBreaksArmorAndTotems", true);
    public static final ForgeConfigSpec.IntValue REALM_TIME = B
            .comment("Seconds you have after your last fight for the King, until he pulls you into his castle (time to pick up your things)")
            .defineInRange("secondsUntilTheKingPullsYou", 8, 0, 600);
    static { B.pop(); }

    static { B.comment("The last fight, in the arena of the King Wizard").push("final_fight"); }
    public static final ForgeConfigSpec.DoubleValue KING_HEALTH = B
            .comment("Health of the King Wizard")
            .defineInRange("kingHealth", 700.0, 1.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue SENTINEL_KING_HEALTH = B
            .comment("Health of the Sentinel King (a normal Sentinel has 200)")
            .defineInRange("sentinelKingHealth", 600.0, 1.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue SENTINEL_KING_FIST = B
            .comment("Damage when his fist lands right on you")
            .defineInRange("sentinelKingFistDamage", 90.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue SENTINEL_KING_WAVE = B
            .comment("Damage of his shockwave. Jump over it!")
            .defineInRange("sentinelKingShockwaveDamage", 45.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue UNIVERSAL_HEALTH = B
            .comment("Health of the Universal King Wizard (more than 1000 is not possible in Minecraft)")
            .defineInRange("universalKingHealth", 1000.0, 1.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue SIX_HEALTH = B
            .comment("Health of each of his six Wizards")
            .defineInRange("sixWizardsHealth", 200.0, 1.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue KING_POWER = B
            .comment("So much stronger are the attacks of the King (1.0 = like The Cosmic Soul Wizard)")
            .defineInRange("kingDamageFactor", 1.3, 0.0, 100.0);
    public static final ForgeConfigSpec.DoubleValue UNIVERSAL_POWER = B
            .comment("The same for the Universal King Wizard")
            .defineInRange("universalKingDamageFactor", 1.8, 0.0, 100.0);
    public static final ForgeConfigSpec.DoubleValue SIX_POWER = B
            .comment("The same for his six Wizards")
            .defineInRange("sixWizardsDamageFactor", 1.0, 0.0, 100.0);
    public static final ForgeConfigSpec.DoubleValue POWER_PUNCH = B
            .comment("Damage of a punch of The Cosmic Power Wizard")
            .defineInRange("powerWizardPunchDamage", 100.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue SPACE_HIT = B
            .comment("Damage of each hit of The Cosmic Space Wizard")
            .defineInRange("spaceWizardHitDamage", 12.0, 0.0, 1000.0);
    public static final ForgeConfigSpec.DoubleValue REWIND_SECONDS = B
            .comment("So many seconds after one of the six is dead The Cosmic Time Wizard turns back time and brings him back")
            .defineInRange("rewindSeconds", 8.0, 1.0, 600.0);
    public static final ForgeConfigSpec.DoubleValue MIRROR_SECONDS = B
            .comment("The Cosmic Reality Wizard: so long your hits hurt you and not him. After that you have the same time to hit him")
            .defineInRange("mirrorSeconds", 5.0, 0.5, 60.0);
    static { B.pop(); }

    public static final ForgeConfigSpec SPEC = B.build();

    private static boolean isPositive(Object o) {
        return o instanceof Number n && n.doubleValue() >= 0.0;
    }

    /** Entry number `index` of a list of numbers. After the end of the list the last one counts. */
    public static double at(ForgeConfigSpec.ConfigValue<? extends List<? extends Number>> list, int index, double ifEmpty) {
        List<? extends Number> values = list.get();
        if (values.isEmpty()) return ifEmpty;
        Object value = values.get(Math.min(index, values.size() - 1)); // somebody may write 50 instead of 50.0
        return value instanceof Number n ? n.doubleValue() : ifEmpty;
    }

    private static boolean isDestination(Object o) {
        return o instanceof String s && !s.isBlank();
    }

    public static int ticks(ForgeConfigSpec.DoubleValue seconds) {
        return Math.max(1, (int) Math.round(seconds.get() * 20.0));
    }
}
