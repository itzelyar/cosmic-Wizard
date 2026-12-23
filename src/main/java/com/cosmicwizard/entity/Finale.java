package com.cosmicwizard.entity;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.ModSounds;
import com.cosmicwizard.portal.PortalTravel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The Wizard's last try to kill you: when he dies, his energy splits up and flies into the statues of his mansion.
 * First the Wizard statues wake up, some seconds later the Sentinel. If there are no statues around (an old mansion,
 * or he was summoned somewhere else), new ones rise out of the ground.
 */
final class Finale {
    private Finale() {}

    private static final double RANGE = 40.0;

    /** from = where he died, center = the middle of his hall. */
    static void begin(ServerLevel level, Vec3 from, Vec3 center) {
        AABB area = new AABB(center, center).inflate(RANGE, 24.0, RANGE);
        List<StatueWizard> wizards = new ArrayList<>(level.getEntitiesOfClass(StatueWizard.class, area, StatueMob::isStatue));
        if (wizards.isEmpty()) wizards.addAll(raiseWizards(level, center));
        Sentinel sentinel = null;
        if (Config.SENTINEL_ENABLED.get()) {
            List<Sentinel> sentinels = level.getEntitiesOfClass(Sentinel.class, area, StatueMob::isStatue);
            sentinel = sentinels.isEmpty() ? raiseSentinel(level, center) : sentinels.get(0);
        }
        if (wizards.isEmpty() && sentinel == null) return;

        ModSounds.play(level, from, ModSounds.ENERGY_SPLIT, 3.0F, 0.7F);
        level.sendParticles(ParticleTypes.END_ROD, from.x, from.y, from.z, 60, 0.3, 0.3, 0.3, 0.3);
        for (ServerPlayer player : level.players()) {
            if (player.position().distanceTo(center) < 64.0) player.sendOverlayMessage(Component.translatable("message.cosmicwizard.finale.wizards"));
        }
        int flight = 56;
        for (StatueWizard wizard : wizards) {
            CosmicEnergy.send(level, from, wizard, flight, 40);
            flight += 9; // one after the other
        }
        if (sentinel != null) CosmicEnergy.send(level, from, sentinel, flight + 30, Config.ticks(Config.SENTINEL_DELAY));
    }

    private static List<StatueWizard> raiseWizards(ServerLevel level, Vec3 center) {
        List<StatueWizard> result = new ArrayList<>();
        int count = Config.STATUE_WIZARDS.get();
        for (int tries = 0; tries < count * 12 && result.size() < count; tries++) {
            Vec3 spot = PortalTravel.spotNear(level, center, 5.0, 11.0, level.getRandom());
            if (spot == null) break;
            boolean free = true;
            for (StatueWizard other : result) free &= Magic.flatDistance(other.position(), spot) > 2.6;
            if (!free) continue;
            StatueWizard wizard = new StatueWizard(CosmicWizardMod.STATUE_WIZARD.get(), level);
            place(level, wizard, spot, center, 2.4, 36);
            result.add(wizard);
        }
        return result;
    }

    private static Sentinel raiseSentinel(ServerLevel level, Vec3 center) {
        Vec3 best = null;
        for (int tries = 0; tries < 40; tries++) {
            Vec3 spot = PortalTravel.spotNear(level, center, 5.0, 14.0, level.getRandom());
            if (spot == null) break;
            if (best == null) best = spot;
            if (Sentinel.fits(level, spot)) {
                best = spot;
                break;
            }
        }
        Sentinel sentinel = new Sentinel(CosmicWizardMod.SENTINEL.get(), level);
        place(level, sentinel, best == null ? center : best, center, 6.6, 70);
        return sentinel;
    }

    private static void place(ServerLevel level, StatueMob statue, Vec3 spot, Vec3 lookAt, double depth, int ticks) {
        float yRot = Magic.yRotOf(lookAt.subtract(spot));
        statue.snapTo(spot.x, spot.y, spot.z, yRot, 0.0F);
        statue.yBodyRot = yRot;
        statue.yHeadRot = yRot;
        statue.turnToStone();
        statue.riseFromTheGround(depth, ticks);
        level.addFreshEntity(statue);
    }
}
