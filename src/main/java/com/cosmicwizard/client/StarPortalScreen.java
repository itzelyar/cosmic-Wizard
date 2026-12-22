package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.network.CreatePortalPacket;
import com.cosmicwizard.network.Network;
import com.cosmicwizard.network.OpenCorePacket;
import com.cosmicwizard.network.OpenCorePacket.DimensionInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The menu of the Star Portal Core: type X, Y and Z, pick a dimension, press "Create Portal".
 * Wrong text can't break anything: the button stays grey and the red line says what is wrong.
 */
public class StarPortalScreen extends Screen {
    private static final Identifier TEXTURE = CosmicWizardMod.id("textures/gui/star_portal_core.png");
    private static final int WIDTH = 236, HEIGHT = 186;
    private static final int WHITE = 0xFFFFFFFF, BLUE = 0xFF9FD4FF, GOLD = 0xFFFFD66B, RED = 0xFFFF7070, GREY = 0xFF8FA0C8;
    /** Plain numbers only: 12, -7, 100.5 (at most 8 digits before the dot). */
    private static final Pattern NUMBER = Pattern.compile("[-+]?\\d{1,8}(\\.\\d{0,4})?");
    private static final int BORDER = 29_999_980;

    // remembered while the game runs, so you don't have to type everything again
    private static String lastX, lastY, lastZ;
    private static boolean lastWayBack = true;

    private final List<DimensionInfo> dimensions;
    private final int portalSeconds;
    private int selected;
    private EditBox boxX, boxY, boxZ;
    private Button dimensionButton, wayBackButton, createButton;
    private String textX, textY, textZ;
    private boolean wayBack = lastWayBack;
    private Component problem;
    private int left, top;

    public StarPortalScreen(OpenCorePacket message) {
        super(Component.translatable("gui.cosmicwizard.core.title"));
        this.dimensions = message.dimensions();
        this.portalSeconds = message.portalSeconds();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            String here = mc.level.dimension().identifier().toString();
            for (int i = 0; i < this.dimensions.size(); i++) {
                if (this.dimensions.get(i).id().equals(here)) this.selected = i; // start with the dimension you are in
            }
        }
        this.textX = lastX != null ? lastX : here(0);
        this.textY = lastY != null ? lastY : here(1);
        this.textZ = lastZ != null ? lastZ : here(2);
    }

    /** Your own block position as text. axis: 0 = x, 1 = y, 2 = z. */
    private static String here(int axis) {
        var player = Minecraft.getInstance().player;
        if (player == null) return "0";
        return String.valueOf(Mth.floor(axis == 0 ? player.getX() : axis == 1 ? player.getY() : player.getZ()));
    }

    // ------------------------------------------------------------------ building the window

    @Override
    protected void init() {
        this.left = (this.width - WIDTH) / 2;
        this.top = (this.height - HEIGHT) / 2;
        this.boxX = this.numberBox(16, this.textX, "X");
        this.boxY = this.numberBox(87, this.textY, "Y");
        this.boxZ = this.numberBox(158, this.textZ, "Z");

        this.addRenderableWidget(Button.builder(Component.literal("<"), b -> this.turnDimension(-1))
                .bounds(this.left + 14, this.top + 78, 20, 20).build());
        this.dimensionButton = this.addRenderableWidget(Button.builder(Component.empty(), b -> this.turnDimension(1))
                .bounds(this.left + 36, this.top + 78, 164, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal(">"), b -> this.turnDimension(1))
                .bounds(this.left + 202, this.top + 78, 20, 20).build());

        this.addRenderableWidget(Button.builder(Component.translatable("gui.cosmicwizard.core.here"), b -> this.useMyPosition())
                .bounds(this.left + 14, this.top + 108, 100, 20).build());
        this.wayBackButton = this.addRenderableWidget(Button.builder(Component.empty(), b -> {
                    this.wayBack = !this.wayBack;
                    this.refresh();
                }).bounds(this.left + 118, this.top + 108, 104, 20).build());

        this.createButton = this.addRenderableWidget(Button.builder(Component.translatable("gui.cosmicwizard.core.create"), b -> this.create())
                .bounds(this.left + 14, this.top + 134, 136, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> this.onClose())
                .bounds(this.left + 154, this.top + 134, 68, 20).build());
        this.refresh();
    }

    private EditBox numberBox(int x, String text, String name) {
        EditBox box = new EditBox(this.font, this.left + x, this.top + 41, 62, 16, Component.literal(name));
        box.setMaxLength(14);
        box.setValue(text);
        box.setResponder(value -> this.refresh());
        return this.addRenderableWidget(box);
    }

    private void turnDimension(int step) {
        if (this.dimensions.isEmpty()) return;
        this.selected = Math.floorMod(this.selected + step, this.dimensions.size());
        this.refresh();
    }

    private void useMyPosition() {
        this.boxX.setValue(here(0));
        this.boxY.setValue(here(1));
        this.boxZ.setValue(here(2));
        this.refresh();
    }

    // ------------------------------------------------------------------ checking the input

    /** The number in a box, or null if it isn't one. */
    private static Double parse(EditBox box) {
        String text = box.getValue().trim().replace(',', '.');
        return NUMBER.matcher(text).matches() ? Double.valueOf(text) : null;
    }

    /** Updates the buttons and finds out what is wrong (null = everything is fine). */
    private void refresh() {
        if (this.boxX == null || this.boxY == null || this.boxZ == null || this.createButton == null) return; // still building
        this.textX = this.boxX.getValue();
        this.textY = this.boxY.getValue();
        this.textZ = this.boxZ.getValue();
        Double x = parse(this.boxX), y = parse(this.boxY), z = parse(this.boxZ);
        this.problem = null;
        if (this.dimensions.isEmpty()) {
            this.problem = Component.translatable("gui.cosmicwizard.core.no_dimensions");
            this.dimensionButton.setMessage(Component.literal("-"));
        } else {
            DimensionInfo dimension = this.dimensions.get(this.selected);
            this.dimensionButton.setMessage(Component.literal(niceName(dimension.id())));
            boolean yFits = y != null && y >= dimension.minY() && y <= dimension.maxY();
            if (x == null || y == null || z == null) {
                this.problem = Component.translatable("gui.cosmicwizard.core.not_a_number", x == null ? "X" : y == null ? "Y" : "Z");
            } else if (Math.abs(x) > BORDER || Math.abs(z) > BORDER) {
                this.problem = Component.translatable("gui.cosmicwizard.core.too_far");
            } else if (!yFits) {
                this.problem = Component.translatable("gui.cosmicwizard.core.bad_height", dimension.minY(), dimension.maxY());
            }
            this.boxY.setTextColor(yFits ? WHITE : RED);
        }
        this.boxX.setTextColor(x != null && Math.abs(x) <= BORDER ? WHITE : RED);
        this.boxZ.setTextColor(z != null && Math.abs(z) <= BORDER ? WHITE : RED);
        this.wayBackButton.setMessage(Component.translatable(this.wayBack ? "gui.cosmicwizard.core.way_back_on" : "gui.cosmicwizard.core.way_back_off"));
        this.createButton.active = this.problem == null;
    }

    /** "minecraft:the_nether" -> "The Nether" */
    private static String niceName(String id) {
        String path = id.substring(id.indexOf(':') + 1).replace('/', ' ').replace('_', ' ').trim();
        StringBuilder name = new StringBuilder();
        for (String word : path.split(" +")) {
            if (word.isEmpty()) continue;
            if (!name.isEmpty()) name.append(' ');
            name.append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
        }
        return name.isEmpty() ? id : name.toString();
    }

    private void create() {
        this.refresh();
        if (this.problem != null) return;
        double x = parse(this.boxX), y = parse(this.boxY), z = parse(this.boxZ);
        // whole numbers mean "that block", so you arrive in the middle of it
        if (x == Math.rint(x)) x += 0.5;
        if (z == Math.rint(z)) z += 0.5;
        lastX = this.textX;
        lastY = this.textY;
        lastZ = this.textZ;
        lastWayBack = this.wayBack;
        Network.sendToServer(new CreatePortalPacket(this.dimensions.get(this.selected).id(), x, y, z, this.wayBack));
        this.onClose();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 257 || event.key() == 335) { // Enter
            this.create();
            return true;
        }
        return super.keyPressed(event);
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, this.left, this.top, 0, 0, WIDTH, HEIGHT, 256, 256);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        this.centered(g, this.title, this.top + 9, GOLD);
        g.text(this.font, Component.literal("X"), this.left + 17, this.top + 30, BLUE, true);
        g.text(this.font, Component.literal("Y"), this.left + 88, this.top + 30, BLUE, true);
        g.text(this.font, Component.literal("Z"), this.left + 159, this.top + 30, BLUE, true);
        this.centered(g, Component.translatable("gui.cosmicwizard.core.dimension"), this.top + 68, BLUE);
        if (this.problem != null) {
            this.centered(g, this.problem, this.top + 162, RED);
        } else {
            DimensionInfo dimension = this.dimensions.get(this.selected);
            this.centered(g, Component.translatable("gui.cosmicwizard.core.info", this.portalSeconds, dimension.minY(), dimension.maxY()), this.top + 162, GREY);
        }
    }

    private void centered(GuiGraphicsExtractor g, Component text, int y, int color) {
        g.text(this.font, text, this.left + (WIDTH - this.font.width(text)) / 2, y, color, true);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
