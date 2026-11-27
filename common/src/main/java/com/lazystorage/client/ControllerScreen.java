package com.lazystorage.client;

import com.lazystorage.network.ControllerActionPayload;
import com.lazystorage.platform.Services;
import com.lazystorage.storage.ControllerMenu;
import com.lazystorage.storage.NetworkEntry;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Controller terminal: every item in the network, merged into one stack per item type with its total.
 * <ul>
 *     <li>Search box: plain words match names, {@code @mod} matches the mod, {@code #tag} matches item tags,
 *     and several words must all match</li>
 *     <li>Sort-mode button: Name / Count / Mod</li>
 *     <li>Clicks (SPEC.md 4.2): left = 1 to cursor, right = half a stack to cursor, shift = a stack to the
 *     inventory, ctrl = as many as fit in the inventory. Holding an item: left stores it all, right stores one.</li>
 *     <li>Shift-click in your inventory stores the stack. Deposit stores the main inventory (not the hotbar).</li>
 * </ul>
 */
public class ControllerScreen extends AbstractContainerScreen<ControllerMenu> {

    private enum ViewSort {
        NAME, COUNT, MOD;

        Component label() {
            return Component.translatable("lazystorage.view_sort." + name().toLowerCase(Locale.ROOT));
        }
    }

    private static final ResourceLocation CHEST_BG = ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
    private static final int GRID_LEFT = 8;
    private static final int GRID_TOP = 18;
    private static final int GRID_HEIGHT = ControllerMenu.GRID_ROWS * 18;
    private static final int SCROLLBAR_X = 176 + 2;
    private static final int SCROLLBAR_WIDTH = 8;
    private static final int THUMB_HEIGHT = 15;

    private EditBox searchBox;
    private Button searchModeButton;
    private Button sortButton;
    private ViewSort viewSort = ViewSort.NAME;
    private int scrollRow;
    private boolean draggingScrollbar;

    private List<NetworkEntry> filtered = List.of();
    @Nullable
    private List<NetworkEntry> filteredFrom;
    private String filteredQuery = "";
    private ViewSort filteredSort = ViewSort.NAME;

    public ControllerScreen(ControllerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageHeight = 114 + GRID_HEIGHT;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        searchBox = new EditBox(font, leftPos + 8, topPos + 4, 110, 11, Component.translatable("lazystorage.gui.search"));
        searchBox.setMaxLength(64);
        searchBox.setBordered(true);
        searchBox.setHint(Component.translatable("lazystorage.gui.search").withStyle(ChatFormatting.DARK_GRAY));
        addRenderableWidget(searchBox);
        if (ClientConfig.terminalSearchAutofocus()) {
            setInitialFocus(searchBox); // start typing straight away; Esc still closes the screen
        }
        searchModeButton = addRenderableWidget(Button.builder(searchModeLabel(), b -> {
                    boolean typing = !ClientConfig.terminalSearchAutofocus();
                    ClientConfig.setTerminalSearchAutofocus(typing);
                    b.setMessage(searchModeLabel());
                    b.setTooltip(searchModeTooltip());
                    // Apply right away, not just next time: typing mode selects the box, the other mode frees E.
                    searchBox.setFocused(typing);
                    setFocused(typing ? searchBox : null);
                })
                .bounds(leftPos + 120, topPos + 3, 13, 13)
                .tooltip(searchModeTooltip())
                .build());
        sortButton = addRenderableWidget(Button.builder(viewSort.label(), b -> {
                    viewSort = ViewSort.values()[(viewSort.ordinal() + 1) % ViewSort.values().length];
                    b.setMessage(viewSort.label());
                })
                .bounds(leftPos + 135, topPos + 3, 37, 13)
                .tooltip(Tooltip.create(Component.translatable("lazystorage.gui.view_sort.tooltip")))
                .build());
        addRenderableWidget(Button.builder(Component.translatable("lazystorage.gui.deposit"),
                        b -> send(ControllerMenu.DEPOSIT_INVENTORY, ItemStack.EMPTY))
                .bounds(leftPos + imageWidth - 8 - 44, topPos + inventoryLabelY - 3, 44, 12)
                .tooltip(Tooltip.create(Component.translatable("lazystorage.gui.deposit.tooltip")))
                .build());
    }

    /** "E" in inventory-key mode; empty in typing mode, where {@link #drawKeyboardIcon} draws the icon instead. */
    private static Component searchModeLabel() {
        return ClientConfig.terminalSearchAutofocus() ? Component.empty() : Component.literal("E");
    }

    /**
     * A 7x5 pixel keyboard, centred on the search-mode button in typing mode. (The Unicode keyboard glyph only
     * exists in the tiny fallback font, so it's drawn by hand like the chest screen's pencil.)
     * <pre>
     * #######
     * #.#.#.#   . = key
     * #######
     * ##...##   space bar
     * #######
     * </pre>
     */
    private void drawKeyboardIcon(GuiGraphics graphics) {
        int x = searchModeButton.getX() + (searchModeButton.getWidth() - 7) / 2;
        int y = searchModeButton.getY() + (searchModeButton.getHeight() - 5) / 2;
        int body = searchModeButton.isHoveredOrFocused() ? 0xFFFFFFA0 : 0xFFE0E0E0;
        int key = 0xFF404040;
        graphics.fill(x, y, x + 7, y + 5, body);
        for (int col = 0; col < 3; col++) {
            graphics.fill(x + 1 + col * 2, y + 1, x + 2 + col * 2, y + 2, key);
        }
        graphics.fill(x + 2, y + 3, x + 5, y + 4, key);
    }

    private static Tooltip searchModeTooltip() {
        return Tooltip.create(Component.translatable(ClientConfig.terminalSearchAutofocus()
                ? "lazystorage.gui.search_mode.typing" : "lazystorage.gui.search_mode.inventory_key"));
    }

    // ---- data -------------------------------------------------------------------------------------------------

    /** Filtered and sorted view, recomputed only when the contents, query or sort mode change. */
    private List<NetworkEntry> view() {
        List<NetworkEntry> contents = menu.clientContents();
        String query = searchBox.getValue().trim().toLowerCase(Locale.ROOT);
        if (contents != filteredFrom || !query.equals(filteredQuery) || viewSort != filteredSort) {
            List<NetworkEntry> result = new ArrayList<>();
            String[] terms = query.isEmpty() ? new String[0] : query.split("\\s+");
            for (NetworkEntry entry : contents) {
                if (matchesAll(entry.prototype(), terms)) {
                    result.add(entry);
                }
            }
            result.sort(comparator(viewSort));
            filtered = result;
            filteredFrom = contents;
            filteredQuery = query;
            filteredSort = viewSort;
            scrollRow = Math.min(scrollRow, maxScrollRow());
        }
        return filtered;
    }

    private static boolean matchesAll(ItemStack stack, String[] terms) {
        for (String term : terms) {
            if (term.startsWith("@")) {
                if (!BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().contains(term.substring(1))) {
                    return false;
                }
            } else if (term.startsWith("#")) {
                String tag = term.substring(1);
                if (stack.getTags().noneMatch(t -> t.location().toString().contains(tag))) {
                    return false;
                }
            } else if (!stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(term)) {
                return false;
            }
        }
        return true;
    }

    private static Comparator<NetworkEntry> comparator(ViewSort sort) {
        Comparator<NetworkEntry> byName = Comparator.comparing(e -> e.prototype().getHoverName().getString().toLowerCase(Locale.ROOT));
        return switch (sort) {
            case NAME -> byName;
            case COUNT -> Comparator.comparingLong(NetworkEntry::count).reversed().thenComparing(byName);
            case MOD -> Comparator.<NetworkEntry, String>comparing(e -> BuiltInRegistries.ITEM.getKey(e.prototype().getItem()).getNamespace())
                    .thenComparing(byName);
        };
    }

    private int maxScrollRow() {
        return Math.max(0, (filtered.size() + ControllerMenu.GRID_COLUMNS - 1) / ControllerMenu.GRID_COLUMNS - ControllerMenu.GRID_ROWS);
    }

    @Nullable
    private NetworkEntry entryAt(double mouseX, double mouseY) {
        int index = cellIndexAt(mouseX, mouseY);
        List<NetworkEntry> view = view();
        return index >= 0 && index < view.size() ? view.get(index) : null;
    }

    /** Index into the filtered view of the cell under the mouse, or -1 when not over the grid. */
    private int cellIndexAt(double mouseX, double mouseY) {
        if (!isOverGrid(mouseX, mouseY)) {
            return -1;
        }
        int col = (int) (mouseX - leftPos - GRID_LEFT + 1) / 18;
        int row = (int) (mouseY - topPos - GRID_TOP + 1) / 18;
        return (scrollRow + row) * ControllerMenu.GRID_COLUMNS + col;
    }

    // ---- rendering --------------------------------------------------------------------------------------------

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (ClientConfig.terminalSearchAutofocus()) {
            drawKeyboardIcon(graphics);
        }
        if (searchBox.isMouseOver(mouseX, mouseY)) {
            graphics.renderComponentTooltip(font, List.of(
                    Component.translatable("lazystorage.gui.search.summary", menu.clientContents().size(), menu.clientChestCount()),
                    Component.translatable("lazystorage.gui.search.help").withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
            return;
        }

        NetworkEntry hovered = menu.getCarried().isEmpty() ? entryAt(mouseX, mouseY) : null;
        if (hovered != null) {
            List<Component> lines = new ArrayList<>(getTooltipFromItem(minecraft, hovered.prototype()));
            lines.add(Component.translatable("lazystorage.gui.stored", NumberFormat.getIntegerInstance().format(hovered.count()))
                    .withStyle(ChatFormatting.GOLD));
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
        } else {
            renderTooltip(graphics, mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int topHeight = GRID_HEIGHT + 17;
        graphics.blit(CHEST_BG, leftPos, topPos, 0, 0, imageWidth, topHeight);
        graphics.blit(CHEST_BG, leftPos, topPos + topHeight, 0, 126, imageWidth, 96);

        List<NetworkEntry> view = view();
        int hoveredIndex = cellIndexAt(mouseX, mouseY);
        for (int cell = 0; cell < ControllerMenu.GRID_COLUMNS * ControllerMenu.GRID_ROWS; cell++) {
            int index = scrollRow * ControllerMenu.GRID_COLUMNS + cell;
            int x = leftPos + GRID_LEFT + (cell % ControllerMenu.GRID_COLUMNS) * 18;
            int y = topPos + GRID_TOP + (cell / ControllerMenu.GRID_COLUMNS) * 18;
            if (index < view.size()) {
                NetworkEntry entry = view.get(index);
                graphics.renderItem(entry.prototype(), x, y);
                graphics.renderItemDecorations(font, entry.prototype(), x, y, null); // durability bar etc., no count
                renderCount(graphics, compactCount(entry.count()), x, y);
            }
            if (index == hoveredIndex) {
                renderSlotHighlight(graphics, x, y, 0); // vanilla's hover overlay, drawn above the item
            }
        }

        if (maxScrollRow() > 0) {
            int trackX = leftPos + SCROLLBAR_X;
            int trackY = topPos + GRID_TOP;
            graphics.fill(trackX - 1, trackY - 1, trackX + SCROLLBAR_WIDTH + 1, trackY + GRID_HEIGHT + 1, 0xFF373737);
            graphics.fill(trackX, trackY, trackX + SCROLLBAR_WIDTH, trackY + GRID_HEIGHT, 0xFF8B8B8B);
            int thumbY = trackY + Math.round((GRID_HEIGHT - THUMB_HEIGHT) * (scrollRow / (float) maxScrollRow()));
            graphics.fill(trackX, thumbY, trackX + SCROLLBAR_WIDTH, thumbY + THUMB_HEIGHT, 0xFFC6C6C6);
            graphics.fill(trackX + SCROLLBAR_WIDTH - 1, thumbY, trackX + SCROLLBAR_WIDTH, thumbY + THUMB_HEIGHT, 0xFF555555);
            graphics.fill(trackX, thumbY + THUMB_HEIGHT - 1, trackX + SCROLLBAR_WIDTH, thumbY + THUMB_HEIGHT, 0xFF555555);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        // No title: the search box takes the title row.
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0x404040, false);
    }

    /**
     * Draws a stack count in the slot's bottom-right corner. Counts that would overflow the slot are drawn smaller,
     * at a scale of k / guiScale (k a whole number), so each font pixel still lands on whole screen pixels and the
     * text stays sharp at every GUI scale. At GUI scale 1 there is nothing smaller that stays sharp, so long counts
     * are drawn at full size.
     */
    private void renderCount(GuiGraphics graphics, String text, int x, int y) {
        int width = font.width(text);
        float scale = 1;
        if (width > 16) {
            int guiScale = (int) Math.max(1, minecraft.getWindow().getGuiScale());
            int pixelsPerFontPixel = Math.max(1, (int) Math.floor(17.0 * guiScale / width));
            scale = Math.min(1, pixelsPerFontPixel / (float) guiScale);
        }
        graphics.pose().pushPose();
        graphics.pose().translate(x + 17, y + 17, 200); // above the item, like vanilla's counts
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(font, text, -width, -font.lineHeight + 1, 0xFFFFFF, true);
        graphics.pose().popPose();
    }

    /** 999, 1.2k, 12k, 123k, 1.2M ... short enough to fit on a slot. */
    static String compactCount(long count) {
        if (count < 1000) {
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

    // ---- input ------------------------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (isOverGrid(mouseX, mouseY)) {
            searchBox.setFocused(false);
            clickGrid(entryAt(mouseX, mouseY), button);
            return true;
        }
        if (button == 0 && isOverScrollbar(mouseX, mouseY)) {
            draggingScrollbar = true;
            scrollToMouse(mouseY);
            return true;
        }
        if (button == 1 && searchBox.isMouseOver(mouseX, mouseY)) {
            searchBox.setValue(""); // right-click clears the search, like the creative inventory
            setFocused(searchBox);
            searchBox.setFocused(true);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void clickGrid(@Nullable NetworkEntry entry, int button) {
        ItemStack carried = menu.getCarried();
        ItemStack prototype = entry == null ? ItemStack.EMPTY : entry.prototype();
        if (button == 0) {
            if (entry != null && hasShiftDown()) {
                send(ControllerMenu.TAKE_STACK, prototype);
            } else if (entry != null && hasControlDown()) {
                send(ControllerMenu.TAKE_ALL, prototype);
            } else if (!carried.isEmpty() && (entry == null || !ItemStack.isSameItemSameComponents(carried, prototype))) {
                send(ControllerMenu.INSERT_CARRIED, ItemStack.EMPTY);
            } else if (entry != null) {
                send(ControllerMenu.TAKE_ONE, prototype);
            }
        } else if (button == 1) {
            if (!carried.isEmpty()) {
                send(ControllerMenu.INSERT_ONE_CARRIED, ItemStack.EMPTY);
            } else if (entry != null) {
                send(ControllerMenu.TAKE_HALF, prototype);
            }
        }
    }

    private void send(int action, ItemStack prototype) {
        Services.PLATFORM.sendToServer(new ControllerActionPayload(action, prototype));
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingScrollbar) {
            scrollToMouse(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingScrollbar = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (isOverGrid(mouseX, mouseY) || isOverScrollbar(mouseX, mouseY)) {
            scrollRow = Math.max(0, Math.min(maxScrollRow(), scrollRow - (int) Math.signum(scrollY)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (searchBox.isFocused() && keyCode != InputConstants.KEY_ESCAPE) {
            searchBox.keyPressed(keyCode, scanCode, modifiers);
            return true; // so typing "e" doesn't close the screen
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int mouseButton) {
        return super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop, mouseButton) && !isOverScrollbar(mouseX, mouseY);
    }

    private void scrollToMouse(double mouseY) {
        float fraction = (float) (mouseY - topPos - GRID_TOP - THUMB_HEIGHT / 2.0) / (GRID_HEIGHT - THUMB_HEIGHT);
        scrollRow = Math.round(Math.max(0, Math.min(1, fraction)) * maxScrollRow());
    }

    private boolean isOverGrid(double mouseX, double mouseY) {
        return mouseX >= leftPos + GRID_LEFT - 1 && mouseX < leftPos + GRID_LEFT - 1 + ControllerMenu.GRID_COLUMNS * 18
                && mouseY >= topPos + GRID_TOP - 1 && mouseY < topPos + GRID_TOP - 1 + GRID_HEIGHT;
    }

    private boolean isOverScrollbar(double mouseX, double mouseY) {
        return maxScrollRow() > 0 && mouseX >= leftPos + SCROLLBAR_X - 1 && mouseX < leftPos + SCROLLBAR_X + SCROLLBAR_WIDTH + 1
                && mouseY >= topPos + GRID_TOP && mouseY < topPos + GRID_TOP + GRID_HEIGHT;
    }
}
