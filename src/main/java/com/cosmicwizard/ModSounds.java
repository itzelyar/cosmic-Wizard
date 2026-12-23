package com.cosmicwizard;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Every sound of the fight has its own name, so a resource pack can replace each one:
 * assets/cosmicwizard/sounds.json says which vanilla sound is played right now.
 */
public final class ModSounds {
    private ModSounds() {}

    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, CosmicWizardMod.MODID);

    public static final RegistryObject<SoundEvent> FIGHT_START = register("wizard.fight_start");
    public static final RegistryObject<SoundEvent> HURT = register("wizard.hurt");
    public static final RegistryObject<SoundEvent> DEATH = register("wizard.death");

    public static final RegistryObject<SoundEvent> SHIELD_UP = register("shield.up");
    public static final RegistryObject<SoundEvent> SHIELD_HIT = register("shield.hit");
    public static final RegistryObject<SoundEvent> SHIELD_CRACK = register("shield.crack");
    public static final RegistryObject<SoundEvent> SHIELD_BREAK = register("shield.break");
    public static final RegistryObject<SoundEvent> SHIELD_SHATTER = register("shield.shatter");

    public static final RegistryObject<SoundEvent> ICE_CHARGE = register("ice.charge");
    public static final RegistryObject<SoundEvent> ICE_FREEZE = register("ice.freeze");
    public static final RegistryObject<SoundEvent> ICE_SHATTER = register("ice.shatter");
    public static final RegistryObject<SoundEvent> FIRE_CHARGE = register("fire.charge");
    public static final RegistryObject<SoundEvent> FIRE_SHOOT = register("fire.shoot");
    public static final RegistryObject<SoundEvent> FIRE_EXPLODE = register("fire.explode");
    public static final RegistryObject<SoundEvent> LIGHTNING_WARNING = register("lightning.warning");
    public static final RegistryObject<SoundEvent> LIGHTNING_STRIKE = register("lightning.strike");
    public static final RegistryObject<SoundEvent> STAFF_BURST = register("staff.burst");

    public static final RegistryObject<SoundEvent> BLOCK_RISE = register("block.rise");
    public static final RegistryObject<SoundEvent> BLOCK_THROW = register("block.throw");
    public static final RegistryObject<SoundEvent> BLOCK_SHATTER = register("block.shatter");

    public static final RegistryObject<SoundEvent> COLLAPSE = register("transform.collapse");
    public static final RegistryObject<SoundEvent> GET_UP = register("transform.get_up");
    public static final RegistryObject<SoundEvent> STAFF_BEND = register("transform.staff_bend");
    public static final RegistryObject<SoundEvent> STAFF_BREAK = register("transform.staff_break");
    public static final RegistryObject<SoundEvent> RISE = register("transform.rise");
    public static final RegistryObject<SoundEvent> TRANSFORM = register("transform.complete");

    public static final RegistryObject<SoundEvent> PUNCH_CHARGE = register("punch.charge");
    public static final RegistryObject<SoundEvent> PUNCH_HIT = register("punch.hit");
    public static final RegistryObject<SoundEvent> FLY = register("wizard.fly");
    public static final RegistryObject<SoundEvent> GRAB_CHARGE = register("grab.charge");
    public static final RegistryObject<SoundEvent> GRAB_CATCH = register("grab.catch");
    public static final RegistryObject<SoundEvent> GRAB_THROW = register("grab.throw");
    public static final RegistryObject<SoundEvent> GRAB_SLAM = register("grab.slam");
    public static final RegistryObject<SoundEvent> GRAB_BREAK = register("grab.break");
    public static final RegistryObject<SoundEvent> LUNGE_CHARGE = register("lunge.charge");
    public static final RegistryObject<SoundEvent> LUNGE_HIT = register("lunge.hit");
    public static final RegistryObject<SoundEvent> FIST_CHARGE = register("fist.charge");
    public static final RegistryObject<SoundEvent> FIST_HIT = register("fist.hit");
    public static final RegistryObject<SoundEvent> STEAL_CHARGE = register("steal.charge");
    public static final RegistryObject<SoundEvent> STEAL_TAKE = register("steal.take");
    public static final RegistryObject<SoundEvent> STEAL_STAB = register("steal.stab");
    public static final RegistryObject<SoundEvent> STEAL_THROW = register("steal.throw");
    public static final RegistryObject<SoundEvent> STEAL_LAND = register("steal.land");
    public static final RegistryObject<SoundEvent> LAST_STAND = register("wizard.last_stand");
    public static final RegistryObject<SoundEvent> STAR_SHOOT = register("star.shoot");
    public static final RegistryObject<SoundEvent> STAR_HIT = register("star.hit");
    public static final RegistryObject<SoundEvent> PORTAL_OPEN = register("portal.open");
    public static final RegistryObject<SoundEvent> PORTAL_TRAVEL = register("portal.travel");
    public static final RegistryObject<SoundEvent> PORTAL_CLOSE = register("portal.close");

    public static final RegistryObject<SoundEvent> ENERGY_SPLIT = register("energy.split");
    public static final RegistryObject<SoundEvent> ENERGY_ARRIVE = register("energy.arrive");
    public static final RegistryObject<SoundEvent> STATUE_TOUCH = register("statue.touch");
    public static final RegistryObject<SoundEvent> STATUE_CRACK = register("statue.crack");
    public static final RegistryObject<SoundEvent> STATUE_WAKE = register("statue.wake");
    public static final RegistryObject<SoundEvent> STATUE_HURT = register("statue.hurt");
    public static final RegistryObject<SoundEvent> STATUE_DEATH = register("statue.death");
    public static final RegistryObject<SoundEvent> STATUE_CHARGE = register("statue.charge");
    public static final RegistryObject<SoundEvent> STATUE_SHOOT = register("statue.shoot");
    public static final RegistryObject<SoundEvent> SENTINEL_ROAR = register("sentinel.roar");
    public static final RegistryObject<SoundEvent> SENTINEL_STEP = register("sentinel.step");
    public static final RegistryObject<SoundEvent> SENTINEL_CHARGE = register("sentinel.charge");
    public static final RegistryObject<SoundEvent> SENTINEL_SLAM = register("sentinel.slam");
    public static final RegistryObject<SoundEvent> SENTINEL_HURT = register("sentinel.hurt");
    public static final RegistryObject<SoundEvent> SENTINEL_DEATH = register("sentinel.death");
    public static final RegistryObject<SoundEvent> SENTINEL_DIG = register("sentinel.dig");

    public static final RegistryObject<SoundEvent> DUST_ARRIVE = register("dust.arrive");
    public static final RegistryObject<SoundEvent> DUST_GATHER = register("dust.gather");
    public static final RegistryObject<SoundEvent> SOUL_APPEAR = register("soul.appear");
    public static final RegistryObject<SoundEvent> SOUL_HURT = register("soul.hurt");
    public static final RegistryObject<SoundEvent> SOUL_DEATH = register("soul.death");
    public static final RegistryObject<SoundEvent> SOUL_CALL = register("soul.call");
    public static final RegistryObject<SoundEvent> SOUL_BUILD = register("soul.build");
    public static final RegistryObject<SoundEvent> VICTORY = register("victory");

    private static RegistryObject<SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(CosmicWizardMod.id(name)));
    }

    /** Plays one of our sounds for everyone nearby. Call it on the server. */
    public static void play(Level level, Vec3 pos, RegistryObject<SoundEvent> sound, float volume, float pitch) {
        float v = volume * Config.SOUND_VOLUME.get().floatValue();
        if (v <= 0.0F) return;
        level.playSound(null, pos.x, pos.y, pos.z, sound.get(), SoundSource.HOSTILE, v, pitch);
    }
}
