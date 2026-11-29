package com.lazystorage.client;

import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.events.ContainerEventHandler;

/**
 * A clicked button keeps keyboard focus, and vanilla draws a focused button highlighted, so it looked stuck pressed
 * after use (playtest). Our screens drop that focus when the mouse is released. Text boxes keep theirs.
 */
final class ButtonFocus {

    private ButtonFocus() {
    }

    static void release(ContainerEventHandler screen) {
        if (screen.getFocused() instanceof AbstractButton) {
            screen.setFocused(null);
        }
    }
}
