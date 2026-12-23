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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.AnvilUpdateEvent;

import java.util.function.Consumer;

/**
 * The Cosmic Staff, crafted with the cosmic dust of the Cosmic Soul Wizard. Right-click casts the selected spell, for the
 * golden shield you hold right-click. Hold Ctrl and scroll to pick another spell (client/StaffScroller).
 *
 * The selected spell and the cooldowns are saved on the staff itself, so the spell bar on your screen always knows them:
 *   "Spell"  - number of the selected spell
 *   "Ready0", "Ready1"... - the game time when a spell can be used again,  "Wait0"... - how long that wait was
 *   "Dust"   - how much Cosmic Dust was put into it in an anvil, every one makes it stronger ({@link #onAnvil})
 * What the spells do is in {@link StaffMagic}.
 */
public class CosmicStaffItem extends Item {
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
        return StaffSpell.byIndex(data(staff).getIntOr("Spell", 0));
    }

    public static void select(Player player, int index) {
        ItemStack staff = held(player);
        if (staff.isEmpty()) return;
        int spell = StaffSpell.byIndex(index).ordinal();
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

    // ------------------------------------------------------------------ Cosmic Dust in an anvil: every spell gets stronger

    /** How much Cosmic Dust is in this staff. */
    public static int dust(ItemStack staff) { return Math.max(0, Math.min(Config.STAFF_MOST_DUST.get(), data(staff).getIntOr("Dust", 0))); }

    /** Staff (left) + Cosmic Dust (right). Takes as much dust from the pile as still fits in. */
    public static void onAnvil(AnvilUpdateEvent event) {
        ItemStack left = event.getLeft(), right = event.getRight();
        if (!left.is(CosmicWizardMod.COSMIC_STAFF.get()) || !right.is(CosmicWizardMod.COSMIC_DUST_ITEM.get())) return;
        int had = dust(left), used = Math.min(right.getCount(), Config.STAFF_MOST_DUST.get() - had);
        if (used <= 0) return; // it is full
        int now = had + used;
        ItemStack out = left.copy();
        CustomData.update(DataComponents.CUSTOM_DATA, out, tag -> tag.putInt("Dust", now));
        String name = event.getName();
        if (name != null && !name.isBlank() && !name.equals(left.getHoverName().getString())) out.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        event.setOutput(out);
        event.setCost(used);
        event.setMaterialCost(used);
    }

    // ------------------------------------------------------------------ using it

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack staff = player.getItemInHand(hand);
        StaffSpell spell = selected(staff);
        long now = level.getGameTime();
        if (cooldownLeft(staff, spell, now) > 0L && (!player.isCreative() || spell == StaffSpell.WIZARDS)) {
            if (player instanceof ServerPlayer caster) StaffMagic.notReady(caster, spell, cooldownLeft(staff, spell, now));
            return InteractionResult.FAIL;
        }
        if (spell == StaffSpell.SHIELD) {
            player.startUsingItem(hand);
            if (level instanceof ServerLevel server && player instanceof ServerPlayer caster) StaffMagic.raiseShield(server, caster);
            return InteractionResult.CONSUME;
        }
        if (level instanceof ServerLevel server && player instanceof ServerPlayer caster) {
            int wait = StaffMagic.cast(server, caster, spell, dust(staff));
            if (wait > 0) setCooldown(staff, spell, now, wait);
        }
        return InteractionResult.SUCCESS;
    }

    /** Only the shield is held. */
    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) { return 72000; }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) { return ItemUseAnimation.BLOCK; }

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
            tooltip.accept(Component.literal(spell == selected ? " > " : "   ").append(spell.displayName()).append(Component.literal(": ")).append(spell.power(dust))
                    .withStyle(s -> s.withColor(spell.color())));
        }
        tooltip.accept(Component.translatable("tooltip.cosmicwizard.staff.dust", dust, Config.STAFF_MOST_DUST.get()).withStyle(s -> s.withColor(0xFFEBB0)));
    }
}
