package com.cosmicwizard.network;

import com.cosmicwizard.client.ClientHooks;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraftforge.event.network.CustomPayloadEvent;

/** Server -> client: this entity (the Dark Lord) asks you question number `dialog`. The texts are in the language file. */
public record DialogPacket(int entity, int dialog) {
    public static final StreamCodec<RegistryFriendlyByteBuf, DialogPacket> STREAM_CODEC =
            StreamCodec.ofMember(DialogPacket::encode, DialogPacket::decode);

    public static void encode(DialogPacket message, RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(message.entity);
        buf.writeVarInt(message.dialog);
    }

    public static DialogPacket decode(RegistryFriendlyByteBuf buf) {
        return new DialogPacket(buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(DialogPacket message, CustomPayloadEvent.Context context) {
        if (context.isClientSide()) ClientHooks.openDialog(message); // the screen class only exists on clients
    }
}
