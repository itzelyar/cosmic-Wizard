package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.item.CosmicStaffItem;
import com.cosmicwizard.item.StaffSpell;
import com.cosmicwizard.network.Network;
import com.cosmicwizard.network.SelectSpellPacket;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.gui.overlay.ForgeLayeredDraw;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.function.Predicate;

/**
 * The spell bar of the Cosmic Staff: a small column on the left side of the screen, only while you hold the staff.
 * Hold Ctrl and scroll to pick a spell. A spell that isn't ready is dark, and the dark part gets smaller.
 */
@Mod.EventBusSubscriber(modid = CosmicWizardMod.MODID, value = Dist.CLIENT)
public final class StaffHud {
    private StaffHud() {}

    private static final int SLOT = 20;             // before it is made smaller
    private static final float BAR_SCALE = 0.75F;

    private static boolean registered;
    private static long flashUntil;                 // shows the name (and the new choice) before the server has answered
    private static int flashSpell;

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        register();
    }

    /** Hooks the mouse wheel. Only the first call does anything. */
    private static synchronized void register() {
        if (registered) return;
        registered = true;
        InputEvent.MouseScrollingEvent.BUS.addListener((Predicate<InputEvent.MouseScrollingEvent>) StaffHud::onScroll);
    }

    @SubscribeEvent
    public static void onAddLayers(AddGuiOverlayLayersEvent event) {
        register();
        event.getLayeredDraw().add(ForgeLayeredDraw.PRE_SLEEP_STACK, CosmicWizardMod.id("staff_spells"), StaffHud::extract);
    }

    private static StaffSpell selected(ItemStack staff) {
        return System.currentTimeMillis() < flashUntil ? StaffSpell.byIndex(flashSpell) : CosmicStaffItem.selected(staff);
    }

    /** True = the normal scrolling (another hotbar slot) doesn't happen. */
    private static boolean onScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !player.getMainHandItem().is(CosmicWizardMod.COSMIC_STAFF.get()) || !mc.hasControlDown()) return false;
        double delta = event.getDeltaY();
        if (delta == 0.0) return false;
        int step = delta < 0.0 ? 1 : -1;
        int next = StaffSpell.byIndex(selected(player.getMainHandItem()).ordinal() + step).ordinal();
        if (!CosmicStaffItem.isUnlocked(player.getMainHandItem(), StaffSpell.byIndex(next))) next = StaffSpell.byIndex(next + step).ordinal(); // still locked: skip it
        Network.sendToServer(new SelectSpellPacket(next));
        player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.6F, 1.4F);
        flashSpell = next;
        flashUntil = System.currentTimeMillis() + 1500L;
        return true;
    }

    private static void extract(GuiGraphicsExtractor gg, DeltaTracker deltaTracker) {
        try {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer player = mc.player;
            if (player == null || player.isSpectator()) return;
            ItemStack staff = CosmicStaffItem.held(player);
            if (staff.isEmpty()) return;
            draw(gg, mc, player, staff);
        } catch (RuntimeException e) {
            // never crash the game because of the spell bar, just leave it out for this frame
        }
    }

    private static void draw(GuiGraphicsExtractor gg, Minecraft mc, LocalPlayer player, ItemStack staff) {
        int screenW = mc.getWindow().getGuiScaledWidth(), screenH = mc.getWindow().getGuiScaledHeight();
        StaffSpell[] spells = StaffSpell.values();
        StaffSpell selected = selected(staff);
        long now = player.level().getGameTime();
        int barHeight = SLOT * spells.length;

        gg.pose().pushMatrix();
        gg.pose().translate(4.0F + 2.0F * BAR_SCALE, (screenH - barHeight * BAR_SCALE) / 2.0F);
        gg.pose().scale(BAR_SCALE, BAR_SCALE);
        try {
            gg.fill(-2, -2, SLOT + 2, barHeight + 2, 0xFF3A2A10);
            gg.fill(-1, -1, SLOT + 1, barHeight + 1, 0xA0000000);
            for (StaffSpell spell : spells) {
                int y = spell.ordinal() * SLOT;
                gg.fill(1, y + 1, SLOT - 1, y + SLOT - 1, 0x60604820);
                if (spell == selected) { // a frame in the color of the spell
                    int c = 0xFF000000 | spell.color();
                    gg.fill(-1, y - 1, SLOT + 1, y + 1, c);
                    gg.fill(-1, y + SLOT - 1, SLOT + 1, y + SLOT + 1, c);
                    gg.fill(-1, y - 1, 1, y + SLOT + 1, c);
                    gg.fill(SLOT - 1, y - 1, SLOT + 1, y + SLOT + 1, c);
                }
                gg.blit(RenderPipelines.GUI_TEXTURED, spell.icon(), 2, y + 2, 0.0F, 0.0F, 16, 16, 16, 16);
                if (!CosmicStaffItem.isUnlocked(staff, spell)) { // locked: almost black with a little golden lock
                    gg.fill(1, y + 1, SLOT - 1, y + SLOT - 1, 0xD8101018);
                    gg.fill(7, y + 5, 13, y + 6, 0xFFB9770F);
                    gg.fill(7, y + 6, 8, y + 9, 0xFFB9770F);
                    gg.fill(12, y + 6, 13, y + 9, 0xFFB9770F);
                    gg.fill(6, y + 9, 14, y + 15, 0xFFFFC83C);
                    gg.fill(9, y + 11, 11, y + 13, 0xFF3A2A10);
                    continue;
                }
                int dark = Math.round((SLOT - 2) * CosmicStaffItem.cooldownPart(staff, spell, now));
                if (dark > 0) gg.fill(1, y + SLOT - 1 - dark, SLOT - 1, y + SLOT - 1, 0xB0101018);
            }
        } finally {
            gg.pose().popMatrix();
        }
        if (System.currentTimeMillis() < flashUntil) {
            Component name = selected.displayName();
            gg.text(mc.font, name, screenW / 2 - mc.font.width(name) / 2, screenH - 72, 0xFF000000 | selected.color(), true);
        }
    }
}
