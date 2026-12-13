package com.lazystorage.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/**
 * A tab on the left edge of a screen (terminal views, chest items and rules). The open tab is inactive, so it's drawn
 * pressed, but it keeps the normal cursor: since 1.21.9 vanilla shows a "not allowed" cursor over inactive buttons,
 * which reads as an error on a tab that's simply already open.
 */
final class TabButton extends Button.Plain {

    TabButton(int x, int y, Component tooltip, OnPress onPress) {
        super(x, y, 20, 20, Component.empty(), onPress, DEFAULT_NARRATION);
        setTooltip(Tooltip.create(tooltip));
    }

    @Override
    protected void handleCursor(GuiGraphicsExtractor graphics) {
        if (isActive()) {
            super.handleCursor(graphics);
        }
    }
}
