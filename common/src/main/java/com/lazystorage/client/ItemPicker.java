package com.lazystorage.client;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.input.KeyEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * A popup to choose any item: a search box over a 9-wide grid of every item, in creative-inventory order. Used by
 * the rules editor (empty filter slot) and the Lazy Chest screen (front icon slot). The owning screen positions it
 * with {@link #setBounds}, adds {@link #search()} as a child widget, and forwards input while it {@link #isOpen()}.
 */
public final class ItemPicker {

    public static final int COLUMNS = 9;
    private static final int PANEL_COLOR = 0xFFC6C6C6;

    /** What a pick does. {@code keepOpen} is true when the player shift-clicked (to pick several). */
    public interface Listener {
        /** Returns whether the picker should stay open. */
        boolean picked(Item item, boolean keepOpen);
    }

    private final Font font;
    private final Component pickHint;
    private final Listener listener;
    private EditBox search;
    private boolean open;
    private int scroll;
    private int left;
    private int top;
    private int right;
    private int bottom;
    private int gridLeft;
    @Nullable
    private List<Item> allItems;
    private List<Item> shown = List.of();

    public ItemPicker(Font font, Component pickHint, Listener listener) {
        this.font = font;
        this.pickHint = pickHint;
        this.listener = listener;
    }

    /**
     * Places the popup (screen coordinates; right and bottom exclusive). The item grid starts at {@code gridLeft},
     * so it can line up with the screen's own slots. Creates a new search box, keeping the typed text.
     */
    public EditBox setBounds(int left, int top, int right, int bottom, int gridLeft) {
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
        this.gridLeft = gridLeft;
        String text = search == null ? "" : search.getValue();
        search = new EditBox(font, left + 3, top + 3, right - left - 6, 12, Component.translatable("lazystorage.gui.search"));
        search.setHint(Component.translatable("lazystorage.gui.rules.item_search").withStyle(ChatFormatting.DARK_GRAY));
        search.setValue(text);
        search.setResponder(s -> refresh());
        // Registered as a screen widget, so it must be hidden while closed: otherwise it sits invisibly over the
        // slots under it and swallows their clicks.
        search.visible = open;
        return search;
    }

    public EditBox search() {
        return search;
    }

    public boolean isOpen() {
        return open;
    }

    public void open() {
        open = true;
        search.visible = true;
        search.setValue("");
        refresh();
    }

    public void close() {
        open = false;
        search.setFocused(false);
        search.visible = false;
    }

    public boolean isOver(double mouseX, double mouseY) {
        return open && mouseX >= left && mouseX < right && mouseY >= top && mouseY < bottom;
    }

    // ---- layout -----------------------------------------------------------------------------------------------

    private int gridTop() {
        return top + 18;
    }

    private int rows() {
        return Math.max(1, (bottom - gridTop() - 1) / 18);
    }

    private int maxScroll() {
        return Math.max(0, (shown.size() + COLUMNS - 1) / COLUMNS - rows());
    }

    private int indexAt(double mouseX, double mouseY) {
        int x = (int) Math.floor(mouseX - gridLeft + 1);
        int y = (int) Math.floor(mouseY - gridTop() + 1);
        if (x < 0 || y < 0 || x >= COLUMNS * 18 || y >= rows() * 18) {
            return -1;
        }
        int index = (scroll + y / 18) * COLUMNS + x / 18;
        return index < shown.size() ? index : -1;
    }

    // ---- rendering --------------------------------------------------------------------------------------------

    /** A raised panel in the usual GUI grey with a dark outline, so it reads as a popup. */
    public static void drawPanel(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom) {
        graphics.fill(left - 1, top - 1, right + 1, bottom + 1, 0xFF000000);
        graphics.fill(left, top, right, bottom, 0xFFFFFFFF);
        graphics.fill(left + 1, top + 1, right, bottom, 0xFF555555);
        graphics.fill(left + 1, top + 1, right - 1, bottom - 1, PANEL_COLOR);
    }

    /**
     * Draws the popup above everything, with the hovered item's tooltip. It starts a new GUI stratum, so it lands
     * over the slots and their stack counts (since 1.21.6 the GUI has no z heights; later strata draw on top).
     */
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (!open) {
            return;
        }
        graphics.nextStratum(); // over the slots and their counts
        graphics.pose().pushMatrix();
        drawPanel(graphics, left, top, right, bottom);
        renderContents(graphics, mouseX, mouseY, partialTick);
        graphics.pose().popMatrix();
    }

    /** The search box and grid only (for a screen that draws its own panel). */
    public void renderContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        search.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int hovered = indexAt(mouseX, mouseY);
        // Every visible cell is drawn as a slot, filled or not, so the picker looks like an inventory.
        for (int cell = 0; cell < rows() * COLUMNS; cell++) {
            int index = scroll * COLUMNS + cell;
            int x = gridLeft + (cell % COLUMNS) * 18;
            int y = gridTop() + (cell / COLUMNS) * 18;
            drawSlot(graphics, x, y);
            if (index >= shown.size()) {
                continue;
            }
            graphics.item(new ItemStack(shown.get(index)), x, y);
            if (index == hovered) {
                graphics.fill(x, y, x + 16, y + 16, 0x80FFFFFF);
            }
        }
        if (shown.isEmpty()) {
            graphics.text(font, Component.translatable("lazystorage.gui.rules.no_items"), gridLeft + 2, gridTop() + 5, 0xFFE0E0E0, true);
        }
        if (hovered >= 0) {
            ItemStack stack = new ItemStack(shown.get(hovered));
            graphics.setComponentTooltipForNextFrame(font, List.of(stack.getHoverName(), pickHint.copy().withStyle(ChatFormatting.GRAY)),
                    mouseX, mouseY);
        }
    }

    /** A vanilla-style slot: dark top-left edge, light bottom-right edge. (x, y) is the item position. */
    private static void drawSlot(GuiGraphicsExtractor graphics, int x, int y) {
        graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xFF373737);
        graphics.fill(x, y, x + 17, y + 17, 0xFFFFFFFF);
        graphics.fill(x, y, x + 16, y + 16, 0xFF8B8B8B);
    }

    // ---- input ------------------------------------------------------------------------------------------------

    /** Handles a click inside the popup. Returns false if the click was outside it. */
    public boolean mouseClicked(double mouseX, double mouseY, int button, boolean shift) {
        if (!isOver(mouseX, mouseY)) {
            return false;
        }
        if (search.isMouseOver(mouseX, mouseY)) {
            if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
                search.setValue("");
            }
            search.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(mouseX, mouseY, new net.minecraft.client.input.MouseButtonInfo(button, 0)), false);
            search.setFocused(true);
            return true;
        }
        int index = indexAt(mouseX, mouseY);
        if (index >= 0 && !listener.picked(shown.get(index), shift)) {
            close();
        }
        return true;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        if (!isOver(mouseX, mouseY)) {
            return false;
        }
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.signum(scrollY)));
        return true;
    }

    /** Typing goes to the search box, so e.g. "E" doesn't close the screen. Esc closes the popup. */
    public boolean keyPressed(KeyEvent event) {
        int keyCode = event.key();
        int scanCode = event.keycode();
        int modifiers = event.modifiers();

        if (!open) {
            return false;
        }
        if (keyCode == 256) { // Esc
            close();
            return true;
        }
        if (search.isFocused()) {
            search.keyPressed(event);
            return true;
        }
        return false;
    }

    // ---- items ------------------------------------------------------------------------------------------------

    /** Every item, in creative-inventory order where possible, then anything the creative tabs leave out. */
    private List<Item> allItems() {
        if (allItems == null) {
            Minecraft minecraft = Minecraft.getInstance();
            Set<Item> items = new LinkedHashSet<>();
            try {
                CreativeModeTabs.tryRebuildTabContents(minecraft.player.connection.enabledFeatures(),
                        minecraft.player.canUseGameMasterBlocks() && minecraft.options.operatorItemsTab().get(),
                        minecraft.player.level().registryAccess());
                for (ItemStack stack : CreativeModeTabs.searchTab().getDisplayItems()) {
                    items.add(stack.getItem());
                }
            } catch (RuntimeException e) {
                // Fall back to the registry order below.
            }
            for (Item item : BuiltInRegistries.ITEM) {
                if (item.isEnabled(minecraft.player.connection.enabledFeatures())) {
                    items.add(item);
                }
            }
            items.remove(Items.AIR);
            allItems = List.copyOf(items);
        }
        return allItems;
    }

    private void refresh() {
        String query = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) {
            shown = allItems();
        } else {
            List<Item> matches = new ArrayList<>();
            for (Item item : allItems()) {
                if (BuiltInRegistries.ITEM.getKey(item).toString().contains(query)
                        || new ItemStack(item).getHoverName().getString().toLowerCase(Locale.ROOT).contains(query)) {
                    matches.add(item);
                }
            }
            shown = matches;
        }
        scroll = 0;
    }
}
