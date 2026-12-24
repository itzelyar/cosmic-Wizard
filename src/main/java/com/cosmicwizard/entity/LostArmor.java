package com.cosmicwizard.entity;

import com.cosmicwizard.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The armor The Cosmic Reality Wizard has taken away for two seconds. It always comes back: also when you die, leave
 * the game, or when the game is closed in that very moment.
 */
public final class LostArmor {
    private LostArmor() {}

    public static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private record Lost(ServerPlayer player, Map<EquipmentSlot, ItemStack> armor, int until) {}

    private static final Map<UUID, Lost> LOST = new HashMap<>();

    static void take(ServerPlayer player, int ticks) {
        if (player.isCreative() || LOST.containsKey(player.getUUID()) || !player.isAlive()) return;
        Map<EquipmentSlot, ItemStack> armor = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.isEmpty()) continue;
            armor.put(slot, stack);
            player.setItemSlot(slot, ItemStack.EMPTY);
        }
        if (armor.isEmpty()) return;
        LOST.put(player.getUUID(), new Lost(player, armor, player.level().getServer().getTickCount() + ticks));
    }

    /** Every tick. */
    public static void tick(ServerPlayer player) {
        if (LOST.isEmpty()) return;
        Lost lost = LOST.get(player.getUUID());
        if (lost != null && player.level().getServer().getTickCount() >= lost.until) giveBack(player);
    }

    public static void giveBack(ServerPlayer player) {
        Lost lost = LOST.remove(player.getUUID());
        if (lost == null) return;
        for (Map.Entry<EquipmentSlot, ItemStack> piece : lost.armor.entrySet()) {
            ItemStack now = player.getItemBySlot(piece.getKey()); // he has put on something else in the meantime
            player.setItemSlot(piece.getKey(), piece.getValue());
            if (!now.isEmpty()) player.getInventory().placeItemBackInInventory(now);
        }
        if (player.level() instanceof ServerLevel level) {
            Vec3 c = player.getBoundingBox().getCenter();
            level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 20, 0.3, 0.6, 0.3, 0.05);
            ModSounds.play(level, c, ModSounds.SHIELD_UP, 1.0F, 1.3F);
        }
    }

    /** The game closes. */
    public static void giveEverythingBack() {
        for (Lost lost : List.copyOf(LOST.values())) giveBack(lost.player);
    }
}
