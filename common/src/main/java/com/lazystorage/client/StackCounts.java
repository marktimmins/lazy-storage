package com.lazystorage.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Locale;

/** Big item counts on slots (the terminal grid, and Lazy Chest slots with stack upgrades): "1.2k", drawn sharp. */
public final class StackCounts {

    private StackCounts() {
    }

    /**
     * Draws a stack count in the slot's bottom-right corner. Counts that would overflow the slot are drawn smaller,
     * at a scale of k / guiScale (k a whole number), so each font pixel still lands on whole screen pixels and the
     * text stays sharp at every GUI scale. At GUI scale 1 there is nothing smaller that stays sharp, so long counts
     * are drawn at full size.
     */
    public static void render(GuiGraphicsExtractor graphics, Font font, String text, int x, int y) {
        int width = font.width(text);
        float scale = 1;
        if (width > 16) {
            int guiScale = (int) Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
            int pixelsPerFontPixel = Math.max(1, (int) Math.floor(17.0 * guiScale / width));
            scale = Math.min(1, pixelsPerFontPixel / (float) guiScale);
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(x + 17, y + 17); // above the item, like vanilla's counts
        graphics.pose().scale(scale, scale);
        graphics.text(font, text, -width, -font.lineHeight + 1, 0xFFFFFFFF, true);
        graphics.pose().popMatrix();
    }

    /** Exact up to 9999 (drawn smaller by {@link #render}), then 12k, 123k, 1.2M ... short enough to fit on a slot. */
    public static String compact(long count) {
        if (count < 10_000) {
            return Long.toString(count);
        }
        String[] units = {"k", "M", "B", "T"};
        double value = count;
        int unit = -1;
        while (value >= 1000 && unit < units.length - 1) {
            value /= 1000;
            unit++;
        }
        String number = value < 10 ? String.format(Locale.ROOT, "%.1f", Math.floor(value * 10) / 10) : Long.toString((long) value);
        return number + units[unit];
    }
}
