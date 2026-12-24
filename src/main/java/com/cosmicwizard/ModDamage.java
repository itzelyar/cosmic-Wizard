package com.cosmicwizard;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;

/**
 * Our own kinds of damage, each with its own death message. The files are in data/cosmicwizard/damage_type.
 * All of them have "scaling": "never": they do the same damage on every difficulty. Armor still helps.
 */
public final class ModDamage {
    private ModDamage() {}

    public static final ResourceKey<DamageType> WALL_SLAM = key("wall_slam");
    public static final ResourceKey<DamageType> STAR = key("star");
    public static final ResourceKey<DamageType> COSMIC_BLOCK = key("cosmic_block");
    public static final ResourceKey<DamageType> FIREBALL = key("fireball");
    public static final ResourceKey<DamageType> FIST = key("fist");
    public static final ResourceKey<DamageType> STAB = key("stab");
    public static final ResourceKey<DamageType> GOLDEN_BOLT = key("golden_bolt");
    public static final ResourceKey<DamageType> SHOCKWAVE = key("shockwave");
    public static final ResourceKey<DamageType> SENTINEL_FIST = key("sentinel_fist");

    public static final ResourceKey<DamageType> KING = key("king");
    public static final ResourceKey<DamageType> LAVA = key("lava");

    private static ResourceKey<DamageType> key(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, CosmicWizardMod.id(name));
    }

    /** direct = the thing that hits (a star, a block), owner = who is behind it (the Wizard). */
    public static DamageSource source(ServerLevel level, ResourceKey<DamageType> type, Entity direct, Entity owner) {
        return new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(type), direct, owner);
    }
}
