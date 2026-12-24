package com.cosmicwizard;

import com.cosmicwizard.entity.CosmicBlock;
import com.cosmicwizard.entity.CosmicDust;
import com.cosmicwizard.entity.CosmicEnergy;
import com.cosmicwizard.entity.CosmicFireball;
import com.cosmicwizard.entity.CosmicWizard;
import com.cosmicwizard.entity.DarkLord;
import com.cosmicwizard.entity.FlyingWeapon;
import com.cosmicwizard.entity.GroundSentinel;
import com.cosmicwizard.entity.IcePrison;
import com.cosmicwizard.entity.KingWizard;
import com.cosmicwizard.entity.Sentinel;
import com.cosmicwizard.entity.Shockwave;
import com.cosmicwizard.entity.DarkSoldier;
import com.cosmicwizard.entity.LostArmor;
import com.cosmicwizard.entity.RoyalWizard;
import com.cosmicwizard.entity.SentinelKing;
import com.cosmicwizard.entity.SoulWizard;
import com.cosmicwizard.entity.StaffMagic;
import com.cosmicwizard.entity.StaffShield;
import com.cosmicwizard.entity.StarBolt;
import com.cosmicwizard.entity.StarPortal;
import com.cosmicwizard.entity.StatueWizard;
import com.cosmicwizard.item.CosmicStaffItem;
import com.cosmicwizard.item.StarPortalCoreItem;
import com.cosmicwizard.item.StoryCompassItem;
import com.cosmicwizard.network.Network;
import com.cosmicwizard.story.BarterModifier;
import com.cosmicwizard.story.BossesCommand;
import com.cosmicwizard.story.FinalFight;
import com.cosmicwizard.story.Story;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.MapCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.ToolMaterial;
import net.minecraftforge.event.AnvilUpdateEvent;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.slf4j.Logger;

import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The Bosses (its id is still "cosmicwizard", so worlds keep everything): the Cosmic Wizard is a two-phase boss that lives in a mansion, his statues that wake up when he dies, the Cosmic Soul Wizard
 * who is made of their dust, and the Star Portal Core he drops. After that the story begins, see story/Story: the King
 * Wizard and the Dark Lord.
 * Everything you may want to tune (damage, cooldowns, portal destinations...) is in {@link Config}.
 */
@Mod(CosmicWizardMod.MODID)
public final class CosmicWizardMod {
    public static final String MODID = "cosmicwizard";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MODID);

    // ------------------------------------------------------------------ entities

    /** The boss. The size is for scale 1.0; his scale attribute makes him a bit bigger than a player. */
    public static final RegistryObject<EntityType<CosmicWizard>> COSMIC_WIZARD = ENTITIES.register("cosmic_wizard",
            () -> EntityType.Builder.of(CosmicWizard::new, MobCategory.MONSTER)
                    .sized(0.7F, 1.95F)
                    .fireImmune()
                    .clientTrackingRange(12)
                    .build(ENTITIES.key("cosmic_wizard")));

    /** A blue star-shaped portal. Used by the boss (portal punch, portal step) and by the Star Portal Core. */
    public static final RegistryObject<EntityType<StarPortal>> STAR_PORTAL = ENTITIES.register("star_portal",
            () -> EntityType.Builder.<StarPortal>of(StarPortal::new, MobCategory.MISC)
                    .sized(3.0F, 3.1F)
                    .fireImmune()
                    .clientTrackingRange(10)
                    .build(ENTITIES.key("star_portal")));

    /** The block of ice that holds you in place. */
    public static final RegistryObject<EntityType<IcePrison>> ICE_PRISON = ENTITIES.register("ice_prison",
            () -> EntityType.Builder.<IcePrison>of(IcePrison::new, MobCategory.MISC)
                    .sized(1.3F, 2.4F)
                    .fireImmune()
                    .clientTrackingRange(8)
                    .build(ENTITIES.key("ice_prison")));

    public static final RegistryObject<EntityType<CosmicFireball>> COSMIC_FIREBALL = ENTITIES.register("cosmic_fireball",
            () -> EntityType.Builder.<CosmicFireball>of(CosmicFireball::new, MobCategory.MISC)
                    .sized(0.9F, 0.9F)
                    .fireImmune()
                    .clientTrackingRange(8)
                    .build(ENTITIES.key("cosmic_fireball")));

    public static final RegistryObject<EntityType<StarBolt>> STAR_BOLT = ENTITIES.register("star_bolt",
            () -> EntityType.Builder.<StarBolt>of(StarBolt::new, MobCategory.MISC)
                    .sized(0.45F, 0.45F)
                    .fireImmune()
                    .clientTrackingRange(8)
                    .build(ENTITIES.key("star_bolt")));

    /** A copy of a block that he rips out of the ground and slams into you. */
    public static final RegistryObject<EntityType<CosmicBlock>> COSMIC_BLOCK = ENTITIES.register("cosmic_block",
            () -> EntityType.Builder.<CosmicBlock>of(CosmicBlock::new, MobCategory.MISC)
                    .sized(0.98F, 0.98F)
                    .fireImmune()
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build(ENTITIES.key("cosmic_block")));

    // ------------------------------------------------------------------ the finale

    /** The Wizard statues. They wake up when the Cosmic Wizard dies. */
    public static final RegistryObject<EntityType<StatueWizard>> STATUE_WIZARD = ENTITIES.register("statue_wizard",
            () -> EntityType.Builder.of(StatueWizard::new, MobCategory.MONSTER)
                    .sized(0.7F, 1.95F)
                    .fireImmune()
                    .clientTrackingRange(10)
                    .build(ENTITIES.key("statue_wizard")));

    /** The huge statue. The size is for scale 1.0; its scale attribute makes it twice as big. */
    public static final RegistryObject<EntityType<Sentinel>> SENTINEL = ENTITIES.register("sentinel",
            () -> EntityType.Builder.of(Sentinel::new, MobCategory.MONSTER)
                    .sized(2.75F, 3.1F) // as wide as its arms
                    .fireImmune()
                    .clientTrackingRange(12)
                    .build(ENTITIES.key("sentinel")));

    /** The dust of all dead statues comes together in the middle of the mansion, and he is back. */
    public static final RegistryObject<EntityType<SoulWizard>> SOUL_WIZARD = ENTITIES.register("cosmic_soul_wizard",
            () -> EntityType.Builder.of(SoulWizard::new, MobCategory.MONSTER)
                    .sized(0.7F, 1.95F)
                    .fireImmune()
                    .clientTrackingRange(12)
                    .build(ENTITIES.key("cosmic_soul_wizard")));

    /** The Cosmic Soul Wizard builds it out of blocks. Smaller than the real Sentinel, see its scale attribute. */
    public static final RegistryObject<EntityType<GroundSentinel>> GROUND_SENTINEL = ENTITIES.register("ground_sentinel",
            () -> EntityType.Builder.of(GroundSentinel::new, MobCategory.MONSTER)
                    .sized(2.75F, 3.1F) // as wide as its arms
                    .fireImmune()
                    .clientTrackingRange(10)
                    .build(ENTITIES.key("ground_sentinel")));

    /** The next four calculate their way on both sides, so the server doesn't have to send any positions. */
    public static final RegistryObject<EntityType<CosmicDust>> COSMIC_DUST = ENTITIES.register("cosmic_dust",
            () -> EntityType.Builder.<CosmicDust>of(CosmicDust::new, MobCategory.MISC)
                    .sized(1.0F, 1.0F)
                    .fireImmune()
                    .clientTrackingRange(10)
                    .updateInterval(Integer.MAX_VALUE)
                    .build(ENTITIES.key("cosmic_dust")));

    public static final RegistryObject<EntityType<CosmicEnergy>> COSMIC_ENERGY = ENTITIES.register("cosmic_energy",
            () -> EntityType.Builder.<CosmicEnergy>of(CosmicEnergy::new, MobCategory.MISC)
                    .sized(0.6F, 0.6F)
                    .fireImmune()
                    .clientTrackingRange(10)
                    .updateInterval(Integer.MAX_VALUE)
                    .build(ENTITIES.key("cosmic_energy")));

    public static final RegistryObject<EntityType<Shockwave>> SHOCKWAVE = ENTITIES.register("shockwave",
            () -> EntityType.Builder.<Shockwave>of(Shockwave::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .fireImmune()
                    .clientTrackingRange(10)
                    .updateInterval(Integer.MAX_VALUE)
                    .build(ENTITIES.key("shockwave")));

    /** The weapon he has stolen, on its way to where he threw it. */
    public static final RegistryObject<EntityType<FlyingWeapon>> FLYING_WEAPON = ENTITIES.register("flying_weapon",
            () -> EntityType.Builder.<FlyingWeapon>of(FlyingWeapon::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .fireImmune()
                    .clientTrackingRange(10)
                    .updateInterval(Integer.MAX_VALUE)
                    .build(ENTITIES.key("flying_weapon")));

    /** The golden shield in front of a player with the Cosmic Staff. */
    public static final RegistryObject<EntityType<StaffShield>> STAFF_SHIELD = ENTITIES.register("staff_shield",
            () -> EntityType.Builder.<StaffShield>of(StaffShield::new, MobCategory.MISC)
                    .sized(3.0F, 3.0F)
                    .fireImmune()
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build(ENTITIES.key("staff_shield")));

    /** The King Wizard. He is never saved: story/Story calls him when he is needed. */
    public static final RegistryObject<EntityType<KingWizard>> KING_WIZARD = ENTITIES.register("king_wizard",
            () -> EntityType.Builder.of(KingWizard::new, MobCategory.MONSTER)
                    .sized(0.7F, 1.95F)
                    .fireImmune()
                    .noSave()
                    .clientTrackingRange(12)
                    .build(ENTITIES.key("king_wizard")));

    /** The Dark Lord: half of him is fire and lava. He waits in his castle in the Nether. */
    public static final RegistryObject<EntityType<DarkLord>> DARK_LORD = ENTITIES.register("dark_lord",
            () -> EntityType.Builder.of(DarkLord::new, MobCategory.MONSTER)
                    .sized(0.7F, 1.95F)
                    .fireImmune()
                    .clientTrackingRange(12)
                    .build(ENTITIES.key("dark_lord")));

    /** The King Wizard in the last fight, and his six strongest Wizards. story/FinalFight calls them, they are never saved. */
    public static final RegistryObject<EntityType<RoyalWizard>> ROYAL_WIZARD = ENTITIES.register("royal_wizard",
            () -> EntityType.Builder.of(RoyalWizard::new, MobCategory.MONSTER)
                    .sized(0.7F, 1.95F)
                    .fireImmune()
                    .noSave()
                    .clientTrackingRange(12)
                    .build(ENTITIES.key("royal_wizard")));

    /** Four times as big as a Sentinel. */
    public static final RegistryObject<EntityType<SentinelKing>> SENTINEL_KING = ENTITIES.register("sentinel_king",
            () -> EntityType.Builder.of(SentinelKing::new, MobCategory.MONSTER)
                    .sized(1.7F, 3.1F)
                    .fireImmune()
                    .noSave()
                    .clientTrackingRange(16)
                    .build(ENTITIES.key("sentinel_king")));

    /** The army of the Dark Lord. */
    public static final RegistryObject<EntityType<DarkSoldier>> DARK_SOLDIER = ENTITIES.register("dark_soldier",
            () -> EntityType.Builder.of(DarkSoldier::new, MobCategory.MONSTER)
                    .sized(0.7F, 1.95F)
                    .fireImmune()
                    .noSave()
                    .clientTrackingRange(10)
                    .build(ENTITIES.key("dark_soldier")));

    /** Lets piglins give you the Compass of the Dark Lord. */
    public static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> LOOT_MODIFIERS =
            DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, MODID);
    static { LOOT_MODIFIERS.register("dark_lord_compass", () -> BarterModifier.CODEC); }

    // ------------------------------------------------------------------ items

    /** Dropped by the Cosmic Soul Wizard. */
    public static final RegistryObject<Item> COSMIC_DUST_ITEM = ITEMS.register("cosmic_dust",
            () -> new Item(new Item.Properties().setId(ITEMS.key("cosmic_dust")).fireResistant().rarity(Rarity.RARE)));

    /** The Wizard's spells for you, see StaffSpell. It never breaks. */
    public static final RegistryObject<Item> COSMIC_STAFF = ITEMS.register("cosmic_staff",
            () -> new CosmicStaffItem(new Item.Properties()
                    .setId(ITEMS.key("cosmic_staff"))
                    .stacksTo(1)
                    .fireResistant()
                    .rarity(Rarity.EPIC)));

    /** Dropped by The Cosmic Wizard: opens a star portal to any coordinates in any dimension. */
    public static final RegistryObject<Item> STAR_PORTAL_CORE = ITEMS.register("star_portal_core",
            () -> new StarPortalCoreItem(new Item.Properties()
                    .setId(ITEMS.key("star_portal_core"))
                    .durability(StarPortalCoreItem.DURABILITY)
                    .repairable(Items.ECHO_SHARD)
                    .fireResistant()
                    .rarity(Rarity.EPIC)));

    /** Spawn egg for creative mode. */
    public static final RegistryObject<Item> WIZARD_SPAWN_EGG = ITEMS.register("cosmic_wizard_spawn_egg",
            () -> new SpawnEggItem(new Item.Properties()
                    .setId(ITEMS.key("cosmic_wizard_spawn_egg"))
                    .spawnEgg(COSMIC_WIZARD.get())));

    public static final RegistryObject<Item> STATUE_WIZARD_SPAWN_EGG = ITEMS.register("statue_wizard_spawn_egg",
            () -> new SpawnEggItem(new Item.Properties()
                    .setId(ITEMS.key("statue_wizard_spawn_egg"))
                    .spawnEgg(STATUE_WIZARD.get())));

    public static final RegistryObject<Item> SENTINEL_SPAWN_EGG = ITEMS.register("sentinel_spawn_egg",
            () -> new SpawnEggItem(new Item.Properties()
                    .setId(ITEMS.key("sentinel_spawn_egg"))
                    .spawnEgg(SENTINEL.get())));

    public static final RegistryObject<Item> SOUL_WIZARD_SPAWN_EGG = ITEMS.register("cosmic_soul_wizard_spawn_egg",
            () -> new SpawnEggItem(new Item.Properties()
                    .setId(ITEMS.key("cosmic_soul_wizard_spawn_egg"))
                    .spawnEgg(SOUL_WIZARD.get())));

    public static final RegistryObject<Item> GROUND_SENTINEL_SPAWN_EGG = ITEMS.register("ground_sentinel_spawn_egg",
            () -> new SpawnEggItem(new Item.Properties()
                    .setId(ITEMS.key("ground_sentinel_spawn_egg"))
                    .spawnEgg(GROUND_SENTINEL.get())));

    /** You get it from the Dark Lord. 15 damage (1 hand + 10 + 4 from netherite), and every sword enchantment fits. */
    public static final RegistryObject<Item> DARK_LORD_SWORD = ITEMS.register("dark_lord_sword",
            () -> new Item(new Item.Properties()
                    .setId(ITEMS.key("dark_lord_sword"))
                    .sword(ToolMaterial.NETHERITE, 10.0F, -2.4F)
                    .fireResistant()
                    .rarity(Rarity.EPIC)));

    public static final RegistryObject<Item> DARK_LORD_COMPASS = ITEMS.register("dark_lord_compass",
            () -> new StoryCompassItem(new Item.Properties().setId(ITEMS.key("dark_lord_compass")).stacksTo(1).fireResistant().rarity(Rarity.RARE), false));

    public static final RegistryObject<Item> KING_COMPASS = ITEMS.register("king_compass",
            () -> new StoryCompassItem(new Item.Properties().setId(ITEMS.key("king_compass")).stacksTo(1).fireResistant().rarity(Rarity.EPIC), true));

    public static final RegistryObject<Item> DARK_LORD_SPAWN_EGG = ITEMS.register("dark_lord_spawn_egg",
            () -> new SpawnEggItem(new Item.Properties()
                    .setId(ITEMS.key("dark_lord_spawn_egg"))
                    .spawnEgg(DARK_LORD.get())));

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }

    public CosmicWizardMod(FMLJavaModLoadingContext context) {
        var modBusGroup = context.getModBusGroup();
        ENTITIES.register(modBusGroup);
        ITEMS.register(modBusGroup);
        LOOT_MODIFIERS.register(modBusGroup);
        ModSounds.SOUNDS.register(modBusGroup);
        FMLCommonSetupEvent.getBus(modBusGroup).addListener(event -> Network.init());

        EntityAttributeCreationEvent.BUS.addListener(e -> {
            e.put(COSMIC_WIZARD.get(), CosmicWizard.createAttributes().build());
            e.put(STATUE_WIZARD.get(), StatueWizard.createAttributes().build());
            e.put(SENTINEL.get(), Sentinel.createAttributes().build());
            e.put(SOUL_WIZARD.get(), SoulWizard.createAttributes().build());
            e.put(KING_WIZARD.get(), KingWizard.createAttributes().build());
            e.put(DARK_LORD.get(), DarkLord.createAttributes().build());
            e.put(ROYAL_WIZARD.get(), RoyalWizard.createAttributes().build());
            e.put(SENTINEL_KING.get(), SentinelKing.createAttributes().build());
            e.put(DARK_SOLDIER.get(), DarkSoldier.createAttributes().build());
            e.put(GROUND_SENTINEL.get(), GroundSentinel.createAttributes().build());
        });
        AnvilUpdateEvent.BUS.addListener((Consumer<AnvilUpdateEvent>) CosmicStaffItem::onAnvil);
        LivingAttackEvent.BUS.addListener((Predicate<LivingAttackEvent>) StaffMagic::onAttack);
        LivingHurtEvent.BUS.addListener((Consumer<LivingHurtEvent>) StaffMagic::onHurt);
        LivingHurtEvent.BUS.addListener((Consumer<LivingHurtEvent>) FinalFight::onHurt);
        LivingHurtEvent.BUS.addListener((Consumer<LivingHurtEvent>) Story::onHurt);
        LivingDeathEvent.BUS.addListener((Predicate<LivingDeathEvent>) FinalFight::onDeath);
        PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(event -> {
            if (event.getEntity() instanceof ServerPlayer player) FinalFight.onLeave(player);
        });
        ServerStoppingEvent.BUS.addListener(event -> LostArmor.giveEverythingBack());
        TickEvent.PlayerTickEvent.Post.BUS.addListener(Story::onPlayerTick);
        TickEvent.ServerTickEvent.Post.BUS.addListener(Story::onServerTick);
        RegisterCommandsEvent.BUS.addListener(BossesCommand::register);
        TickEvent.PlayerTickEvent.Post.BUS.addListener(ModAdvancements::onPlayerTick);
        BuildCreativeModeTabContentsEvent.BUS.addListener(CosmicWizardMod::addCreative);

        // creates config/cosmicwizard-common.toml
        context.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    private static void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(STAR_PORTAL_CORE);
            event.accept(COSMIC_STAFF);
            event.accept(COSMIC_DUST_ITEM);
            event.accept(DARK_LORD_COMPASS);
            event.accept(KING_COMPASS);
        } else if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(DARK_LORD_SWORD);
        } else if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(WIZARD_SPAWN_EGG);
            event.accept(STATUE_WIZARD_SPAWN_EGG);
            event.accept(SENTINEL_SPAWN_EGG);
            event.accept(SOUL_WIZARD_SPAWN_EGG);
            event.accept(GROUND_SENTINEL_SPAWN_EGG);
            event.accept(DARK_LORD_SPAWN_EGG);
        }
    }
}
