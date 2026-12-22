package com.cosmicwizard.client;

import com.cosmicwizard.CosmicWizardMod;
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
        event.registerLayerDefinition(IcePrisonRenderer.IceModel.LAYER, IcePrisonRenderer.IceModel::createBodyLayer);
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(CosmicWizardMod.COSMIC_WIZARD.get(), WizardRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.STAR_PORTAL.get(), StarPortalRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.ICE_PRISON.get(), IcePrisonRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.COSMIC_BLOCK.get(), CosmicBlockRenderer::new);
        event.registerEntityRenderer(CosmicWizardMod.COSMIC_FIREBALL.get(), context ->
                new GlowBallRenderer<CosmicFireball>(context, CosmicWizardMod.id("textures/entity/cosmic_fireball.png"), 0.95F, 0.45F, 4, 0.0F));
        event.registerEntityRenderer(CosmicWizardMod.STAR_BOLT.get(), context ->
                new GlowBallRenderer<StarBolt>(context, CosmicWizardMod.id("textures/entity/star_bolt.png"), 0.5F, 0.22F, 1, 18.0F));
    }
}
