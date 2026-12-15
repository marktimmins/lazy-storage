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
 * The Lazy Chest's front icon slot right of the panel (decisions 56, 96), drawn the same in the chest screen and its rules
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
     * A small raised panel holding a normal inset slot, alone on the right of the panel. (On the left under the
     * tabs, framed or joined to the panel, it read as the open tab.)
     */
    static void draw(GuiGraphicsExtractor graphics, int left, int top, FrontIcon.Mode mode) {
        int x0 = itemX(left) - 3;
        int y0 = itemY(top) - 3;
        int x1 = x0 + 22;
        int y1 = y0 + 22;
        graphics.fill(x0, y0, x1, y1, 0xFF000000);
        graphics.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, 0xFF555555);
        graphics.fill(x0 + 1, y0 + 1, x1 - 2, y1 - 2, 0xFFFFFFFF);
        graphics.fill(x0 + 2, y0 + 2, x1 - 2, y1 - 2, PANEL_COLOR);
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
        return new Rect2i(itemX(left) - 3, itemY(top) - 3, 22, 22);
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
