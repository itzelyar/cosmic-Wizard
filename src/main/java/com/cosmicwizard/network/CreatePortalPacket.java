package com.cosmicwizard.network;

import com.cosmicwizard.item.StarPortalCoreItem;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.network.CustomPayloadEvent;

/**
 * Client -> server: the "Create Portal" button. The server never trusts this: everything is checked again in
 * {@link StarPortalCoreItem#createPortal}.
 */
public record CreatePortalPacket(String dimension, double x, double y, double z, boolean wayBack) {
    public static final StreamCodec<RegistryFriendlyByteBuf, CreatePortalPacket> STREAM_CODEC =
            StreamCodec.ofMember(CreatePortalPacket::encode, CreatePortalPacket::decode);

    public static void encode(CreatePortalPacket message, RegistryFriendlyByteBuf buf) {
        buf.writeUtf(message.dimension);
        buf.writeDouble(message.x);
        buf.writeDouble(message.y);
        buf.writeDouble(message.z);
        buf.writeBoolean(message.wayBack);
    }

    public static CreatePortalPacket decode(RegistryFriendlyByteBuf buf) {
        return new CreatePortalPacket(buf.readUtf(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readBoolean());
    }

    public static void handle(CreatePortalPacket message, CustomPayloadEvent.Context context) {
        ServerPlayer player = context.getSender();
        if (player != null) StarPortalCoreItem.createPortal(player, message);
    }
}
