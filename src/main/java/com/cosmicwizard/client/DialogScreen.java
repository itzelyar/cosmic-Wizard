package com.cosmicwizard.client;

import com.cosmicwizard.network.AnswerPacket;
import com.cosmicwizard.network.DialogPacket;
import com.cosmicwizard.network.Network;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * A conversation with the Dark Lord: what he says at the top (it appears letter by letter), your two answers below.
 * The world keeps running behind it. If you close it with Escape, right-click him to talk again.
 */
public class DialogScreen extends Screen {
    private static final int WIDTH = 350, HEIGHT = 108;
    private static final int FIRE = 0xFFFF8A3A, DARK = 0xE0140C10, RED = 0xFF7A1A10, WHITE = 0xFFFFE8D8;

    private final int entity, dialog;
    private final Component question;
    private int left, top, age;

    public DialogScreen(DialogPacket message) {
        super(Component.translatable("entity.cosmicwizard.dark_lord"));
        this.entity = message.entity();
        this.dialog = message.dialog();
        this.question = Component.translatable("dialog.cosmicwizard." + this.dialog);
    }

    @Override
    protected void init() {
        int wide = Math.min(WIDTH, this.width - 12);
        this.left = (this.width - wide) / 2;
        this.top = Math.max(4, this.height - HEIGHT - 48); // above the hotbar, so you can still see him
        for (int i = 1; i <= 2; i++) {
            int option = i;
            this.addRenderableWidget(Button.builder(this.answer(i), b -> this.choose(option))
                    .bounds(this.left + 8, this.top + 34 + i * 24 - 24 + 4, wide - 16, 20).build());
        }
    }

    private Component answer(int option) {
        var player = Minecraft.getInstance().player;
        return Component.translatable("dialog.cosmicwizard." + this.dialog + "." + option, player == null ? "?" : player.getName().getString());
    }

    private void choose(int option) {
        Network.sendToServer(new AnswerPacket(this.entity, this.dialog, option));
        this.onClose();
    }

    @Override
    public void tick() {
        super.tick();
        this.age++;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        int right = this.left + Math.min(WIDTH, this.width - 12), bottom = this.top + HEIGHT - 16;
        g.fill(this.left - 2, this.top - 2, right + 2, bottom + 2, RED);
        g.fill(this.left - 1, this.top - 1, right + 1, bottom + 1, FIRE);
        g.fill(this.left, this.top, right, bottom, DARK | 0xFF000000);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        g.text(this.font, this.title, this.left + 9, this.top + 7, FIRE, true);
        String text = this.question.getString();
        g.text(this.font, Component.literal(text.substring(0, Math.min(text.length(), this.age * 2))), this.left + 9, this.top + 21, WHITE, true);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
