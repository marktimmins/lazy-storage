package com.lazystorage.client;

import com.lazystorage.chest.FrontIcon;
import com.lazystorage.chest.LazyChestMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The Lazy Chest's front icon slot under the tabs (decision 56), drawn the same in the chest screen and its rules
 * tab (decision 96). {@code left} and {@code top} are where the panel's tabs start: the screen's left edge and the
 * top of its panel.
 */
final class FrontIconPanel {

    private static final int PANEL_COLOR = 0xFFC6C6C6;

    private FrontIconPanel() {
    }

    /** Top-left corner of the 16x16 item inside the slot. */
    static int itemX(int left) {
        return left + LazyChestMenu.ICON_X;
    }

    static int itemY(int top) {
        return top + LazyChestMenu.ICON_Y;
    }

    /**
     * A pocket that grows out of the panel's left edge, holding a normal inset slot. It joins the panel (no border
     * between them) and is wider than the tabs above it, so it reads as part of the chest's screen rather than a
     * third tab (a framed box in the tab column looked like the open tab). Drawn after the panel, whose left border
     * it paints over.
     */
    static void draw(GuiGraphicsExtractor graphics, int left, int top, FrontIcon.Mode mode) {
        int x0 = itemX(left) - 5;
        int y0 = itemY(top) - 5;
        int y1 = itemY(top) + 21;
        int join = left + 3; // past the panel's black edge and white highlight
        graphics.fill(x0 + 1, y0 + 1, join, y1 - 1, PANEL_COLOR);
        graphics.fill(x0 + 1, y0 + 1, join, y0 + 3, 0xFFFFFFFF); // top highlight, meets the panel's own
        graphics.fill(x0 + 1, y0 + 1, x0 + 3, y1 - 1, 0xFFFFFFFF); // left highlight
        graphics.fill(x0 + 3, y1 - 3, left + 1, y1 - 1, 0xFF555555); // bottom shade
        graphics.fill(x0 + 2, y1 - 3, x0 + 3, y1 - 2, PANEL_COLOR);
        // Black outline with vanilla's rounded corners, open on the panel side.
        graphics.fill(x0 + 1, y0, left, y0 + 1, 0xFF000000);
        graphics.fill(x0 + 1, y1 - 1, left, y1, 0xFF000000);
        graphics.fill(x0, y0 + 1, x0 + 1, y1 - 1, 0xFF000000);
        graphics.fill(x0 + 1, y0 + 1, x0 + 2, y0 + 2, 0xFF000000);
        graphics.fill(x0 + 1, y1 - 2, x0 + 2, y1 - 1, 0xFF000000);
        int sx = itemX(left) - 1;
        int sy = itemY(top) - 1;
        graphics.fill(sx, sy, sx + 18, sy + 18, 0xFFFFFFFF);
        graphics.fill(sx, sy, sx + 17, sy + 17, 0xFF373737);
        graphics.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xFF8B8B8B);
        if (mode == FrontIcon.Mode.OFF) {
            // A faint cross: the front shows nothing.
            for (int k = 0; k < 8; k++) {
                graphics.fill(sx + 5 + k, sy + 5 + k, sx + 6 + k, sy + 6 + k, 0xFF6B6B6B);
                graphics.fill(sx + 12 - k, sy + 5 + k, sx + 13 - k, sy + 6 + k, 0xFF6B6B6B);
            }
        }
    }

    /** The pocket's screen area, for recipe viewers to keep clear of. */
    static Rect2i area(int left, int top) {
        return new Rect2i(itemX(left) - 5, itemY(top) - 5, left - itemX(left) + 5, 26);
    }

    static boolean isOver(int left, int top, double mouseX, double mouseY) {
        int x = itemX(left) - 1;
        int y = itemY(top) - 1;
        return mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18;
    }

    static List<Component> tooltip(FrontIcon.Mode mode, ItemStack shown) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("lazystorage.gui.icon"));
        lines.add(switch (mode) {
            case AUTO -> Component.translatable("lazystorage.gui.icon.auto").withStyle(ChatFormatting.GRAY);
            case PINNED -> Component.translatable("lazystorage.gui.icon.pinned", shown.getHoverName()).withStyle(ChatFormatting.GRAY);
            case OFF -> Component.translatable("lazystorage.gui.icon.off").withStyle(ChatFormatting.GRAY);
        });
        lines.add(Component.translatable("lazystorage.gui.icon.hint.pin").withStyle(ChatFormatting.DARK_GRAY));
        lines.add(Component.translatable("lazystorage.gui.icon.hint.choose").withStyle(ChatFormatting.DARK_GRAY));
        lines.add(Component.translatable(mode == FrontIcon.Mode.AUTO ? "lazystorage.gui.icon.hint.off"
                : "lazystorage.gui.icon.hint.auto").withStyle(ChatFormatting.DARK_GRAY));
        return lines;
    }
}
