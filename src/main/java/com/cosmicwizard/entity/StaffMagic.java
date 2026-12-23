package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModSounds;
import com.cosmicwizard.item.CosmicStaffItem;
import com.cosmicwizard.item.StaffSpell;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;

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
 * his ice, his fireball, his shield, his lightning and his stone Wizards. Numbers: {@link Config}, section cosmic_staff.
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
        private boolean lowerShield;
        private int lungeTicks;
        private Vec3 lungeWay = Vec3.ZERO;
        private int softLanding;
        private final Set<UUID> rammed = new HashSet<>();
    }

    private static final Map<UUID, State> STATES = new HashMap<>();
    /** The stone Wizards that fight for somebody. */
    private static final Map<UUID, Set<StatueWizard>> FRIENDS = new HashMap<>();

    private static State state(Player player) { return STATES.computeIfAbsent(player.getUUID(), id -> new State()); }

    // ------------------------------------------------------------------ who is a friend, who is an enemy

    /** Can magic from this player hurt it at all? Never himself, his pets, his stone Wizards, or players if PvP is off. */
    static boolean mayHurt(Player player, Entity e) {
        if (!e.isAlive() || e == player || e instanceof ArmorStand) return false;
        if (e instanceof StatueMob statue && (statue.isStatue() || statue.isFriendOf(player.getUUID()))) return false;
        if (e instanceof Player other) return !other.isSpectator() && !other.isCreative() && player.canHarmPlayer(other);
        return !e.isAlliedTo(player);
    }

    /** Somebody you want to fight: monsters, and everybody who fights with you. Cows and villagers next to them stay safe. */
    static boolean isFoe(Player player, LivingEntity e) {
        if (!mayHurt(player, e)) return false;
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

    /** staff = the one he uses. Returns how many ticks this spell needs until it is ready again, 0 = nothing happened. */
    public static int cast(ServerLevel level, ServerPlayer player, StaffSpell spell, ItemStack staff) {
        return switch (spell) {
            case ICE -> ice(level, player);
            case FIREBALL -> fireball(level, player);
            case LIGHTNING -> lightning(player);
            case WIZARDS -> wizards(level, player, CosmicStaffItem.wizards(staff));
            case LUNGE -> lunge(level, player);
            case SHIELD -> 0;
        };
    }

    public static void notReady(ServerPlayer player, StaffSpell spell, long ticks) {
        int friends = spell == StaffSpell.WIZARDS ? friends(player) : 0;
        player.sendOverlayMessage(friends > 0 ? Component.translatable("message.cosmicwizard.staff.still_here", friends)
                : Component.translatable("message.cosmicwizard.staff.wait", spell.displayName(), (ticks + 19L) / 20L));
    }

    /** Runs every tick for everybody who has a staff with him. */
    public static void tick(ServerLevel level, ServerPlayer player) {
        State state = STATES.get(player.getUUID());
        long now = level.getGameTime();
        if (state == null || state.lastTick == now) return; // two staffs don't make it faster
        state.lastTick = now;
        if (state.lowerShield) {
            state.lowerShield = false;
            if (player.isUsingItem() && player.getUseItem().is(CosmicWizardMod.COSMIC_STAFF.get())) player.stopUsingItem();
        }
        tickLunge(level, player, state);
        tickLightning(level, player, state, now);
    }

    /** The point where the magic leaves the staff. */
    private static Vec3 tip(ServerPlayer player) {
        Vec3 look = player.getLookAngle(), flat = Magic.flat(look);
        return player.getEyePosition().add(look.scale(0.9)).add(-flat.z * 0.35, -0.2, flat.x * 0.35);
    }

    // ------------------------------------------------------------------ ice

    private static int ice(ServerLevel level, ServerPlayer player) {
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
            victim.hurtServer(level, player.damageSources().playerAttack(player), Config.STAFF_ICE_DAMAGE.get().floatValue());
            // bosses are too strong for the ice, it only hurts them
            if (victim.isAlive() && (victim.canUsePortal(true) || victim instanceof StatueWizard)) {
                IcePrison.spawn(level, victim.position(), victim, Config.ticks(Config.STAFF_ICE_SECONDS)).letHitsThrough();
            }
        }
        return StaffSpell.ICE.cooldown();
    }

    // ------------------------------------------------------------------ the super fireball

    private static int fireball(ServerLevel level, ServerPlayer player) {
        CosmicFireball.shootSuper(level, player, tip(player), player.getLookAngle());
        ModSounds.play(level, player.position(), ModSounds.FIRE_SHOOT, 2.0F, 0.6F);
        return StaffSpell.FIREBALL.cooldown();
    }

    // ------------------------------------------------------------------ lightning, lightning, lightning

    private static int lightning(ServerPlayer player) {
        state(player).boltsLeft = Config.STAFF_LIGHTNING_BOLTS.get();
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

    private static final int LUNGE_TICKS = 9;

    private static int lunge(ServerLevel level, ServerPlayer player) {
        State state = state(player);
        Vec3 look = player.getLookAngle();
        state.lungeWay = new Vec3(look.x, Mth.clamp(look.y, -0.6, 0.6), look.z).normalize();
        state.lungeTicks = LUNGE_TICKS;
        state.softLanding = 50;
        state.rammed.clear();
        raiseShield(level, player); // you ram them with the shield, like he does
        ModSounds.play(level, player.position(), ModSounds.LUNGE_CHARGE, 1.0F, 1.5F);
        ModSounds.play(level, player.position(), ModSounds.FLY, 1.4F, 1.0F);
        return StaffSpell.LUNGE.cooldown();
    }

    static boolean isLunging(Player player) {
        State state = STATES.get(player.getUUID());
        return state != null && state.lungeTicks > 0;
    }

    private static void tickLunge(ServerLevel level, ServerPlayer player, State state) {
        if (state.softLanding > 0) { // you don't get hurt when you land
            state.softLanding--;
            player.resetFallDistance();
        }
        if (state.lungeTicks <= 0) return;
        state.lungeTicks--;
        boolean over = state.lungeTicks == 0;
        Vec3 way = state.lungeWay;
        Magic.drag(player, way.scale(Config.STAFF_LUNGE_SPEED.get() * (over ? 0.25 : 1.0)));
        Vec3 c = player.getBoundingBox().getCenter();
        level.sendParticles(Magic.dust(Magic.GOLD, 1.5F), c.x, c.y, c.z, 10, 0.3, 0.5, 0.3, 0.0);
        level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 2, 0.2, 0.4, 0.2, 0.01);
        AABB path = player.getBoundingBox().inflate(0.9, 0.5, 0.9).expandTowards(way.scale(Config.STAFF_LUNGE_SPEED.get()));
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, path, e -> isFoe(player, e))) {
            if (!state.rammed.add(e.getUUID())) continue; // everybody only once
            Magic.hitAgain(level, e, player.damageSources().playerAttack(player), Config.STAFF_LUNGE_DAMAGE.get());
            if (e.canUsePortal(true) || e instanceof StatueWizard) Magic.knockAway(e, Magic.flat(e.position().subtract(player.position()).add(way)), 1.5, 0.45); // bosses stay where they are
            Vec3 at = e.getBoundingBox().getCenter();
            ModSounds.play(level, at, ModSounds.LUNGE_HIT, 1.4F, 1.0F);
            level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    // ------------------------------------------------------------------ the golden shield

    /** Like his: it blocks everything from all sides until it has taken too much. */
    public static void raiseShield(ServerLevel level, ServerPlayer player) {
        StaffShield.raise(level, player);
    }

    /** What the shield has taken so far, 0 = new, 1 = broken. It repairs itself in about 8 seconds. */
    static float shieldDamage(Player player, long now) {
        State state = state(player);
        double strength = Config.STAFF_SHIELD_STRENGTH.get();
        state.shieldDamage = Math.max(0.0, state.shieldDamage - Math.max(0L, now - state.shieldTime) * strength / 160.0);
        state.shieldTime = now;
        return (float) Mth.clamp(state.shieldDamage / strength, 0.0, 1.0);
    }

    /** Forge tells us that the staff has just blocked something. */
    public static void onBlock(ShieldBlockEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !event.getBlockedWith().is(CosmicWizardMod.COSMIC_STAFF.get())
                || !(player.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        shieldDamage(player, now);
        State state = state(player);
        state.shieldDamage += event.getBlockedDamage();
        boolean broken = shieldDamage(player, now) >= 1.0F;
        StaffShield.hit(level, player, event.getDamageSource().getEntity(), broken);
        if (!broken) return;
        state.shieldDamage = 0.0;
        ItemStack staff = event.getBlockedWith();
        CosmicStaffItem.setCooldown(staff, StaffSpell.SHIELD, now, StaffSpell.SHIELD.cooldown());
        state.lowerShield = true; // not right now, the game is still busy with this hit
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
