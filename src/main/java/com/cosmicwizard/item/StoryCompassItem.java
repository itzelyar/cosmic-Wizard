package com.cosmicwizard.item;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.DarkLord;
import com.cosmicwizard.entity.StarPortal;
import com.cosmicwizard.portal.PortalTravel;
import com.cosmicwizard.story.KingRealm;
import com.cosmicwizard.story.Story;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The two compasses of the story. The needle uses the same data as a lodestone compass.
 *  - Compass of the Dark Lord: finds his castle in the Nether, and close to it the Dark Lord himself.
 *  - Compass to the King Wizard: right-click opens a star portal to the star road, for you and the Dark Lord. There the
 *    needle shows the way to the King's throne, and right-click brings you home.
 */
public class StoryCompassItem extends Item {
    private static final TagKey<Structure> DARK_CASTLE = TagKey.create(Registries.STRUCTURE, CosmicWizardMod.id("dark_castle"));
    /** How far away it looks for a castle, in chunks. */
    private static final int SEARCH = 100;

    private final boolean toTheKing;

    public StoryCompassItem(Item.Properties properties, boolean toTheKing) {
        super(properties);
        this.toTheKing = toTheKing;
    }

    private static void pointTo(ItemStack stack, ServerLevel level, BlockPos pos) {
        LodestoneTracker now = stack.get(DataComponents.LODESTONE_TRACKER), wanted = new LodestoneTracker(Optional.of(GlobalPos.of(level.dimension(), pos)), false);
        if (!wanted.equals(now)) stack.set(DataComponents.LODESTONE_TRACKER, wanted);
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
        super.inventoryTick(stack, level, entity, slot);
        if (!(entity instanceof ServerPlayer player) || player.tickCount % 40 != 0) return;
        if (this.toTheKing) {
            if (KingRealm.isHere(level)) pointTo(stack, level, BlockPos.containing(KingRealm.THRONE));
            return;
        }
        if (level.dimension() != Level.NETHER) return;
        if (stack.get(DataComponents.LODESTONE_TRACKER) == null) {
            this.search(stack, level, player);
            return;
        }
        List<DarkLord> near = level.getEntitiesOfClass(DarkLord.class, Story.around(player.position(), 96.0));
        if (!near.isEmpty()) pointTo(stack, level, near.get(0).blockPosition());
    }

    /** Looks for the nearest castle of the Dark Lord. */
    private void search(ItemStack stack, ServerLevel level, ServerPlayer player) {
        BlockPos castle = level.findNearestMapStructure(DARK_CASTLE, player.blockPosition(), SEARCH, false);
        if (castle != null) pointTo(stack, level, castle.offset(16, 34, 16));
        else player.sendOverlayMessage(Component.translatable("story.cosmicwizard.compass.not_found"));
    }

    @Override
    public InteractionResult use(Level level, Player who, InteractionHand hand) {
        if (!(who instanceof ServerPlayer player) || !(level instanceof ServerLevel here)) return InteractionResult.SUCCESS;
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(stack)) return InteractionResult.FAIL;
        if (!this.toTheKing) {
            if (here.dimension() == Level.NETHER) this.search(stack, here, player); // maybe another castle is closer now
            else player.sendOverlayMessage(Component.translatable("story.cosmicwizard.compass.wrong_place"));
            player.getCooldowns().addCooldown(stack, 40);
            return InteractionResult.SUCCESS;
        }
        if (KingRealm.isHere(here)) {
            PortalTravel.Destination home = Story.home(player);
            player.sendOverlayMessage(Component.translatable("story.cosmicwizard.compass.home"));
            openInFront(here, player, home.level(), home.pos());
        } else {
            ServerLevel realm = KingRealm.get(here.getServer());
            if (Story.stage(player) < Story.ALLIED || realm == null) {
                player.sendOverlayMessage(Component.translatable(realm == null ? "story.cosmicwizard.compass.closed" : "story.cosmicwizard.compass.nothing"));
                return InteractionResult.SUCCESS;
            }
            Story.rememberHome(player);
            KingRealm.finish(realm);
            DarkLord.leaveWith(here, player);
            boolean lastFight = Story.stage(player) == Story.MET; // the King already waits for you
            if (lastFight) KingRealm.finishArena(realm);
            openInFront(here, player, realm, lastFight ? KingRealm.ARENA_START : KingRealm.ROAD_START);
        }
        player.getCooldowns().addCooldown(stack, 100);
        return InteractionResult.SUCCESS;
    }

    private static void openInFront(ServerLevel here, ServerPlayer player, ServerLevel to, Vec3 target) {
        Vec3 look = Vec3.directionFromRotation(0.0F, player.getYRot()), feet = player.position().add(look.scale(1.3));
        for (double distance = 3.0; distance >= 1.5; distance -= 0.5) {
            Vec3 spot = player.position().add(look.scale(distance));
            if (here.noCollision(new AABB(spot.x - 0.4, spot.y + 0.3, spot.z - 0.4, spot.x + 0.4, spot.y + 2.2, spot.z + 0.4))) {
                feet = spot;
                break;
            }
        }
        StarPortal.open(here, feet, player.getYRot() + 180.0F, 1.1F, to, target, 180.0F, 300).closeAfterUse();
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.cosmicwizard." + (this.toTheKing ? "king_compass" : "dark_lord_compass")).withStyle(s -> s.withColor(this.toTheKing ? 0xE3A8FF : 0xFF8A3A)));
        if (this.toTheKing) tooltip.accept(Component.translatable("tooltip.cosmicwizard.king_compass.back").withStyle(s -> s.withColor(0xAAAAAA)));
    }
}
