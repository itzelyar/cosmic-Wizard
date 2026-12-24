package com.cosmicwizard.story;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.KingWizard;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.RegisterCommandsEvent;

/**
 * For testing (needs cheats), so you don't have to win five fights first:
 *  /bosses king     the King Wizard visits you
 *  /bosses castle   he pulls you into his castle
 *  /bosses darklord you have lost against the King and get the Compass of the Dark Lord
 *  /bosses help     the Dark Lord helps you, and you get the compass to the King
 *  /bosses reset    the story starts again
 */
public final class BossesCommand {
    private BossesCommand() {}

    private interface Step { void run(ServerPlayer player, ServerLevel level); }

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("bosses").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("king").executes(c -> run(c.getSource(), "king", (player, level) -> {
                    Story.reset(player);
                    Story.setStage(player, Story.CHALLENGED);
                    KingWizard.visit(level, player);
                })))
                .then(Commands.literal("castle").executes(c -> run(c.getSource(), "castle", (player, level) -> Story.skipTheWizards(player))))
                .then(Commands.literal("darklord").executes(c -> run(c.getSource(), "darklord", (player, level) -> {
                    Story.setStage(player, Story.BEATEN);
                    Story.give(player, new ItemStack(CosmicWizardMod.DARK_LORD_COMPASS.get()));
                })))
                .then(Commands.literal("help").executes(c -> run(c.getSource(), "help", (player, level) -> {
                    Story.setStage(player, Story.ALLIED);
                    Story.setWayLine(player, 0);
                    Story.give(player, new ItemStack(CosmicWizardMod.KING_COMPASS.get()));
                })))
                .then(Commands.literal("reset").executes(c -> run(c.getSource(), "reset", (player, level) -> Story.reset(player)))));
    }

    private static int run(CommandSourceStack source, String name, Step step) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (player.level() instanceof ServerLevel level) step.run(player, level);
        source.sendSuccess(() -> Component.literal("The Bosses: " + name), false);
        return 1;
    }
}
