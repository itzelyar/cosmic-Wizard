package com.cosmicwizard.network;

import com.cosmicwizard.CosmicWizardMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.Channel.VersionTest;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

/**
 * Five messages:
 *  - {@link OpenCorePacket}   server -> client: "open the Star Portal Core menu, these dimensions exist"
 *  - {@link CreatePortalPacket} client -> server: "please open a portal to these coordinates"
 *  - {@link DialogPacket}     server -> client: "the Dark Lord asks you something"
 *  - {@link AnswerPacket}     client -> server: "this is my answer"
 *  - {@link SelectSpellPacket} client -> server: "I want another spell on my Cosmic Staff"
 */
public final class Network {
    private Network() {}

    private static final int PROTOCOL_VERSION = 3;

    public static final SimpleChannel CHANNEL = ChannelBuilder
            .named(CosmicWizardMod.id("main"))
            .clientAcceptedVersions(VersionTest.exact(PROTOCOL_VERSION))
            .serverAcceptedVersions(VersionTest.exact(PROTOCOL_VERSION))
            .networkProtocolVersion(PROTOCOL_VERSION)
            .simpleChannel()
                .play()
                    .serverbound()
                        .addMain(CreatePortalPacket.class, CreatePortalPacket.STREAM_CODEC, CreatePortalPacket::handle)
                        .addMain(SelectSpellPacket.class, SelectSpellPacket.STREAM_CODEC, SelectSpellPacket::handle)
                        .addMain(AnswerPacket.class, AnswerPacket.STREAM_CODEC, AnswerPacket::handle)
                    .clientbound()
                        .addMain(OpenCorePacket.class, OpenCorePacket.STREAM_CODEC, OpenCorePacket::handle)
                        .addMain(DialogPacket.class, DialogPacket.STREAM_CODEC, DialogPacket::handle)
            .build();

    /** Called while the game loads, so the channel exists before anybody connects. */
    public static void init() {
        CosmicWizardMod.LOGGER.debug("Cosmic Wizard network channel ready: {}", CHANNEL.getName());
    }

    public static void sendToServer(Object message) {
        CHANNEL.send(message, PacketDistributor.SERVER.noArg());
    }

    public static void sendToPlayer(ServerPlayer player, Object message) {
        CHANNEL.send(message, PacketDistributor.PLAYER.with(player));
    }
}
