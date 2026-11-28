package com.lazystorage.client;

import com.lazystorage.network.LinkHighlightPayload;
import com.lazystorage.network.NetworkContentsPayload;
import com.lazystorage.network.NetworkGroupsPayload;
import com.lazystorage.network.ServerConfigPayload;
import com.lazystorage.network.NetworkMembersPayload;
import com.lazystorage.network.RulesStatePayload;
import com.lazystorage.routing.StorageRulesMenu;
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

    /** The server's settings, so tooltips and menus match it. */
    public static void handleServerConfig(ServerConfigPayload payload) {
        com.lazystorage.config.ServerConfig.applySynced(payload.values());
    }

    public static void handleNetworkGroups(NetworkGroupsPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.player.containerMenu instanceof ControllerMenu menu
                && menu.containerId == payload.containerId()) {
            menu.setClientGroups(payload.groups());
        }
    }

    public static void handleNetworkMembers(NetworkMembersPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.player.containerMenu instanceof ControllerMenu menu
                && menu.containerId == payload.containerId()) {
            menu.setClientMembers(payload.members());
        }
    }

    public static void handleRulesState(RulesStatePayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.player.containerMenu instanceof StorageRulesMenu menu
                && menu.containerId == payload.containerId()) {
            menu.setClientState(payload);
        }
    }
}
