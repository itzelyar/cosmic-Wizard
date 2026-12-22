package com.cosmicwizard.item;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.StarPortal;
import com.cosmicwizard.network.CreatePortalPacket;
import com.cosmicwizard.network.Network;
import com.cosmicwizard.network.OpenCorePacket;
import com.cosmicwizard.portal.PortalTravel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The Star Portal Core, dropped by The Cosmic Wizard.
 * Right-click opens a menu (client/StarPortalScreen). The menu sends the coordinates to the server, and
 * {@link #createPortal} checks everything again before it opens the portal.
 */
public class StarPortalCoreItem extends Item {
    public static final int DURABILITY = 100;

    public StarPortalCoreItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel server) {
            List<OpenCorePacket.DimensionInfo> dimensions = new ArrayList<>();
            for (ServerLevel dimension : server.getServer().getAllLevels()) {
                if (PortalTravel.coreMayReach(dimension)) {
                    dimensions.add(new OpenCorePacket.DimensionInfo(dimension.dimension().identifier().toString(), dimension.getMinY(), dimension.getMaxY()));
                }
            }
            Network.sendToPlayer(serverPlayer, new OpenCorePacket(dimensions, Config.CORE_PORTAL_SECONDS.get()));
        }
        return InteractionResult.SUCCESS;
    }

    /** Server side of the "Create Portal" button. A cheating client could send anything, so nothing is taken for granted. */
    public static void createPortal(ServerPlayer player, CreatePortalPacket wish) {
        if (!player.isAlive() || player.isSpectator() || !(player.level() instanceof ServerLevel here)) return;
        InteractionHand hand = player.getMainHandItem().is(CosmicWizardMod.STAR_PORTAL_CORE.get()) ? InteractionHand.MAIN_HAND
                : player.getOffhandItem().is(CosmicWizardMod.STAR_PORTAL_CORE.get()) ? InteractionHand.OFF_HAND : null;
        if (hand == null) {
            say(player, Component.translatable("message.cosmicwizard.core.not_holding"));
            return;
        }
        ItemStack core = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(core)) {
            say(player, Component.translatable("message.cosmicwizard.core.cooldown"));
            return;
        }
        double x = wish.x(), y = wish.y(), z = wish.z();
        ServerLevel to = PortalTravel.dimension(here.getServer(), wish.dimension());
        if (to == null || !PortalTravel.coreMayReach(to)) {
            say(player, Component.translatable("message.cosmicwizard.core.bad_dimension"));
            return;
        }
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || y < to.getMinY() || y > to.getMaxY()
                || Math.abs(x) > 29_999_984.0 || Math.abs(z) > 29_999_984.0
                || !to.getWorldBorder().isWithinBounds(BlockPos.containing(x, y, z))) {
            say(player, Component.translatable("message.cosmicwizard.core.bad_position"));
            return;
        }

        // in front of you, closer if there is a wall
        Vec3 look = Vec3.directionFromRotation(0.0F, player.getYRot());
        Vec3 feet = player.position().add(look.scale(1.3));
        for (double distance = 3.0; distance >= 1.5; distance -= 0.5) {
            Vec3 spot = player.position().add(look.scale(distance));
            if (here.noCollision(new AABB(spot.x - 0.4, spot.y + 0.3, spot.z - 0.4, spot.x + 0.4, spot.y + 2.2, spot.z + 0.4))) {
                feet = spot;
                break;
            }
        }
        int ticks = Config.CORE_PORTAL_SECONDS.get() * 20;
        StarPortal portal = StarPortal.open(here, feet, player.getYRot() + 180.0F, 1.0F, to, new Vec3(x, y, z), player.getYRot(), ticks);
        if (wish.wayBack()) portal.withWayBack(ticks);

        int cooldown = (int) Math.round(Config.CORE_COOLDOWN.get() * 20.0);
        if (cooldown > 0) player.getCooldowns().addCooldown(core, cooldown);
        int cost = Config.CORE_DURABILITY_COST.get();
        if (cost > 0) core.hurtAndBreak(cost, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
    }

    private static void say(ServerPlayer player, Component text) {
        player.sendOverlayMessage(text);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.cosmicwizard.core.use").withStyle(s -> s.withColor(0x9FD4FF)));
        tooltip.accept(Component.translatable("tooltip.cosmicwizard.core.repair").withStyle(s -> s.withColor(0xAAAAAA)));
    }
}
