package com.cosmicwizard.network;

import com.cosmicwizard.entity.DarkLord;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.network.CustomPayloadEvent;

/** Client -> server: the player has picked answer 1 or 2. Everything is checked again in {@link DarkLord#onAnswer}. */
public record AnswerPacket(int entity, int dialog, int option) {
    public static final StreamCodec<RegistryFriendlyByteBuf, AnswerPacket> STREAM_CODEC =
            StreamCodec.ofMember(AnswerPacket::encode, AnswerPacket::decode);

    public static void encode(AnswerPacket message, RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(message.entity);
        buf.writeVarInt(message.dialog);
        buf.writeVarInt(message.option);
    }

    public static AnswerPacket decode(RegistryFriendlyByteBuf buf) {
        return new AnswerPacket(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(AnswerPacket message, CustomPayloadEvent.Context context) {
        ServerPlayer player = context.getSender();
        if (player != null) DarkLord.onAnswer(player, message);
    }
}
