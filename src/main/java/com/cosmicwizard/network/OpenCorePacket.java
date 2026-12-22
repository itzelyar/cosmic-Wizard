package com.cosmicwizard.network;

import com.cosmicwizard.client.ClientHooks;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraftforge.event.network.CustomPayloadEvent;

import java.util.ArrayList;
import java.util.List;

/** Server -> client: open the Star Portal Core menu. Carries every dimension the core may reach. */
public record OpenCorePacket(List<DimensionInfo> dimensions, int portalSeconds) {
    /** id like "minecraft:the_nether", and the lowest and highest Y you can enter there. */
    public record DimensionInfo(String id, int minY, int maxY) {}

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenCorePacket> STREAM_CODEC =
            StreamCodec.ofMember(OpenCorePacket::encode, OpenCorePacket::decode);

    public static void encode(OpenCorePacket message, RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(message.dimensions.size());
        for (DimensionInfo d : message.dimensions) {
            buf.writeUtf(d.id());
            buf.writeInt(d.minY());
            buf.writeInt(d.maxY());
        }
        buf.writeVarInt(message.portalSeconds);
    }

    public static OpenCorePacket decode(RegistryFriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<DimensionInfo> dimensions = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            dimensions.add(new DimensionInfo(buf.readUtf(), buf.readInt(), buf.readInt()));
        }
        return new OpenCorePacket(dimensions, buf.readVarInt());
    }

    public static void handle(OpenCorePacket message, CustomPayloadEvent.Context context) {
        if (context.isClientSide()) ClientHooks.openCoreScreen(message); // the screen class only exists on clients
    }
}
