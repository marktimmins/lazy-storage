package com.lazystorage.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.renderer.Rect2i;

/**
 * Layout of the sort buttons that sit just above a panel's top edge, right-aligned, like the tabs on its left
 * (decision 64): the sort-order toggle (Name / Count / ...), then the sort icon button. Shared by the Lazy Chest
 * screen (Sort, sort rule) and the controller terminal (Sort All, view order), so both look the same.
 */
final class TopButtons {

    static final int HEIGHT = 11;
    static final int ICON_WIDTH = 11;
    static final int LABEL_WIDTH = 37;
    /** Kept in from the panel's right edge, as the left tabs are kept down from its top. */
    private static final int INSET = 4;
    private static final int GAP = 2;

    private TopButtons() {
    }

    static int y(int panelTop) {
        return panelTop - HEIGHT - 1;
    }

    static int iconX(int panelRight) {
        return panelRight - INSET - ICON_WIDTH;
    }

    static int labelX(int panelRight) {
        return iconX(panelRight) - GAP - LABEL_WIDTH;
    }

    /** An extra icon button left of the label (the terminal's expand / collapse all). */
    static int extraIconX(int panelRight) {
        return labelX(panelRight) - GAP - ICON_WIDTH;
    }

    /** The area recipe viewers should keep clear of. */
    static Rect2i area(int panelRight, int panelTop) {
        return new Rect2i(labelX(panelRight), y(panelTop), LABEL_WIDTH + GAP + ICON_WIDTH, HEIGHT);
    }

    /** {@link #area} plus the extra icon button. */
    static Rect2i areaWithExtra(int panelRight, int panelTop) {
        return new Rect2i(extraIconX(panelRight), y(panelTop), ICON_WIDTH + GAP + LABEL_WIDTH + GAP + ICON_WIDTH, HEIGHT);
    }

    /**
     * The 7x5 sort mark (bars getting shorter), centred on an icon button; brighter while hovered, dim while busy.
     * <pre>
     * #######
     * .......
     * #####..
     * .......
     * ###....
     * </pre>
     */
    static void drawSortIcon(GuiGraphicsExtractor graphics, Button button, boolean busy) {
        int x = button.getX() + (button.getWidth() - 7) / 2;
        int y = button.getY() + (button.getHeight() - 5) / 2;
        int color = busy ? 0xFFA0A0A0 : button.isHoveredOrFocused() ? 0xFFFFFFA0 : 0xFFE0E0E0;
        graphics.fill(x, y, x + 7, y + 1, color);
        graphics.fill(x, y + 2, x + 5, y + 3, color);
        graphics.fill(x, y + 4, x + 3, y + 5, color);
    }
}
