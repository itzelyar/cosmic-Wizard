package com.cosmicwizard.client;

import com.cosmicwizard.network.DialogPacket;
import com.cosmicwizard.network.OpenCorePacket;
import net.minecraft.client.Minecraft;

/** Client-only things that common code asks for. Never touch this class on a dedicated server. */
public final class ClientHooks {
    private ClientHooks() {}

    public static void openCoreScreen(OpenCorePacket message) {
        Minecraft.getInstance().gui.setScreen(new StarPortalScreen(message));
    }

    public static void openDialog(DialogPacket message) {
        Minecraft.getInstance().gui.setScreen(new DialogScreen(message));
    }
}
