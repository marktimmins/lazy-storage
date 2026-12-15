package com.lazystorage.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Vanilla's hovered-slot overlay, for slots that aren't menu slots (the terminal grid, filter slots). */
final class SlotHighlight {
    private static final Identifier FRONT = Identifier.withDefaultNamespace("container/slot_highlight_front");

    private SlotHighlight() {
    }

    /** Draws the overlay over the 16x16 item at (x, y), as vanilla does over a hovered slot. */
    static void front(GuiGraphicsExtractor graphics, int x, int y) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, FRONT, x - 4, y - 4, 24, 24);
    }
}
