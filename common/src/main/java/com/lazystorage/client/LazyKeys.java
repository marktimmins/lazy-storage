package com.lazystorage.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * The mod's key bindings, under "Lazy Storage" in Options → Controls → Key Binds (decision 61). Registered by each
 * loader's client entry point.
 */
public final class LazyKeys {

    public static final String CATEGORY = "key.categories.lazystorage";

    /**
     * Sort the open Lazy Chest. Unbound by default, and then the middle mouse button sorts (decision 61). It isn't
     * bound to middle-click itself: on Fabric, vanilla keeps one mapping per key, so it would take middle-click away
     * from Pick Block in the world.
     */
    public static final KeyMapping SORT = new KeyMapping("key.lazystorage.sort", InputConstants.UNKNOWN.getValue(), CATEGORY);

    private LazyKeys() {
    }

    /** True if {@code button} sorts: the bound mouse button, or the middle button while the key is unbound. */
    public static boolean sortMatchesMouse(int button) {
        return SORT.isUnbound() ? button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE : SORT.matchesMouse(button);
    }

    /** The sort key's name for tooltips ("Middle Button" while unbound). */
    public static Component sortKeyName() {
        return SORT.isUnbound() ? InputConstants.Type.MOUSE.getOrCreate(GLFW.GLFW_MOUSE_BUTTON_MIDDLE).getDisplayName()
                : SORT.getTranslatedKeyMessage();
    }

    /** True if the sort key is a keyboard key and that's the one pressed. */
    public static boolean sortMatchesKey(int keyCode, int scanCode) {
        return SORT.matches(keyCode, scanCode);
    }
}
