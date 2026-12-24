package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.ModSounds;
import com.cosmicwizard.item.CosmicStaffItem;
import com.cosmicwizard.item.StaffPower;
import com.cosmicwizard.item.StaffSpell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What the spells of the Cosmic Staff do (server). It is the Wizard's own magic, but now it is on your side:
 * his ice, his fireball, his shield, his lightning, his stars and his stone Wizards. Numbers: {@link Config}, section cosmic_staff.
 */
public final class StaffMagic {
    private StaffMagic() {}

    private record Strike(Vec3 pos, long at) {}

    /** What the game remembers about a player with a staff. */
    private static final class State {
        private int boltsLeft;
        private long lastTick;
        private final List<Strike> strikes = new ArrayList<>();
        private double shieldDamage;
        private long shieldTime;
        private boolean shieldUp;
        private long shieldSince, shieldUntil;
        private long lastShieldClick = -100L, lastBlock = -100L, lastHit = -100L;
        private StaffShield shield;     // what you see of it
        private double lungeLeft;       // blocks
        private int lungeTicks, stuckTicks;
        private Vec3 lungeWay = Vec3.ZERO, lungeLast = Vec3.ZERO;
        private boolean softLanding;
        private final Set<UUID> rammed = new HashSet<>();
        private UUID picked;            // the one he holds in the air, or a block
        private long pickedUntil, lastPick = -100L;
        private int slamTicks;          // > 0: on its way into the ground
        private Vec3 slamTo = Vec3.ZERO;
        private BlockPos pickedFrom = BlockPos.ZERO; // where the copy of the block comes from
        private final List<Vec3> stars = new ArrayList<>(); // the ones that are still waiting
        private long nextStar;
        private UUID stepTarget;        // the one you have just teleported behind
        private long stepSince, stepUntil;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();
    /** The stone Wizards that fight for somebody. */
    private static final Map<UUID, Set<StatueWizard>> FRIENDS = new HashMap<>();

    private static State state(Player player) { return STATES.computeIfAbsent(player.getUUID(), id -> new State()); }

    // ------------------------------------------------------------------ who is a friend, who is an enemy

    /** Can magic from this player hurt it at all? Never himself, his pets, his stone Wizards, or players if PvP is off. */
    static boolean mayHurt(Player player, Entity e) {
        if (!e.isAlive() || e == player || e instanceof ArmorStand) return false;
        if (e instanceof StatueMob statue && (!statue.isAwake() || statue.isFriendOf(player.getUUID()))) return false;
        if (e instanceof Player other) return !other.isSpectator() && !other.isCreative() && player.canHarmPlayer(other);
        return !e.isAlliedTo(player);
    }

    /** Somebody you want to fight: monsters, and everybody who fights with you. Cows and villagers next to them stay safe. */
    static boolean isFoe(Player player, LivingEntity e) {
        if (!mayHurt(player, e)) return false;
        if (e instanceof StoryMob) return e instanceof DarkLord lord ? lord.isFighting() : e instanceof DarkSoldier soldier && soldier.isEnemy(); // or your magic would start a fight with your friend
        if (e == player.getLastHurtMob() || e == player.getLastHurtByMob()) return true;
        if (e instanceof Mob mob && mob.getTarget() != null
                && (mob.getTarget() == player || mob.getTarget() instanceof StatueMob statue && statue.isFriendOf(player.getUUID()))) return true;
        return e instanceof Enemy && !(e instanceof NeutralMob); // leaves peaceful endermen alone
    }

    private static List<LivingEntity> foes(ServerLevel level, Player player, Vec3 center, double radius) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius),
                e -> isFoe(player, e) && e.getBoundingBox().getCenter().distanceTo(center) <= radius + e.getBbWidth() * 0.5);
    }

    // ------------------------------------------------------------------ where you look

    /** The first solid block you look at, or the air at the end of the range. */
    private static Vec3 lookPoint(ServerLevel level, ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition();
        return level.clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();
    }

    /** The one you look at. You don't have to aim perfectly. */
    private static LivingEntity lookedAt(ServerLevel level, ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        double reach = lookPoint(level, player, range).distanceTo(eye) + 1.0;
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, eye.add(look.scale(reach))).inflate(3.0), e -> mayHurt(player, e))) {
            Vec3 way = e.getBoundingBox().getCenter().subtract(eye);
            double along = way.dot(look);
            if (along < 0.0 || along > reach + e.getBbWidth()) continue;
            double beside = way.subtract(look.scale(along)).length() - Math.max(e.getBbWidth(), e.getBbHeight()) * 0.5;
            if (beside > 0.5 + along * 0.03) continue;
            double score = along + Math.max(0.0, beside) * 8.0;
            if (score < bestScore) {
                best = e;
                bestScore = score;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ casting

    /** dust = how much Cosmic Dust is in the staff. Returns how many ticks this spell needs until it is ready again, 0 = nothing happened. */
    public static int cast(ServerLevel level, ServerPlayer player, StaffSpell spell, int dust) {
        return switch (spell) {
            case ICE -> ice(level, player, dust);
            case FIREBALL -> fireball(level, player, dust);
            case LIGHTNING -> lightning(player, dust);
            case STARS -> stars(level, player, dust);
            case STEP -> step(level, player);
            case WIZARDS -> wizards(level, player, StaffPower.wizards(dust));
            case LUNGE -> lunge(level, player, dust);
            case PICK_UP -> pickUp(level, player, dust);
            case SHIELD -> shield(level, player, dust);
        };
    }

    /** The game clicks again and again (every 4 ticks) while you hold the button. That must not count as a new click. */
    private static boolean isStillPressed(long now, long lastClick) {
        return now >= lastClick && now - lastClick <= 5L; // now < lastClick: another world
    }

    public static void notReady(ServerPlayer player, StaffSpell spell, long ticks) {
        int friends = spell == StaffSpell.WIZARDS ? friends(player) : 0;
        player.sendOverlayMessage(friends > 0 ? Component.translatable("message.cosmicwizard.staff.still_here", friends)
                : Component.translatable("message.cosmicwizard.staff.wait", spell.displayName(), (ticks + 19L) / 20L));
    }

    /** Runs every tick for everybody who has a staff with him. */
    public static void tick(ServerLevel level, ServerPlayer player, ItemStack staff) {
        State state = STATES.get(player.getUUID());
        long now = level.getGameTime();
        if (state == null || state.lastTick == now) return; // two staffs don't make it faster
        state.lastTick = now;
        boolean hadShield = state.shieldUp;
        if (isShieldUp(player)) showShield(level, player, state); // also after you went through a portal
        else if (hadShield) ModSounds.play(level, player.position(), ModSounds.SHIELD_UP, 0.7F, 0.7F); // its time is over
        tickStars(level, player, state, now);
        tickLunge(level, player, state);
        tickPickUp(level, player, state, now, staff);
        tickLightning(level, player, state, now);
    }

    /** The point where the magic leaves the staff. */
    private static Vec3 tip(ServerPlayer player) {
        Vec3 look = player.getLookAngle(), flat = Magic.flat(look);
        return player.getEyePosition().add(look.scale(0.9)).add(-flat.z * 0.35, -0.2, flat.x * 0.35);
    }

    // ------------------------------------------------------------------ ice

    private static int ice(ServerLevel level, ServerPlayer player, int dust) {
        LivingEntity target = lookedAt(level, player, 26.0);
        Vec3 spot = target != null ? target.position() : Magic.floorUnder(level, lookPoint(level, player, 26.0));
        double radius = Config.STAFF_ICE_RADIUS.get();
        List<LivingEntity> victims = foes(level, player, spot.add(0.0, 0.9, 0.0), radius);
        if (target != null && !victims.contains(target)) victims.add(0, target);
        Vec3 from = tip(player), way = spot.add(0.0, 0.8, 0.0).subtract(from);
        for (double d = 0.0; d < 1.0; d += 0.6 / Math.max(1.0, way.length())) {
            Vec3 p = from.add(way.scale(d));
            level.sendParticles(ParticleTypes.SNOWFLAKE, p.x, p.y, p.z, 2, 0.06, 0.06, 0.06, 0.01);
        }
        Magic.ring(level, spot, radius, Magic.dust(0x7FE0FF, 1.5F), 36);
        ModSounds.play(level, player.position(), ModSounds.ICE_CHARGE, 1.2F, 1.5F);
        if (victims.isEmpty()) {
            IcePrison.spawn(level, spot, null, 0); // only spikes
            return StaffSpell.ICE.cooldown() / 2;
        }
        for (LivingEntity victim : victims) {
            victim.hurtServer(level, player.damageSources().playerAttack(player), (float) StaffPower.iceDamage());
            // bosses are too strong for the ice, it only hurts them
            if (victim.isAlive() && (victim.canUsePortal(true) || victim instanceof StatueWizard)) {
                IcePrison.spawn(level, victim.position(), victim, (int) (StaffPower.iceSeconds(dust) * 20.0)).letHitsThrough();
            }
        }
        return StaffSpell.ICE.cooldown();
    }

    // ------------------------------------------------------------------ the super fireball

    private static int fireball(ServerLevel level, ServerPlayer player, int dust) {
        CosmicFireball.shootSuper(level, player, tip(player), player.getLookAngle(), (float) StaffPower.fireballDamage(dust));
        ModSounds.play(level, player.position(), ModSounds.FIRE_SHOOT, 2.0F, 0.6F);
        return StaffSpell.FIREBALL.cooldown();
    }

    // ------------------------------------------------------------------ lightning, lightning, lightning

    private static int lightning(ServerPlayer player, int dust) {
        state(player).boltsLeft = StaffPower.bolts(dust);
        return StaffSpell.LIGHTNING.cooldown();
    }

    /** The bolts follow the place you look at. Near it they find your enemies on their own. */
    private static void tickLightning(ServerLevel level, ServerPlayer player, State state, long now) {
        if (state.boltsLeft > 0 && now % 3L == 0L) {
            state.boltsLeft--;
            LivingEntity seen = lookedAt(level, player, 40.0);
            Vec3 middle = seen != null ? seen.position() : lookPoint(level, player, 40.0);
            List<LivingEntity> foes = foes(level, player, middle, 7.0);
            Vec3 pos;
            if (seen != null && state.boltsLeft % 2 == 0) pos = seen.position();
            else if (!foes.isEmpty()) pos = foes.get(player.getRandom().nextInt(foes.size())).position();
            else pos = middle.add(player.getRandom().nextDouble() * 5.0 - 2.5, 0.0, player.getRandom().nextDouble() * 5.0 - 2.5);
            pos = Magic.floorUnder(level, pos.add(0.0, 0.5, 0.0), 24);
            state.strikes.add(new Strike(pos, now + 6L));
            Magic.ring(level, pos, 1.8, Magic.dust(Magic.GOLD, 1.3F), 18);
            Vec3 top = tip(player);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, top.x, top.y, top.z, 5, 0.15, 0.15, 0.15, 0.05);
        }
        for (Iterator<Strike> it = state.strikes.iterator(); it.hasNext(); ) {
            Strike strike = it.next();
            if (now < strike.at()) continue;
            it.remove();
            Vec3 p = strike.pos();
            if (p.distanceTo(player.position()) > 80.0) continue; // you are in another place now
            LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (bolt != null) {
                bolt.setVisualOnly(true); // no fire, and it doesn't hurt you
                bolt.setPos(p.x, p.y, p.z);
                level.addFreshEntity(bolt);
            }
            ModSounds.play(level, p, ModSounds.LIGHTNING_STRIKE, 1.2F, 1.2F);
            for (LivingEntity e : foes(level, player, p.add(0.0, 1.0, 0.0), 2.4)) {
                Magic.hitAgain(level, e, player.damageSources().playerAttack(player), Config.STAFF_LIGHTNING_DAMAGE.get());
            }
        }
    }

    // ------------------------------------------------------------------ the lunge

    private static int lunge(ServerLevel level, ServerPlayer player, int dust) {
        State state = state(player);
        state.lungeLeft = StaffPower.lungeBlocks(dust);
        state.lungeTicks = 0;
        state.stuckTicks = 0;
        state.lungeWay = lungeWay(player);
        state.lungeLast = player.position();
        state.softLanding = true;
        state.rammed.clear();
        showShield(level, player, state); // you ram them with the shield, like he does
        ModSounds.play(level, player.position(), ModSounds.LUNGE_CHARGE, 1.0F, 1.5F);
        ModSounds.play(level, player.position(), ModSounds.FLY, 1.4F, 1.0F);
        return StaffSpell.LUNGE.cooldown() + (int) (state.lungeLeft / Config.STAFF_LUNGE_SPEED.get());
    }

    private static Vec3 lungeWay(Player player) {
        Vec3 look = player.getLookAngle();
        return new Vec3(look.x, Mth.clamp(look.y, -0.6, 0.6), look.z).normalize();
    }

    static boolean isLunging(Player player) {
        State state = STATES.get(player.getUUID());
        return state != null && state.lungeLeft > 0.0;
    }

    /** You can steer with the mouse. It ends after its distance, at a wall, or when you sneak. */
    private static void tickLunge(ServerLevel level, ServerPlayer player, State state) {
        if (state.softLanding) { // you don't get hurt when you land
            player.resetFallDistance();
            if (state.lungeLeft <= 0.0 && player.onGround()) state.softLanding = false;
        }
        if (state.lungeLeft <= 0.0) return;
        double speed = Config.STAFF_LUNGE_SPEED.get(), flown = player.position().distanceTo(state.lungeLast);
        state.lungeLast = player.position();
        state.lungeLeft -= flown;
        state.stuckTicks = flown < speed * 0.15 ? state.stuckTicks + 1 : 0;
        state.lungeTicks++;
        // the first ticks don't count: your own computer has to hear about it first
        if (player.isShiftKeyDown() || state.lungeTicks > 8 && state.stuckTicks >= 3) state.lungeLeft = 0.0;
        boolean over = state.lungeLeft <= 0.5;
        if (over) state.lungeLeft = 0.0;
        state.lungeWay = state.lungeWay.scale(0.7).add(lungeWay(player).scale(0.3)).normalize();
        Vec3 way = state.lungeWay;
        Magic.drag(player, way.scale(over ? 0.35 : Math.min(speed, state.lungeLeft)));
        if (over) return;
        Vec3 c = player.getBoundingBox().getCenter();
        level.sendParticles(Magic.dust(Magic.GOLD, 1.5F), c.x, c.y, c.z, 10, 0.3, 0.5, 0.3, 0.0);
        level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 2, 0.2, 0.4, 0.2, 0.01);
        AABB path = player.getBoundingBox().inflate(0.9, 0.5, 0.9).expandTowards(way.scale(speed));
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, path, e -> isFoe(player, e))) {
            if (!state.rammed.add(e.getUUID())) continue; // everybody only once
            Magic.hitAgain(level, e, player.damageSources().playerAttack(player), Config.STAFF_LUNGE_DAMAGE.get());
            if (e.canUsePortal(true) || e instanceof StatueWizard) Magic.knockAway(e, Magic.flat(e.position().subtract(player.position()).add(way)), 1.5, 0.45); // bosses stay where they are
            Vec3 at = e.getBoundingBox().getCenter();
            ModSounds.play(level, at, ModSounds.LUNGE_HIT, 1.4F, 1.0F);
            level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    // ------------------------------------------------------------------ pick up and slam

    /** First click: picks up the one (or the block) you look at. The next click: slams it to the place you look at. */
    private static int pickUp(ServerLevel level, ServerPlayer player, int dust) {
        State state = state(player);
        long now = level.getGameTime();
        boolean stillPressed = isStillPressed(now, state.lastPick);
        state.lastPick = now;
        if (state.picked != null) {
            if (!stillPressed && state.slamTicks == 0) slam(level, player, state, dust);
            return 0; // the cooldown starts when you let go
        }
        LivingEntity target = lookedAt(level, player, 14.0);
        if (target != null && !target.canUsePortal(true) && !(target instanceof StatueWizard)) {
            player.sendOverlayMessage(Component.translatable("message.cosmicwizard.staff.too_strong"));
            return 0;
        }
        if (target != null) {
            state.picked = target.getUUID();
            IcePrison.shatterNear(level, target.position(), 0.6); // you pull it out of the ice
        } else {
            Vec3 at = lookPoint(level, player, 14.0);
            BlockPos pos = BlockPos.containing(at.add(player.getLookAngle().scale(0.02)));
            if (!CosmicBlock.isGood(level, pos, level.getBlockState(pos))) return 0;
            state.pickedFrom = pos;
            state.picked = CosmicBlock.pickUp(level, player, pos, Config.STAFF_BLOCK_DAMAGE.get().floatValue()).getUUID();
        }
        state.pickedUntil = now + Config.ticks(Config.STAFF_HOLD_SECONDS);
        state.slamTicks = 0;
        ModSounds.play(level, player.position(), ModSounds.GRAB_CATCH, 1.4F, 1.2F);
        return 0;
    }

    /** Most of the time the magic ends with the slam. With some luck you still hold it, and the time starts again. */
    private static boolean isLucky(ServerPlayer player, State state, long now, int dust) {
        if (player.getRandom().nextDouble() * 100.0 >= StaffPower.keepPercent(dust)) return false;
        state.pickedUntil = now + Config.ticks(Config.STAFF_HOLD_SECONDS);
        player.sendOverlayMessage(Component.translatable("message.cosmicwizard.staff.still_holding"));
        return true;
    }

    private static void slam(ServerLevel level, ServerPlayer player, State state, int dust) {
        Entity picked = level.getEntity(state.picked);
        if (picked == null) return;
        ModSounds.play(level, player.position(), ModSounds.GRAB_THROW, 1.4F, 1.0F);
        if (picked instanceof CosmicBlock block) { // it flies into your enemy and shatters
            LivingEntity enemy = lookedAt(level, player, 40.0);
            block.launch(enemy != null ? enemy.getBoundingBox().getCenter() : lookPoint(level, player, 40.0), 2.2F);
            state.pickedUntil = 0L;
            if (CosmicBlock.isGood(level, state.pickedFrom, level.getBlockState(state.pickedFrom)) && isLucky(player, state, level.getGameTime(), dust)) { // another copy of it
                state.picked = CosmicBlock.pickUp(level, player, state.pickedFrom, Config.STAFF_BLOCK_DAMAGE.get().floatValue()).getUUID();
            }
            return;
        }
        Vec3 eye = player.getEyePosition(), at = lookPoint(level, player, 24.0);
        // you look into the air? Then straight down
        state.slamTo = at.distanceTo(eye) > 23.5 ? Magic.floorUnder(level, picked.position(), 24) : at;
        state.slamTicks = 1;
    }

    private static void tickPickUp(ServerLevel level, ServerPlayer player, State state, long now, ItemStack staff) {
        if (state.picked == null) return;
        Entity picked = level.getEntity(state.picked);
        ItemStack held = CosmicStaffItem.held(player);
        boolean over = now >= state.pickedUntil && state.slamTicks == 0;
        if (over || held.isEmpty() || !player.isAlive() || picked == null || !picked.isAlive() || picked.distanceTo(player) > 45.0F) {
            state.picked = null;
            state.slamTicks = 0;
            if (picked instanceof CosmicBlock block) block.drop();
            else if (picked != null) picked.resetFallDistance(); // you only let go, that doesn't hurt
            CosmicStaffItem.setCooldown(held.isEmpty() ? staff : held, StaffSpell.PICK_UP, now, StaffSpell.PICK_UP.cooldown());
            return;
        }
        Vec3 middle = picked.getBoundingBox().getCenter(), eye = player.getEyePosition(), look = player.getLookAngle();
        if (now % 2L == 0L) Magic.beam(level, tip(player), middle, 0.7F, (int) (now % 100000L));
        if (picked instanceof Mob mob) IcePrison.calm(mob);
        if (state.slamTicks > 0) {
            tickSlam(level, player, state, (LivingEntity) picked, CosmicStaffItem.dust(held));
            return;
        }
        double far = Math.min(4.0 + picked.getBbWidth() * 0.5, Math.max(1.5, lookPoint(level, player, 6.0).distanceTo(eye) - picked.getBbWidth() * 0.5));
        Vec3 way = eye.add(look.scale(far)).subtract(middle).scale(0.4);
        if (way.length() > 1.4) way = way.normalize().scale(1.4);
        if (picked instanceof CosmicBlock block) block.carry(way);
        else if (picked instanceof LivingEntity victim) Magic.drag(victim, way);
    }

    private static void tickSlam(ServerLevel level, ServerPlayer player, State state, LivingEntity victim, int dust) {
        Vec3 way = state.slamTo.subtract(victim.position());
        boolean there = way.length() < 1.6 + victim.getBbWidth() * 0.5 || victim.horizontalCollision && state.slamTicks > 2 || victim.onGround() && state.slamTicks > 3;
        if (!there && ++state.slamTicks < 16) {
            Magic.drag(victim, way.normalize().scale(Math.min(2.0, way.length())));
            return;
        }
        state.slamTicks = 0;
        Vec3 at = victim.position();
        Magic.drag(victim, new Vec3(0.0, 0.3, 0.0));
        double damage = Config.STAFF_SLAM_DAMAGE.get();
        for (LivingEntity e : foes(level, player, at, 3.0)) {
            if (e != victim) Magic.hitAgain(level, e, player.damageSources().playerAttack(player), damage * 0.5);
        }
        Magic.hitAgain(level, victim, player.damageSources().playerAttack(player), damage);
        if (!victim.isAlive() || !isLucky(player, state, level.getGameTime(), dust)) state.pickedUntil = 0L; // the magic ends, see tickPickUp
        ModSounds.play(level, at, ModSounds.GRAB_SLAM, 1.8F, 1.0F);
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.3, at.z, 2, 0.4, 0.2, 0.4, 0.0);
        level.sendParticles(ParticleTypes.POOF, at.x, at.y + 0.2, at.z, 20, 0.6, 0.1, 0.6, 0.08);
        Magic.ring(level, at, 1.6, Magic.dust(Magic.GOLD, 1.5F), 22);
    }

    // ------------------------------------------------------------------ the golden shield

    /** Click: the shield is there for a few seconds. Click again: it is gone. It blocks everything from all sides until it has taken too much. */
    private static int shield(ServerLevel level, ServerPlayer player, int dust) {
        State state = state(player);
        long now = level.getGameTime();
        boolean stillPressed = isStillPressed(now, state.lastShieldClick);
        state.lastShieldClick = now;
        if (stillPressed) return 0;
        if (isShieldUp(player)) {
            state.shieldUp = false;
            ModSounds.play(level, player.position(), ModSounds.SHIELD_UP, 0.7F, 0.7F);
            return StaffSpell.SHIELD.cooldown();
        }
        int life = Math.max(1, (int) Math.round(StaffPower.shieldSeconds(dust) * 20.0));
        state.shieldUp = true;
        state.shieldSince = now;
        state.shieldUntil = now + life;
        showShield(level, player, state);
        return life + StaffSpell.SHIELD.cooldown(); // the dark part in the spell bar runs from now on: first the shield, then the rest
    }

    /** For the staff: the next click puts the shield away. */
    public static boolean hasShield(Player player) { return isShieldUp(player); }

    /** Only as long as you hold the staff, and only until its time is over. */
    static boolean isShieldUp(Player player) {
        State state = STATES.get(player.getUUID());
        if (state == null || !state.shieldUp) return false;
        long now = player.level().getGameTime();
        if (!player.isAlive() || CosmicStaffItem.held(player).isEmpty() || now >= state.shieldUntil || now < state.shieldSince) state.shieldUp = false; // now < since: another world
        return state.shieldUp;
    }

    /** Has he just blocked it, with a normal shield or with the golden one? The Wizard is stunned then. */
    static boolean isBlocking(LivingEntity e) {
        if (e.isBlocking()) return true;
        if (!(e instanceof Player player)) return false;
        State state = STATES.get(player.getUUID());
        return state != null && (isShieldUp(player) || e.level().getGameTime() - state.lastBlock <= 1L); // it also counts if this hit has broken it
    }

    private static void showShield(ServerLevel level, ServerPlayer player, State state) {
        if (state.shield == null || state.shield.isRemoved() || state.shield.level() != level) state.shield = StaffShield.raise(level, player);
    }

    /** What the shield has taken so far, 0 = new, 1 = broken. If nothing hits it for 4 seconds, it repairs itself (in about 8 seconds). */
    static float shieldDamage(Player player, long now) {
        State state = state(player);
        double strength = Config.STAFF_SHIELD_STRENGTH.get();
        state.shieldDamage = Math.max(0.0, state.shieldDamage - Math.max(0L, now - Math.max(state.shieldTime, state.lastHit + 80L)) * strength / 160.0);
        state.shieldTime = now;
        return (float) Mth.clamp(state.shieldDamage / strength, 0.0, 1.0);
    }

    /** Forge asks us before anybody gets hurt. True = the golden shield stops it. */
    public static boolean onAttack(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level) || player.isCreative() || !isShieldUp(player)) return false;
        // the same things that go through a normal shield: falling, drowning, hunger, /kill...
        if (event.getSource().is(DamageTypeTags.BYPASSES_SHIELD) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        long now = level.getGameTime();
        State state = state(player);
        state.lastBlock = now;
        if (player.invulnerableTime > 10) return true; // like without a shield: not every tick counts
        player.invulnerableTime = 20;
        shieldDamage(player, now);
        state.lastHit = now;
        state.shieldDamage += Math.min(event.getAmount(), StaffPower.shieldPerHit()); // one hit never takes more than its share
        boolean broken = shieldDamage(player, now) >= 0.999F;
        StaffShield.hit(level, player, state.shield, event.getSource().getEntity(), broken);
        if (broken) {
            state.shieldDamage = 0.0;
            state.shieldUp = false;
            CosmicStaffItem.setCooldown(CosmicStaffItem.held(player), StaffSpell.SHIELD, now, StaffSpell.SHIELD.cooldown());
        }
        return true;
    }

    // ------------------------------------------------------------------ the star shower

    /** Small star portals open in a half circle around you, like his, and a star shoots out of every one. */
    private static int stars(ServerLevel level, ServerPlayer player, int dust) {
        State state = state(player);
        int count = StaffPower.stars(dust);
        Vec3 forward = Magic.flat(player.getLookAngle()), side = new Vec3(-forward.z, 0.0, forward.x);
        state.stars.clear();
        for (int i = 0; i < count; i++) {
            double angle = count == 1 ? Math.PI / 2.0 : Math.PI * i / (count - 1.0);
            Vec3 spot = player.position().add(side.scale(Math.cos(angle) * 1.9)).add(0.0, 1.3 + Math.sin(angle) * 1.4, 0.0);
            if (!Magic.isClear(level, player.getEyePosition(), spot, player)) spot = tip(player); // there is a wall
            state.stars.add(spot);
            StarPortal.open(level, spot.add(0.0, -0.54, 0.0), player.getYRot(), 0.36F, null, Vec3.ZERO, 0.0F, STAR_DELAY + i * STAR_PAUSE + 8);
        }
        state.nextStar = level.getGameTime() + STAR_DELAY;
        return StaffSpell.STARS.cooldown();
    }

    private static final int STAR_DELAY = 10, STAR_PAUSE = 4;

    private static void tickStars(ServerLevel level, ServerPlayer player, State state, long now) {
        if (state.stars.isEmpty() || now < state.nextStar && state.nextStar - now <= STAR_DELAY) return;
        Vec3 from = state.stars.remove(0);
        state.nextStar = now + STAR_PAUSE;
        if (!player.isAlive() || from.distanceTo(player.position()) > 32.0) { // you are somewhere else now
            state.stars.clear();
            return;
        }
        LivingEntity target = lookedAt(level, player, 40.0);
        StarBolt.shoot(level, player, from, target != null ? target.getBoundingBox().getCenter() : lookPoint(level, player, 40.0), 1.6F);
        ModSounds.play(level, from, ModSounds.STAR_SHOOT, 1.0F, 1.2F + player.getRandom().nextFloat() * 0.3F);
    }

    // ------------------------------------------------------------------ the star step

    /** You are behind your enemy, and for two seconds your hits on him do twice the damage. */
    private static int step(ServerLevel level, ServerPlayer player) {
        LivingEntity target = lookedAt(level, player, Config.STAFF_STEP_RANGE.get());
        if (target == null) {
            player.sendOverlayMessage(Component.translatable("message.cosmicwizard.staff.no_target"));
            return 0;
        }
        Vec3 spot = behind(level, player, target);
        if (spot == null) {
            player.sendOverlayMessage(Component.translatable("message.cosmicwizard.staff.no_room"));
            return 0;
        }
        State state = state(player);
        Vec3 before = player.getBoundingBox().getCenter(), way = target.getBoundingBox().getCenter().subtract(spot.add(0.0, player.getEyeHeight(), 0.0));
        float xRot = (float) -(Mth.atan2(way.y, Math.sqrt(way.x * way.x + way.z * way.z)) * Mth.RAD_TO_DEG);
        starDust(level, before);
        ModSounds.play(level, before, ModSounds.PORTAL_CLOSE, 0.8F, 1.6F);
        state.lungeLeft = 0.0;
        player.teleport(new TeleportTransition(level, spot, Vec3.ZERO, Magic.yRotOf(way), xRot, TeleportTransition.PLACE_PORTAL_TICKET));
        player.resetFallDistance();
        state.softLanding = true; // he may be flying
        starDust(level, spot.add(0.0, 0.9, 0.0));
        ModSounds.play(level, spot, ModSounds.PORTAL_TRAVEL, 1.0F, 1.6F);
        long now = level.getGameTime();
        state.stepTarget = target.getUUID();
        state.stepSince = now;
        state.stepUntil = now + (long) (Config.STAFF_STEP_SECONDS.get() * 20.0);
        return StaffSpell.STEP.cooldown();
    }

    private static void starDust(ServerLevel level, Vec3 at) {
        level.sendParticles(Magic.dust(0x5AB4FF, 1.5F), at.x, at.y, at.z, 35, 0.3, 0.6, 0.3, 0.0);
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 14, 0.2, 0.5, 0.2, 0.06);
    }

    /** A free place right behind him, or a bit beside it if there is a wall. Null = there is no room at all. */
    private static Vec3 behind(ServerLevel level, ServerPlayer player, LivingEntity target) {
        Vec3 back = Magic.flat(target.getLookAngle()).scale(-1.0);
        if (back.lengthSqr() < 0.5) back = Magic.flat(target.position().subtract(player.position())); // he looks straight up or down
        if (back.lengthSqr() < 0.5) back = new Vec3(1.0, 0.0, 0.0);
        double away = target.getBbWidth() * 0.5 + 1.2, half = player.getBbWidth() * 0.5;
        Vec3 middle = target.getBoundingBox().getCenter();
        for (int angle : new int[] {0, 30, -30, 60, -60, 90, -90, 130, -130, 180}) {
            double a = Math.toRadians(angle), cos = Math.cos(a), sin = Math.sin(a);
            Vec3 beside = target.position().add(new Vec3(back.x * cos - back.z * sin, 0.0, back.x * sin + back.z * cos).scale(away));
            for (double up : new double[] {0.0, 1.0}) { // one block higher on a slope
                Vec3 spot = Magic.floorUnder(level, beside.add(0.0, up, 0.0), 3);
                AABB box = new AABB(spot.x - half, spot.y + 0.01, spot.z - half, spot.x + half, spot.y + player.getBbHeight(), spot.z + half);
                if (level.noCollision(box) && Magic.isClear(level, middle, spot.add(0.0, player.getEyeHeight(), 0.0), target)) return spot;
            }
        }
        return null;
    }

    /** Forge asks us how much damage a hit does. */
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        State state = STATES.get(player.getUUID());
        LivingEntity victim = event.getEntity();
        if (state == null || !victim.getUUID().equals(state.stepTarget) || !(victim.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        if (now < state.stepSince || now > state.stepUntil) return;
        event.setAmount(event.getAmount() * Config.STAFF_STEP_FACTOR.get().floatValue());
        Vec3 at = victim.getBoundingBox().getCenter();
        starDust(level, at);
        ModSounds.play(level, at, ModSounds.LUNGE_HIT, 1.0F, 1.5F);
    }

    // ------------------------------------------------------------------ the stone Wizards

    static void remember(UUID owner, StatueWizard wizard) { FRIENDS.computeIfAbsent(owner, id -> new HashSet<>()).add(wizard); }

    /** How many stone Wizards fight for this player right now. */
    public static int friends(ServerPlayer player) {
        Set<StatueWizard> all = FRIENDS.get(player.getUUID());
        if (all == null) return 0;
        all.removeIf(w -> w.isRemoved() || !w.isAlive() || !(w.level() instanceof ServerLevel there) || there.getServer() != player.level().getServer());
        return all.size();
    }

    private static int wizards(ServerLevel level, ServerPlayer player, int count) {
        int here = friends(player);
        if (here > 0) { // another staff has called them
            player.sendOverlayMessage(Component.translatable("message.cosmicwizard.staff.still_here", here));
            return 0;
        }
        int ticks = StaffSpell.WIZARDS.cooldown() + StatueWizard.ARRIVE_TICKS;
        Vec3 middle = Magic.floorUnder(level, player.position()), from = tip(player);
        for (int i = 0; i < count; i++) {
            StatueWizard wizard = StatueWizard.callFriend(level, StatueWizard.findSpot(level, middle, 2.0, 6.0 + count * 0.12), player, ticks);
            CosmicEnergy.send(level, from, wizard, 22 + i % 4 * 2, 6);
        }
        for (double r = 1.0; r < 7.0; r += 1.5) Magic.ring(level, middle, r, Magic.dust(Magic.GOLD, 1.5F), (int) (12.0 + r * 8.0));
        ModSounds.play(level, player.position(), ModSounds.SOUL_CALL, 1.6F, 1.3F);
        return ticks;
    }
}
