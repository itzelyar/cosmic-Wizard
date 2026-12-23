package com.cosmicwizard.item;

import com.cosmicwizard.Config;

/** How strong each spell of the Cosmic Staff is with this much Cosmic Dust in it. All numbers come from {@link Config}. */
public final class StaffPower {
    private StaffPower() {}

    public static double iceSeconds(int dust) { return Config.STAFF_ICE_SECONDS.get() + dust * Config.DUST_ICE_SECONDS.get(); }

    public static double iceDamage() { return Config.STAFF_ICE_DAMAGE.get(); }

    public static double fireballDamage(int dust) { return Config.STAFF_FIREBALL_DAMAGE.get() + dust * Config.DUST_FIREBALL_DAMAGE.get(); }

    /** After this time the golden shield disappears on its own. */
    public static double shieldSeconds(int dust) { return Config.STAFF_SHIELD_SECONDS.get() + dust * Config.DUST_SHIELD_SECONDS.get(); }

    /** One hit never takes more than this from the shield. */
    public static double shieldPerHit() { return Config.STAFF_SHIELD_STRENGTH.get() / Config.STAFF_SHIELD_HITS.get(); }

    public static int bolts(int dust) { return Config.STAFF_LIGHTNING_BOLTS.get() + dust * Config.DUST_LIGHTNING_BOLTS.get(); }

    public static int wizards(int dust) {
        int first = Config.STAFF_WIZARDS.get();
        return Math.max(first, Math.min(Config.STAFF_MOST_WIZARDS.get(), first + dust * Config.STAFF_WIZARDS_PER_DUST.get()));
    }

    public static double lungeBlocks(int dust) { return Config.STAFF_LUNGE_BLOCKS.get() * (1.0 + dust * Config.DUST_LUNGE_PERCENT.get() / 100.0); }

    /** How often you still hold it after a slam, in percent. */
    public static double keepPercent(int dust) { return Math.min(100.0, Config.STAFF_KEEP_CHANCE.get() + dust * Config.DUST_KEEP_CHANCE.get()); }

    public static int stars(int dust) { return Config.STAFF_STARS.get() + dust * Config.DUST_STARS.get(); }

    /** The numbers in the tooltip of the staff, in the order of the text "tooltip.cosmicwizard.staff.power.(spell)". */
    static Object[] show(StaffSpell spell, int dust) {
        return switch (spell) {
            case ICE -> new Object[] {number(iceSeconds(dust)), number(iceDamage())};
            case FIREBALL -> new Object[] {number(fireballDamage(dust))};
            case SHIELD -> new Object[] {number(shieldSeconds(dust)), number(Config.STAFF_SHIELD_HITS.get())};
            case LIGHTNING -> new Object[] {number(bolts(dust))};
            case WIZARDS -> new Object[] {number(wizards(dust))};
            case LUNGE -> new Object[] {number(lungeBlocks(dust))};
            case PICK_UP -> new Object[] {number(Config.STAFF_HOLD_SECONDS.get()), number(keepPercent(dust))};
            case STARS -> new Object[] {number(stars(dust)), number(Config.STAFF_STAR_DAMAGE.get())};
            case STEP -> new Object[] {number(Config.STAFF_STEP_FACTOR.get()), number(Config.STAFF_STEP_SECONDS.get())};
        };
    }

    private static String number(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(Math.round(value * 10.0) / 10.0);
    }
}
