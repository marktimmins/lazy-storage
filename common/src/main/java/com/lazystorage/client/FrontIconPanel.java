package com.lazystorage.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.lazystorage.chest.FrontIcon;
import com.lazystorage.chest.LazyChestMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The Lazy Chest's front icon slot under the tabs (decisions 56, 96), drawn the same in the chest screen and its rules
 * tab (decision 96). {@code left} and {@code top} are where the panel's tabs start: the screen's left edge and the
 * top of its panel.
 */
final class FrontIconPanel {

    /** The chest's planks, from the texture itself so resource packs apply. */
    private static final ResourceLocation PLANKS = ResourceLocation.withDefaultNamespace("textures/block/birch_planks.png");
    /** Width and height of the little chest front. */
    private static final int SIZE = 24;
    // Colours from scripts/gen_textures.py (WOOD, IRON, FRAME_BACK), so it matches the block.
    private static final int WOOD_DARK = 0xFF4A311D;
    private static final int WOOD_MID = 0xFF6A4729;
    private static final int WOOD_LIGHT = 0xFF86603A;
    private static final int IRON_LIGHT = 0xFFC4C4C4;
    private static final int IRON_DARK = 0xFF5A5A5A;
    private static final int IRON_CORNER = 0xFF2A2A2A;
    private static final int BACKDROP = 0xFF33271E;
    private static final int BACKDROP_SHADOW = 0xFF231A14;
    /** CORNER_GREY levels of the top-left bracket; -1 is see-through. */
    private static final int[][] BRACKET = {
            {0x34, 0xA2, 0xD6, 0xD6},
            {0xA2, 0xFF, 0xD6, 0xA2},
            {0xD6, 0xD6, 0x6C, -1},
            {0xD6, 0xA2, -1, -1},
    };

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
     * A small Lazy Chest front holding the slot, so it reads as "what the chest shows" rather than a tab: the chest's
     * planks in its dye colour, its wooden frame, corner brackets in its stack tier's colour, and the front icon's
     * iron frame and dark backdrop around the full-size item. {@code look} is {@link FrontIcon#look}.
     */
    static void draw(GuiGraphics graphics, int left, int top, FrontIcon.Mode mode, int look) {
        int x0 = itemX(left) - 4;
        int y0 = itemY(top) - 4;
        int x1 = x0 + SIZE;
        int y1 = y0 + SIZE;
        // Planks, tiled at 1:1 like the block's own pixels, tinted like the block.
        int tint = FrontIcon.lookColor(look).tint();
        RenderSystem.setShaderColor(((tint >> 16) & 0xFF) / 255.0F, ((tint >> 8) & 0xFF) / 255.0F, (tint & 0xFF) / 255.0F, 1.0F);
        for (int y = y0; y < y1; y += 16) {
            for (int x = x0; x < x1; x += 16) {
                graphics.blit(PLANKS, x, y, 0.0F, 0.0F, Math.min(16, x1 - x), Math.min(16, y1 - y), 16, 16);
            }
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        frame(graphics, x0, y0, x1, y1);
        int corner = LazyStorageClient.cornerTint(FrontIcon.lookTier(look));
        bracket(graphics, x0, y0, 1, 1, corner);
        bracket(graphics, x1 - 1, y0, -1, 1, corner);
        bracket(graphics, x0, y1 - 1, 1, -1, corner);
        bracket(graphics, x1 - 1, y1 - 1, -1, -1, corner);
        // The front icon's iron frame around a dark backdrop, the item at full size inside.
        int sx = itemX(left) - 1;
        int sy = itemY(top) - 1;
        graphics.fill(sx, sy, sx + 18, sy + 1, IRON_LIGHT);
        graphics.fill(sx, sy, sx + 1, sy + 18, IRON_LIGHT);
        graphics.fill(sx, sy + 17, sx + 18, sy + 18, IRON_DARK);
        graphics.fill(sx + 17, sy, sx + 18, sy + 18, IRON_DARK);
        for (int[] c : new int[][]{{sx, sy}, {sx + 17, sy}, {sx, sy + 17}, {sx + 17, sy + 17}}) {
            graphics.fill(c[0], c[1], c[0] + 1, c[1] + 1, IRON_CORNER);
        }
        graphics.fill(sx + 1, sy + 1, sx + 17, sy + 17, BACKDROP);
        graphics.fill(sx + 1, sy + 1, sx + 17, sy + 2, BACKDROP_SHADOW);
        graphics.fill(sx + 1, sy + 1, sx + 2, sy + 17, BACKDROP_SHADOW);
        if (mode == FrontIcon.Mode.OFF) {
            // A faint cross: the front shows nothing.
            for (int k = 0; k < 8; k++) {
                graphics.fill(sx + 5 + k, sy + 5 + k, sx + 6 + k, sy + 6 + k, 0xFF5A4636);
                graphics.fill(sx + 12 - k, sy + 5 + k, sx + 13 - k, sy + 6 + k, 0xFF5A4636);
            }
        }
    }

    /** The chest's wooden frame overlay (gen_textures.py {@code chest_frame}), drawn 1:1 around the box. */
    private static void frame(GuiGraphics graphics, int x0, int y0, int x1, int y1) {
        outline(graphics, x0, y0, x1, y1, WOOD_DARK);
        outline(graphics, x0 + 1, y0 + 1, x1 - 1, y1 - 1, WOOD_MID);
        graphics.fill(x0 + 2, y0 + 1, x1 - 2, y0 + 2, WOOD_LIGHT);
        graphics.fill(x0 + 1, y0 + 2, x0 + 2, y1 - 2, WOOD_LIGHT);
    }

    private static void outline(GuiGraphics graphics, int x0, int y0, int x1, int y1, int color) {
        graphics.fill(x0, y0, x1, y0 + 1, color);
        graphics.fill(x0, y1 - 1, x1, y1, color);
        graphics.fill(x0, y0 + 1, x0 + 1, y1 - 1, color);
        graphics.fill(x1 - 1, y0 + 1, x1, y1 - 1, color);
    }

    /** One corner bracket (gen_textures.py {@code BRACKET}), mirrored by {@code dx}/{@code dy}, tinted like the block's. */
    private static void bracket(GuiGraphics graphics, int x, int y, int dx, int dy, int tint) {
        for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 4; col++) {
                int grey = BRACKET[row][col];
                if (grey >= 0) {
                    int px = x + col * dx;
                    int py = y + row * dy;
                    graphics.fill(px, py, px + 1, py + 1, multiply(grey, tint));
                }
            }
        }
    }

    private static int multiply(int grey, int tint) {
        int r = ((tint >> 16) & 0xFF) * grey / 255;
        int g = ((tint >> 8) & 0xFF) * grey / 255;
        int b = (tint & 0xFF) * grey / 255;
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    /** The slot's screen area, for recipe viewers to keep clear of. */
    static Rect2i area(int left, int top) {
        return new Rect2i(itemX(left) - 4, itemY(top) - 4, SIZE, SIZE);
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
