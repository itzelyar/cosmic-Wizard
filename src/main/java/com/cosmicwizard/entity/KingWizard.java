package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModDamage;
import com.cosmicwizard.ModSounds;
import com.cosmicwizard.item.CosmicStaffItem;
import com.cosmicwizard.portal.PortalTravel;
import com.cosmicwizard.story.KingRealm;
import com.cosmicwizard.story.Story;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * The King Wizard. He has all the power of his Wizards and more, and right now nothing can hurt him. So this is not a fight
 * yet, he follows a script:
 *
 *  VISIT    comes out of a star portal, tells you to kill more of his Wizards, and leaves
 *  DESTROY  shows you all of his power in his courtyard. You always keep half a heart, then he throws you out
 *  THRONE   sits in his castle
 *  MEETING  the Dark Lord is back. See {@link DarkLord}
 *
 * He is never saved with the world: {@link Story} calls him when he is needed.
 */
public class KingWizard extends StoryMob {
    private static final int VISIT = 0, DESTROY = 1, THRONE = 2, MEETING = 3;

    private int part = THRONE, time;
    private UUID victimId;          // DESTROY: whom he fights, VISIT: whom he talks to
    private Vec3 spot = Vec3.ZERO;  // VISIT: the portal, DESTROY: where he holds you
    private int lost;               // DESTROY: ticks since his victim is gone

    public KingWizard(EntityType<? extends KingWizard> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.noPhysics = true;
        this.setStoryPose(CosmicWizard.POSE_FLOAT);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 1000.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.SCALE, 1.4);
    }

    @Override
    protected int voice() { return 0xE3A8FF; }

    // ------------------------------------------------------------------ calling him

    private static KingWizard create(ServerLevel level, int part, Vec3 at, float yRot) {
        KingWizard king = new KingWizard(CosmicWizardMod.KING_WIZARD.get(), level);
        king.part = part;
        king.snapTo(at.x, at.y, at.z, yRot, 0.0F);
        king.yHeadRot = king.yBodyRot = yRot;
        return king;
    }

    /** He comes out of a portal near this player. */
    public static void visit(ServerLevel level, ServerPlayer player) {
        Vec3 spot = PortalTravel.spotNear(level, player.position(), 5.0, 8.0, player.getRandom());
        if (spot == null) spot = player.position().add(Magic.flat(player.getLookAngle()).scale(4.0));
        KingWizard king = create(level, VISIT, spot, Magic.yRotOf(player.position().subtract(spot)));
        king.spot = spot;
        king.victimId = player.getUUID();
        king.setInvisible(true);
        level.addFreshEntity(king);
    }

    public static boolean isBusyWith(ServerLevel level, ServerPlayer player) {
        return !level.getEntitiesOfClass(KingWizard.class, Story.around(player.position(), 128.0), k -> k.part == DESTROY && player.getUUID().equals(k.victimId)).isEmpty();
    }

    /** He is waiting in front of his throne hall while this player falls into the courtyard. */
    public static void destroy(ServerLevel level, ServerPlayer player) {
        KingWizard king = create(level, DESTROY, KingRealm.KEEP_DOOR, 0.0F);
        king.victimId = player.getUUID();
        level.addFreshEntity(king);
        Story.keepAlive(player, 750);
    }

    public static void sitOnThrone(ServerLevel level) {
        if (!level.getEntitiesOfClass(KingWizard.class, Story.around(KingRealm.THRONE, 12.0), k -> k.part >= THRONE).isEmpty()) return;
        level.addFreshEntity(create(level, THRONE, KingRealm.THRONE, 0.0F));
    }

    // ------------------------------------------------------------------ every tick

    @Override
    protected void tickStory(ServerLevel level) {
        this.setDeltaMovement(Vec3.ZERO);
        this.time++;
        switch (this.part) {
            case VISIT -> this.tickVisit(level);
            case DESTROY -> this.tickDestroy(level);
            case THRONE -> this.tickThrone(level);
            default -> this.tickMeeting(level);
        }
    }

    private void tickVisit(ServerLevel level) {
        ServerPlayer player = this.victim(level);
        if (player != null && this.time < 230) this.turnTo(player.getEyePosition(), 8.0F);
        Vec3 out = Vec3.directionFromRotation(0.0F, this.getYRot());
        if (this.time == 70) {
            StarPortal.open(level, this.spot.subtract(out.scale(1.2)), this.getYRot(), 1.35F, null, Vec3.ZERO, 0.0F, 215);
            this.play(ModSounds.SOUL_APPEAR, 1.0F, 0.8F);
        }
        if (this.time == 92) {
            this.setInvisible(false);
            royalDust(level, this.position().add(0.0, 1.4, 0.0), 60);
            this.play(ModSounds.PORTAL_TRAVEL, 1.2F, 0.7F);
        }
        if (this.time > 92 && this.time <= 112) this.setPos(this.position().add(out.scale(0.07)));
        if (this.time == 115) {
            this.setStoryPose(CosmicWizard.POSE_THROW); // points at you
            this.say("king.visit", 125, Config.KING_WIZARDS.get());
        }
        if (this.time == 240) {
            this.setStoryPose(CosmicWizard.POSE_FLOAT);
            this.setYRot(this.getYRot() + 180.0F);
            this.yHeadRot = this.getYRot();
        }
        if (this.time > 240) this.setPos(this.position().add(out.scale(0.09)));
        if (this.time == 258) {
            royalDust(level, this.position().add(0.0, 1.4, 0.0), 60);
            this.play(ModSounds.PORTAL_TRAVEL, 1.2F, 0.7F);
            this.discard();
        }
    }

    // ------------------------------------------------------------------ you have no chance

    private void tickDestroy(ServerLevel level) {
        ServerPlayer v = this.victim(level);
        if (v == null || v.level() != level || !v.isAlive()) {
            if (++this.lost > 40) this.discard();
            return;
        }
        this.lost = 0;
        if (this.time == 1) Story.keepAlive(v, 750);
        if (this.time < 90 && !v.onGround() && this.time > 20) this.time = 20; // still falling
        Vec3 body = v.getBoundingBox().getCenter(), to = v.position().subtract(this.position());
        this.turnTo(v.getEyePosition(), 20.0F);
        switch (this.time) {
            case 30 -> this.say("king.hello", 65);
            case 96 -> { // 1: behind you
                this.setStoryPose(CosmicWizard.POSE_PUNCH_READY);
                this.jumpTo(level, v.position().subtract(Magic.flat(v.getLookAngle()).scale(2.2)).add(0.0, 0.2, 0.0));
                this.play(ModSounds.PUNCH_CHARGE, 1.2F, 1.2F);
            }
            case 106 -> {
                this.setStoryPose(CosmicWizard.POSE_PUNCH);
                this.beat(level, v, 0.22);
                Magic.knockAway(v, Magic.flat(to), 1.9, 0.6);
                this.play(ModSounds.PUNCH_HIT, 1.6F, 0.8F);
                this.say("king.punch", 40);
            }
            case 128 -> { // 2: the stars of the Cosmic Wizard
                this.jumpTo(level, KingRealm.COURT.add(0.0, 6.0, -9.0));
                this.setStoryPose(CosmicWizard.POSE_STARS);
                this.say("king.stars", 60);
            }
            case 150, 159, 168, 177 -> this.breakArmor(level, v, (this.time - 150) / 9); // one piece after the other
            case 192 -> { // 3: ice and fire
                this.setStoryPose(CosmicWizard.POSE_ICE);
                this.say("king.ice", 60);
                IcePrison.spawn(level, v.position(), v, 45);
            }
            case 214 -> this.setStoryPose(CosmicWizard.POSE_FIRE);
            case 222 -> {
                Vec3 from = this.position().add(0.0, 1.8, 0.0);
                CosmicFireball.shoot(level, this, from, body, 1.5F);
                this.play(ModSounds.FIRE_SHOOT, 1.6F, 0.8F);
            }
            case 238 -> { // 4: a whole storm
                IcePrison.shatterNear(level, v.position(), 4.0);
                this.setStoryPose(CosmicWizard.POSE_SKY);
            }
            case 284 -> { // 5: grabs you, up, and down again
                this.setStoryPose(CosmicWizard.POSE_GRAB);
                this.play(ModSounds.GRAB_CATCH, 1.4F, 0.8F);
            }
            case 306 -> {
                this.setStoryPose(CosmicWizard.POSE_SLAM);
                this.play(ModSounds.GRAB_THROW, 1.4F, 0.8F);
            }
            case 316 -> {
                this.beat(level, v, 0.3);
                Vec3 g = Magic.floorUnder(level, v.position(), 12);
                level.sendParticles(ParticleTypes.EXPLOSION, g.x, g.y + 0.3, g.z, 6, 1.2, 0.2, 1.2, 0.0);
                Magic.ring(level, g, 2.5, ParticleTypes.END_ROD, 30);
                this.play(ModSounds.GRAB_SLAM, 2.0F, 0.7F);
            }
            case 332 -> this.say("king.totems", 55);
            case 330 -> {
                this.setStoryPose(CosmicWizard.POSE_GRAB);
            }
            case 390 -> {
                this.say("king.weak", 45);
            }
            case 436 -> {
                this.say("king.out", 45);
                StarPortal.open(level, v.position().subtract(Magic.flat(this.position().subtract(v.position())).scale(2.5)).subtract(0.0, 1.0, 0.0), this.getYRot() + 180.0F, 1.4F,
                        null, Vec3.ZERO, 0.0F, 50);
            }
            case 460 -> {
                this.setStoryPose(CosmicWizard.POSE_SLAM);
                this.play(ModSounds.GRAB_THROW, 1.6F, 0.7F);
            }
            case 466 -> {
                Story.throwOut(v);
                this.discard();
                return;
            }
            default -> { }
        }
        if (this.time >= 136 && this.time < 184 && this.time % 4 == 0) {
            double a = this.time * 0.9;
            Vec3 from = this.position().add(Math.cos(a) * 2.6, 1.6 + Math.sin(a) * 2.0, 0.4);
            level.sendParticles(ParticleTypes.END_ROD, from.x, from.y, from.z, 6, 0.1, 0.1, 0.1, 0.05);
            StarBolt.shoot(level, this, from, body, 1.5F);
            this.play(ModSounds.STAR_SHOOT, 1.0F, 1.1F + this.random.nextFloat() * 0.3F);
        }
        if (this.time >= 244 && this.time < 280 && this.time % 3 == 0) {
            boolean hit = this.time % 9 == 0;
            Vec3 p = hit ? v.position() : v.position().add(this.random.nextGaussian() * 6.0, 0.0, this.random.nextGaussian() * 6.0);
            strike(level, p);
            if (hit) this.beat(level, v, 0.12);
        }
        if (this.time >= 284 && this.time < 306) this.hold(v, this.position().add(Magic.flat(to).scale(4.0)).add(0.0, (this.time - 284) * 0.16, 0.0), 0.6);
        if (this.time >= 306 && this.time < 316) Magic.drag(v, new Vec3(0.0, -1.6, 0.0));
        if (this.time >= 336 && this.time < 460 && this.time % 3 == 0) this.popTotem(level, v);
        if (this.time >= 330 && this.time < 460) {
            this.jumpCloser(v);
            this.hold(v, this.position().add(Magic.flat(to).scale(3.2)).add(0.0, 1.0, 0.0), 0.4);
        }
        if (this.time >= 460) Magic.drag(v, Magic.flat(to).scale(1.3).add(0.0, 0.1, 0.0));
        if (this.time >= 284 && this.time < 460 && this.time % 2 == 0) {
            Magic.beam(level, this.position().add(0.0, 1.9, 0.0), body, 0.8F, this.time);
        }
    }

    /** Takes this much of your health, no matter what you wear. But never the last half heart. */
    private void beat(ServerLevel level, ServerPlayer v, double part) {
        float want = Math.max(1.0F, v.getHealth() - (float) (v.getMaxHealth() * part));
        Magic.hitAgain(level, v, ModDamage.source(level, ModDamage.KING, this, this), 1.0);
        if (!v.isCreative() && v.getHealth() > want) v.setHealth(want);
        Vec3 c = v.getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 25, 0.4, 0.5, 0.4, 0.4);
        royalDust(level, c, 20);
    }

    /** Your armor really breaks. An elytra is no armor. */
    private void breakArmor(ServerLevel level, ServerPlayer v, int piece) {
        if (!Config.KING_BREAKS_ARMOR.get() || v.isCreative()) return;
        EquipmentSlot slot = LostArmor.SLOTS[piece];
        ItemStack stack = v.getItemBySlot(slot);
        if (stack.isEmpty() || stack.is(Items.ELYTRA)) return;
        level.broadcastEntityEvent(v, (byte) (49 + piece)); // the normal sound and the pieces of a broken helmet, chestplate...
        v.setItemSlot(slot, ItemStack.EMPTY);
        Vec3 c = v.getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 30, 0.4, 0.6, 0.4, 0.5);
        this.play(ModSounds.SHIELD_SHATTER, 1.6F, 0.8F + piece * 0.1F);
        if (piece == 0) this.say("king.armor", 50);
    }

    /** One totem after the other, no matter where you have them. */
    private void popTotem(ServerLevel level, ServerPlayer v) {
        if (!Config.KING_BREAKS_ARMOR.get() || v.isCreative()) return;
        ItemStack totem = v.getOffhandItem().is(Items.TOTEM_OF_UNDYING) ? v.getOffhandItem() : ItemStack.EMPTY;
        for (int i = 0; i < v.getInventory().getContainerSize() && totem.isEmpty(); i++) {
            if (v.getInventory().getItem(i).is(Items.TOTEM_OF_UNDYING)) totem = v.getInventory().getItem(i);
        }
        if (totem.isEmpty()) return;
        level.broadcastEntityEvent(v, (byte) 35); // the picture and the sound of a totem
        totem.shrink(1);
    }

    private void jumpTo(ServerLevel level, Vec3 place) {
        royalDust(level, this.position().add(0.0, 1.4, 0.0), 40);
        this.setPos(place.x, place.y, place.z);
        royalDust(level, place.add(0.0, 1.4, 0.0), 40);
        this.play(ModSounds.PORTAL_TRAVEL, 0.8F, 0.8F);
    }

    /** He floats down to the ground in front of you. */
    private void jumpCloser(ServerPlayer v) {
        Vec3 want = KingRealm.COURT.add(0.0, 0.3, -5.0), way = want.subtract(this.position());
        this.setPos(this.position().add(way.length() < 0.5 ? way : way.normalize().scale(0.5)));
    }

    private void hold(ServerPlayer v, Vec3 place, double speed) {
        Vec3 way = place.subtract(v.position());
        Magic.drag(v, way.length() > speed ? way.normalize().scale(speed) : way);
    }

    private static void strike(ServerLevel level, Vec3 p) {
        LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (bolt != null) {
            bolt.setVisualOnly(true);
            bolt.setPos(p.x, p.y, p.z);
            level.addFreshEntity(bolt);
        }
        ModSounds.play(level, p, ModSounds.LIGHTNING_STRIKE, 1.2F, 1.0F);
    }

    static void royalDust(ServerLevel level, Vec3 c, int count) {
        level.sendParticles(Magic.dust(0xB04CFF, 1.6F), c.x, c.y, c.z, count, 0.5, 0.9, 0.5, 0.0);
        level.sendParticles(Magic.dust(Magic.GOLD, 1.3F), c.x, c.y, c.z, count / 2, 0.5, 0.9, 0.5, 0.0);
    }

    private ServerPlayer victim(ServerLevel level) {
        return this.victimId != null && level.getEntity(this.victimId) instanceof ServerPlayer player ? player : null;
    }

    // ------------------------------------------------------------------ in his castle

    private void tickThrone(ServerLevel level) {
        this.setPos(KingRealm.THRONE.x, KingRealm.THRONE.y + Math.sin(this.time * 0.05) * 0.06, KingRealm.THRONE.z);
        ServerPlayer near = this.nearest(level, 40.0);
        if (near != null) this.turnTo(near.getEyePosition(), 4.0F);
        this.setStoryPose(CosmicWizard.POSE_FLOAT);
        if (this.time % 10 != 0) return;
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || Story.stage(player) != Story.ALLIED || player.getZ() > KingRealm.HALL_Z || player.distanceTo(this) > 24.0F) continue;
            DarkLord lord = DarkLord.companionOf(level, player);
            if (lord == null) continue;
            this.victimId = player.getUUID();
            lord.meetTheKing();
            this.part = MEETING;
            this.time = 0;
            return;
        }
    }

    private void tickMeeting(ServerLevel level) {
        ServerPlayer player = this.victim(level);
        DarkLord lord = player == null ? null : DarkLord.companionOf(level, player);
        if (lord == null || player.distanceTo(this) > 90.0F) { // they left. It starts again when they come back
            this.part = THRONE;
            this.time = 0;
            return;
        }
        this.turnTo(lord.getEyePosition(), 6.0F);
        switch (this.time) {
            case 20 -> {
                this.setStoryPose(CosmicWizard.POSE_THROW);
                this.say("meet.1", 75);
                this.play(ModSounds.SOUL_APPEAR, 0.8F, 0.9F);
            }
            case 100 -> lord.say("meet.2", 80);
            case 185 -> this.say("meet.3", 85);
            case 275 -> {
                this.setStoryPose(CosmicWizard.POSE_FLOAT);
                lord.threaten();
                lord.say("meet.4", 80);
            }
            case 360 -> {
                this.setStoryPose(CosmicWizard.POSE_LAST_STAND);
                this.play(ModSounds.LAST_STAND, 1.6F, 0.8F);
                this.say("meet.5", 80);
            }
            case 385 -> {
                Vec3 c = this.position().add(0.0, 1.6, 0.0);
                level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 160, 0.6, 0.8, 0.6, 0.5);
                royalDust(level, c, 120);
                for (int i = 0; i < 6; i++) strike(level, KingRealm.THRONE.add(i % 2 == 0 ? -6.0 : 6.0, -3.0, 3.0 + i / 2 * 6.0));
            }
            case 455 -> {
                for (ServerPlayer p : level.players()) {
                    if (p.distanceTo(this) > 90.0F || Story.stage(p) < Story.ALLIED) continue;
                    Story.setStage(p, Story.MET);
                }
                this.say("meet.6", 70);
                KingRealm.startBuilding(level.getServer());
            }
            case 500 -> { // a star opens below everybody
                for (ServerPlayer p : level.players()) {
                    if (p.distanceTo(this) < 90.0F && Story.stage(p) == Story.MET) StarPortal.openOnTheGround(level, p.position().add(0.0, 0.05, 0.0), 1.5F, 70);
                }
                this.play(ModSounds.PORTAL_OPEN, 2.0F, 0.6F);
            }
            case 545 -> {
                for (ServerPlayer p : List.copyOf(level.players())) {
                    if (p.distanceTo(this) < 90.0F && Story.stage(p) == Story.MET) Story.toTheArena(p);
                }
                this.discard();
                return;
            }
            default -> { }
        }
        if (this.time > 360 && this.time < 455) this.setPos(this.getX(), Math.min(KingRealm.THRONE.y + 2.0, this.getY() + 0.05), this.getZ());
    }

    // ------------------------------------------------------------------ nothing hurts him

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, amount); // /kill and the void
        if (!this.isInvisible() && source.getEntity() instanceof ServerPlayer player) {
            boolean magic = !CosmicStaffItem.held(player).isEmpty() || source.getDirectEntity() != player;
            this.sayTo(player, magic ? "king.magic" : "king.immune");
            Vec3 c = this.getBoundingBox().getCenter();
            level.sendParticles(Magic.dust(Magic.GOLD, 1.2F), c.x, c.y, c.z, 14, 0.5, 0.8, 0.5, 0.0);
            this.play(ModSounds.SHIELD_HIT, 0.8F, 0.7F);
        }
        return false;
    }

    /** Everything he does here is a script, so there is nothing to keep. */
    @Override
    protected void dropAllDeathLoot(ServerLevel level, DamageSource source) {}

    static List<KingWizard> near(ServerLevel level, Vec3 place, double range) {
        return level.getEntitiesOfClass(KingWizard.class, Story.around(place, range));
    }
}
