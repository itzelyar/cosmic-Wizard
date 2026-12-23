package com.cosmicwizard.item;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

/** The spells of the Cosmic Staff, in the order of the spell bar. New ones go to the end: the staff saves their numbers. */
public enum StaffSpell {
    ICE("ice", 0x7FE0FF),
    FIREBALL("fireball", 0xFF7A1E),
    SHIELD("shield", 0xFFC83C),
    LIGHTNING("lightning", 0xFFF27A),
    WIZARDS("wizards", 0xB9B4C8),
    LUNGE("lunge", 0xFFA83C),
    PICK_UP("pick_up", 0xC79BFF),
    STARS("stars", 0xFFEB9C),
    /** Locked until you put a Star Portal Core into the staff. */
    STEP("step", 0x5AB4FF);

    private final String id;
    private final int color;

    StaffSpell(String id, int color) {
        this.id = id;
        this.color = color;
    }

    public int color() { return this.color; }

    /** The picture in the spell bar. */
    public Identifier icon() { return CosmicWizardMod.id("textures/gui/spell/" + this.id + ".png"); }

    public MutableComponent displayName() { return Component.translatable("spell.cosmicwizard." + this.id); }

    /** "5 s, 6 damage" */
    MutableComponent power(int dust) { return Component.translatable("tooltip.cosmicwizard.staff.power." + this.id, StaffPower.show(this, dust)); }

    /** Ticks until it can be used again. The shield has to rest when it is gone. */
    public int cooldown() {
        return switch (this) {
            case ICE -> Config.ticks(Config.STAFF_ICE_COOLDOWN);
            case FIREBALL -> Config.ticks(Config.STAFF_FIREBALL_COOLDOWN);
            case SHIELD -> Config.ticks(Config.STAFF_SHIELD_COOLDOWN);
            case LIGHTNING -> Config.ticks(Config.STAFF_LIGHTNING_COOLDOWN);
            case WIZARDS -> Config.ticks(Config.STAFF_WIZARD_SECONDS);
            case LUNGE -> Config.ticks(Config.STAFF_LUNGE_COOLDOWN);
            case PICK_UP -> Config.ticks(Config.STAFF_PICK_UP_COOLDOWN);
            case STARS -> Config.ticks(Config.STAFF_STARS_COOLDOWN);
            case STEP -> Config.ticks(Config.STAFF_STEP_COOLDOWN);
        };
    }

    public static StaffSpell byIndex(int index) {
        StaffSpell[] all = values();
        return all[Math.floorMod(index, all.length)];
    }
}
