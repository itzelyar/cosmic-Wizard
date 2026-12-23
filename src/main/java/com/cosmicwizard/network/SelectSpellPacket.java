package com.cosmicwizard.network;

import com.cosmicwizard.item.CosmicStaffItem;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.network.CustomPayloadEvent;

/** Client -> server: Ctrl + mouse wheel with the Cosmic Staff, "I want spell number X". */
public record SelectSpellPacket(int spell) {
    public static final StreamCodec<RegistryFriendlyByteBuf, SelectSpellPacket> STREAM_CODEC =
            StreamCodec.ofMember(SelectSpellPacket::encode, SelectSpellPacket::decode);

    public static void encode(SelectSpellPacket message, RegistryFriendlyByteBuf buf) { buf.writeVarInt(message.spell); }

    public static SelectSpellPacket decode(RegistryFriendlyByteBuf buf) { return new SelectSpellPacket(buf.readVarInt()); }

    public static void handle(SelectSpellPacket message, CustomPayloadEvent.Context context) {
        ServerPlayer player = context.getSender();
        if (player != null) CosmicStaffItem.select(player, message.spell);
    }
}
