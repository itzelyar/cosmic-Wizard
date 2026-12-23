package com.cosmicwizard.item;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.StaffMagic;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.AnvilUpdateEvent;

import java.util.function.Consumer;

/**
 * The Cosmic Staff, crafted with the cosmic dust of the Cosmic Soul Wizard. Right-click casts the selected spell. The golden
 * shield stays for a few seconds, or until you click it again or take another item, and you can use the other spells behind it. Hold Ctrl and scroll to pick another spell (client/StaffHud).
 *
 * The selected spell and the cooldowns are saved on the staff itself, so the spell bar on your screen always knows them:
 *   "Spell"  - number of the selected spell
 *   "Ready0", "Ready1"... - the game time when a spell can be used again,  "Wait0"... - how long that wait was
 *   "Dust"   - how much Cosmic Dust was put into it in an anvil, every one makes it stronger ({@link #onAnvil})
 *   "Step"   - 1 = a Star Portal Core was put into it, the star step is unlocked
 * What the spells do is in {@link StaffMagic}.
 */
public class CosmicStaffItem extends Item {
    /** What the anvil takes for the Star Portal Core. */
    private static final int CORE_LEVELS = 5;

    public CosmicStaffItem(Item.Properties properties) {
        super(properties);
    }

    // ------------------------------------------------------------------ what is saved on the staff

    /** The staff in the main hand, or else in the off hand, or EMPTY. */
    public static ItemStack held(Player player) {
        if (player.getMainHandItem().is(CosmicWizardMod.COSMIC_STAFF.get())) return player.getMainHandItem();
        if (player.getOffhandItem().is(CosmicWizardMod.COSMIC_STAFF.get())) return player.getOffhandItem();
        return ItemStack.EMPTY;
    }

    private static CompoundTag data(ItemStack staff) {
        return staff.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    public static StaffSpell selected(ItemStack staff) {
        StaffSpell spell = StaffSpell.byIndex(data(staff).getIntOr("Spell", 0));
        return isUnlocked(staff, spell) ? spell : StaffSpell.ICE;
    }

    /** Only the star step has to be unlocked, with a Star Portal Core in an anvil. */
    public static boolean isUnlocked(ItemStack staff, StaffSpell spell) {
        return spell != StaffSpell.STEP || data(staff).getIntOr("Step", 0) > 0;
    }

    public static void select(Player player, int index) {
        ItemStack staff = held(player);
        if (staff.isEmpty()) return;
        int spell = StaffSpell.byIndex(index).ordinal();
        if (!isUnlocked(staff, StaffSpell.byIndex(index))) return;
        CustomData.update(DataComponents.CUSTOM_DATA, staff, tag -> tag.putInt("Spell", spell));
    }

    /** Ticks until this spell can be used again, 0 = ready. */
    public static long cooldownLeft(ItemStack staff, StaffSpell spell, long now) {
        CompoundTag tag = data(staff);
        long left = tag.getLongOr("Ready" + spell.ordinal(), 0L) - now;
        int wait = tag.getIntOr("Wait" + spell.ordinal(), 0);
        return left > wait ? 0L : Math.max(0L, left); // a staff from another world has a strange time: then it is simply ready
    }

    /** 1 = just used, 0 = ready. For the spell bar. */
    public static float cooldownPart(ItemStack staff, StaffSpell spell, long now) {
        long left = cooldownLeft(staff, spell, now);
        return left <= 0L ? 0.0F : Math.min(1.0F, left / (float) Math.max(1, data(staff).getIntOr("Wait" + spell.ordinal(), 1)));
    }

    public static void setCooldown(ItemStack staff, StaffSpell spell, long now, int ticks) {
        CustomData.update(DataComponents.CUSTOM_DATA, staff, tag -> {
            tag.putLong("Ready" + spell.ordinal(), now + ticks);
            tag.putInt("Wait" + spell.ordinal(), ticks);
        });
    }

    // ------------------------------------------------------------------ in an anvil: Cosmic Dust makes the spells stronger, a Star Portal Core unlocks the star step

    /** How much Cosmic Dust is in this staff. */
    public static int dust(ItemStack staff) { return Math.max(0, Math.min(Config.STAFF_MOST_DUST.get(), data(staff).getIntOr("Dust", 0))); }

    /** Staff (left) + Cosmic Dust (right, takes as much from the pile as still fits in) or a Star Portal Core (right). */
    public static void onAnvil(AnvilUpdateEvent event) {
        ItemStack left = event.getLeft(), right = event.getRight();
        if (!left.is(CosmicWizardMod.COSMIC_STAFF.get())) return;
        if (right.is(CosmicWizardMod.STAR_PORTAL_CORE.get())) {
            if (!isUnlocked(left, StaffSpell.STEP)) finishAnvil(event, "Step", 1, 1, CORE_LEVELS);
            return;
        }
        if (!right.is(CosmicWizardMod.COSMIC_DUST_ITEM.get())) return;
        int had = dust(left), used = Math.min(right.getCount(), Config.STAFF_MOST_DUST.get() - had);
        if (used <= 0) return; // it is full
        finishAnvil(event, "Dust", had + used, used, used);
    }

    /** The new staff has this number saved on it. */
    private static void finishAnvil(AnvilUpdateEvent event, String key, int value, int material, int levels) {
        ItemStack left = event.getLeft(), out = left.copy();
        CustomData.update(DataComponents.CUSTOM_DATA, out, tag -> tag.putInt(key, value));
        String name = event.getName();
        if (name != null && !name.isBlank() && !name.equals(left.getHoverName().getString())) out.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        event.setOutput(out);
        event.setCost(levels);
        event.setMaterialCost(material);
    }

    // ------------------------------------------------------------------ using it

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack staff = player.getItemInHand(hand);
        StaffSpell spell = selected(staff);
        long now = level.getGameTime();
        // the shield is already there: this click puts it away. Your own computer doesn't know that, so it always asks the server
        boolean shieldClick = spell == StaffSpell.SHIELD && (level.isClientSide() || StaffMagic.hasShield(player));
        if (!shieldClick && cooldownLeft(staff, spell, now) > 0L && (!player.isCreative() || spell == StaffSpell.WIZARDS)) {
            if (player instanceof ServerPlayer caster) StaffMagic.notReady(caster, spell, cooldownLeft(staff, spell, now));
            return InteractionResult.FAIL;
        }
        if (level instanceof ServerLevel server && player instanceof ServerPlayer caster) {
            int wait = StaffMagic.cast(server, caster, spell, dust(staff));
            if (wait > 0) setCooldown(staff, spell, now, wait);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
        super.inventoryTick(stack, level, entity, slot);
        if (!(entity instanceof ServerPlayer player)) return;
        StaffMagic.tick(level, player, stack);
        // all of them are dead before the time is over: you can call new ones right away
        if (player.tickCount % 10 == 0 && cooldownLeft(stack, StaffSpell.WIZARDS, level.getGameTime()) > 0L && StaffMagic.friends(player) == 0) {
            setCooldown(stack, StaffSpell.WIZARDS, level.getGameTime(), 0);
        }
    }

    /** The cooldowns on it change all the time: that must not look like you take out another item. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !newStack.is(this);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.cosmicwizard.staff.use").withStyle(s -> s.withColor(0xAAAAAA)));
        tooltip.accept(Component.translatable("tooltip.cosmicwizard.staff.switch").withStyle(s -> s.withColor(0xFFC83C)));
        StaffSpell selected = selected(stack);
        int dust = dust(stack);
        for (StaffSpell spell : StaffSpell.values()) {
            tooltip.accept(Component.literal(spell == selected ? " > " : "   ").append(spell.displayName()).append(Component.literal(": ")).append(isUnlocked(stack, spell) ? spell.power(dust) : Component.translatable("tooltip.cosmicwizard.staff.locked"))
                    .withStyle(s -> s.withColor(isUnlocked(stack, spell) ? spell.color() : 0x777777)));
        }
        tooltip.accept(Component.translatable("tooltip.cosmicwizard.staff.dust", dust, Config.STAFF_MOST_DUST.get()).withStyle(s -> s.withColor(0xFFEBB0)));
    }
}
