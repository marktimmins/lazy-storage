package com.lazystorage.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/**
 * The mod's key bindings, under "Lazy Storage" in Options → Controls → Key Binds (decision 61). Registered by each
 * loader's client entry point.
 */
public final class LazyKeys {

    public static final String CATEGORY = "key.categories.lazystorage";

    /** Sort the open Lazy Chest. Middle mouse button by default (SPEC.md 6.1). */
    public static final KeyMapping SORT = new KeyMapping("key.lazystorage.sort", InputConstants.Type.MOUSE,
            GLFW.GLFW_MOUSE_BUTTON_MIDDLE, CATEGORY);

    private LazyKeys() {
    }

    /** True if the sort key is a mouse button and that's {@code button}. */
    public static boolean sortMatchesMouse(int button) {
        return SORT.matchesMouse(button);
    }

    /** True if the sort key is a keyboard key and that's the one pressed. */
    public static boolean sortMatchesKey(int keyCode, int scanCode) {
        return SORT.matches(keyCode, scanCode);
    }
}
