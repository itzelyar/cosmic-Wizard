package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
import com.cosmicwizard.entity.CosmicEnergy;
import com.cosmicwizard.entity.CosmicFireball;
import com.cosmicwizard.entity.StarBolt;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Tells the game how to draw our entities. */
@Mod.EventBusSubscriber(modid = CosmicWizardMod.MODID, value = Dist.CLIENT)
public final class ClientEvents {
    private ClientEvents() {}

    @SubscribeEvent
    public static void onRegisterLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(WizardModel.LAYER, WizardModel::createBodyLayer);
        event.registerLayerDefinition(DarkLordModel.LAYER, DarkLordModel::createBodyLayer);
        event.registerLayerDefinition(SentinelModel.LAYER, SentinelModel::createBodyLayer);
        event.registerLayerDefinition(IcePrisonRenderer.IceModel.LAYER, IcePrisonRenderer.IceModel::createBodyLayer);
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(CosmicWizardMod.COSMIC_WIZARD.get(), WizardRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.STATUE_WIZARD.get(), StatueWizardRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.ROYAL_WIZARD.get(), WizardRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.SENTINEL_KING.get(), SentinelKingRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.DARK_SOLDIER.get(), DarkSoldierRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.SENTINEL.get(), SentinelRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.SOUL_WIZARD.get(), WizardRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.GROUND_SENTINEL.get(), GroundSentinelRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.KING_WIZARD.get(), KingWizardRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.DARK_LORD.get(), DarkLordRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.COSMIC_DUST.get(), CosmicDustRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.SHOCKWAVE.get(), ShockwaveRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.FLYING_WEAPON.get(), FlyingWeaponRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.COSMIC_ENERGY.get(), context ->
                new GlowBallRenderer<CosmicEnergy>(context, CosmicWizardMod.id("textures/entity/cosmic_energy.png"), 0.8F, 0.3F, 4, 6.0F));
        event.registerEntityRenderer(CosmicWizardMod.STAR_PORTAL.get(), StarPortalRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.ICE_PRISON.get(), IcePrisonRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.COSMIC_BLOCK.get(), CosmicBlockRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.COSMIC_FIREBALL.get(), context ->
                new GlowBallRenderer<CosmicFireball>(context, CosmicWizardMod.id("textures/entity/cosmic_fireball.png"), 0.95F, 0.45F, 4, 0.0F) {
                    @Override
                    protected float sizeOf(CosmicFireball ball) { return ball.getSize(); }
                });
        event.registerEntityRenderer(CosmicWizardMod.STAFF_SHIELD.get(), StaffShieldRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.STAR_BOLT.get(), context ->
                new GlowBallRenderer<StarBolt>(context, CosmicWizardMod.id("textures/entity/star_bolt.png"), 0.5F, 0.22F, 1, 18.0F));
    }
}
