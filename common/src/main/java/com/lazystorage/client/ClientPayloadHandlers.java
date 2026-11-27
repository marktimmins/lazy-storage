package com.lazystorage.client;

import com.lazystorage.network.LinkHighlightPayload;
import com.lazystorage.network.NetworkContentsPayload;
import com.lazystorage.storage.ControllerMenu;
import net.minecraft.client.Minecraft;

/** Client-side handlers for server → client payloads. Called on the client thread by each loader. */
public final class ClientPayloadHandlers {

    private ClientPayloadHandlers() {
    }

    public static void handleLinkHighlight(LinkHighlightPayload payload) {
        LinkHighlights.update(payload);
    }

    public static void handleNetworkContents(NetworkContentsPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.player.containerMenu instanceof ControllerMenu menu
                && menu.containerId == payload.containerId()) {
            menu.setClientContents(payload.entries(), payload.chestCount());
        }
    }
}
