package com.lazystorage.client;

import com.lazystorage.network.ControllerActionPayload;
import com.lazystorage.platform.Services;
import com.lazystorage.storage.ControllerMenu;
import com.lazystorage.storage.NetworkEntry;
import com.lazystorage.network.EditMemberPayload;
import com.lazystorage.registry.ModRegistry;
import com.lazystorage.routing.StorageRole;
import com.lazystorage.routing.StorageRules;
import com.lazystorage.storage.MemberInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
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
 *     <li>Crafting panel on the right (SPEC.md 4.5), with the vanilla recipe book on the left like the crafting
 *     table's.</li>
 * </ul>
 */
public class ControllerScreen extends AbstractContainerScreen<ControllerMenu> implements RecipeUpdateListener {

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
    /** Width of the terminal itself; the crafting panel is to its right. */
    private static final int TERMINAL_WIDTH = 176;
    private static final int PANEL_LEFT = ControllerMenu.PANEL_LEFT;
    private static final int PANEL_WIDTH = ControllerMenu.PANEL_WIDTH;
    private static final int PANEL_HEIGHT = 148;
    private static final int PANEL_COLOR = 0xFFC6C6C6;
    /** Room for the terminal's tabs on its left. */
    private static final int TABS_WIDTH = 22;
    /** Width of terminal plus crafting panel, without the book. */
    private static final int BASE_WIDTH = PANEL_LEFT + PANEL_WIDTH;
    /**
     * Crafting panel to recipe book: the book's category tabs (30 px showing) plus the same 14 px gap as between
     * the terminal and the crafting panel.
     */
    private static final int BOOK_GAP = (PANEL_LEFT - TERMINAL_WIDTH) + 30;

    /** Which tab is open. Remembered while the game runs, so Back from the rules editor returns to the manager. */
    private static boolean managerOpen;
    private static final int MANAGER_ROWS = ControllerMenu.GRID_ROWS;
    private static final int ROW_WIDTH = ControllerMenu.GRID_COLUMNS * 18;
    private static final int LOCATE_X = ROW_WIDTH - 12;

    private EditBox searchBox;
    private Button itemsTab;
    private Button managerTab;
    private List<MemberInfo> managerView = List.of();
    @Nullable
    private List<MemberInfo> managerViewFrom;
    private String managerQuery = "";
    private Button searchModeButton;
    private Button sortButton;
    private Button sortAllButton;
    private ViewSort viewSort = ViewSort.NAME;
    private int scrollRow;
    private boolean draggingScrollbar;

    private List<NetworkEntry> filtered = List.of();
    @Nullable
    private List<NetworkEntry> filteredFrom;
    private String filteredQuery = "";
    private ViewSort filteredSort = ViewSort.NAME;

    private final RecipeBookComponent recipeBook = new RecipeBookComponent();
    private boolean widthTooNarrow;
    /** Left edge of the recipe book when it's open beside the terminal. */
    private int bookLeft;
    private Button clearButton;
    @Nullable
    private List<NetworkEntry> bookContentsFrom;

    public ControllerScreen(ControllerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = BASE_WIDTH;
        this.imageHeight = 114 + GRID_HEIGHT;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected void init() {
        String query = searchBox != null ? searchBox.getValue() : "";
        // The recipe book opens to the right of the crafting panel, top-aligned with it, and counts as part of the
        // screen while open (imageWidth includes it), so JEI/EMI/REI put their item list beside it. If everything
        // doesn't fit, the book covers the screen while it's open, as in vanilla.
        int fullWidth = BASE_WIDTH + BOOK_GAP + RecipeBookComponent.IMAGE_WIDTH;
        widthTooNarrow = TABS_WIDTH + fullWidth > width;
        boolean bookBeside = minecraft.player.getRecipeBook().isOpen(menu.getRecipeBookType()) && !widthTooNarrow;
        imageWidth = bookBeside ? fullWidth : BASE_WIDTH;
        super.init();
        if (bookBeside) {
            leftPos = (width - TABS_WIDTH - imageWidth) / 2 + TABS_WIDTH; // centre the tabs too
        }
        bookLeft = leftPos + BASE_WIDTH + BOOK_GAP;
        // Vanilla always draws the book at ((width - 147) / 2 - 86, (height - 166) / 2). A made-up screen size puts
        // it at (bookLeft, topPos) instead.
        int bookWidth = widthTooNarrow ? width : 2 * (bookLeft + 86) + RecipeBookComponent.IMAGE_WIDTH;
        int bookHeight = widthTooNarrow ? height : 2 * topPos + RecipeBookComponent.IMAGE_HEIGHT;
        recipeBook.init(bookWidth, bookHeight, minecraft, widthTooNarrow, menu);
        bookContentsFrom = menu.clientContents();

        searchBox = new EditBox(font, leftPos + 8, topPos + 4, 110, 11, Component.translatable("lazystorage.gui.search"));
        searchBox.setValue(query);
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
        itemsTab = addRenderableWidget(Button.builder(Component.empty(), b -> setManagerOpen(false))
                .bounds(leftPos - 22, topPos + 4, 20, 20)
                .tooltip(Tooltip.create(Component.translatable("lazystorage.gui.tab.items")))
                .build());
        managerTab = addRenderableWidget(Button.builder(Component.empty(), b -> setManagerOpen(true))
                .bounds(leftPos - 22, topPos + 26, 20, 20)
                .tooltip(Tooltip.create(Component.translatable("lazystorage.gui.tab.manager")))
                .build());
        setManagerOpen(managerOpen);
        sortAllButton = addRenderableWidget(Button.builder(Component.translatable("lazystorage.gui.sort_all"),
                        b -> send(ControllerMenu.SORT_ALL, ItemStack.EMPTY))
                .bounds(leftPos + TERMINAL_WIDTH - 8 - 44 - 2 - 62, topPos + inventoryLabelY - 3, 62, 12)
                .tooltip(Tooltip.create(Component.translatable("lazystorage.gui.sort_all.tooltip")))
                .build());
        addRenderableWidget(Button.builder(Component.translatable("lazystorage.gui.deposit"),
                        b -> send(ControllerMenu.DEPOSIT_INVENTORY, ItemStack.EMPTY))
                .bounds(leftPos + TERMINAL_WIDTH - 8 - 44, topPos + inventoryLabelY - 3, 44, 12)
                .tooltip(Tooltip.create(Component.translatable("lazystorage.gui.deposit.tooltip")))
                .build());

        clearButton = addRenderableWidget(Button.builder(Component.empty(), b -> send(ControllerMenu.CLEAR_GRID, ItemStack.EMPTY))
                .bounds(leftPos + PANEL_LEFT + PANEL_WIDTH - 17, topPos + 4, 11, 11)
                .tooltip(Tooltip.create(Component.translatable("lazystorage.gui.crafting.clear")))
                .build());
        addRenderableWidget(new ImageButton(leftPos + PANEL_LEFT + 26, topPos + 124, 20, 18, RecipeBookComponent.RECIPE_BUTTON_SPRITES, b -> {
            recipeBook.toggleVisibility();
            rebuildWidgets(); // the terminal moves aside for the book
        }));
        addWidget(recipeBook);
    }

    // ---- recipe book ------------------------------------------------------------------------------------------

    @Override
    public void recipesUpdated() {
        recipeBook.recipesUpdated();
    }

    @Override
    public RecipeBookComponent getRecipeBookComponent() {
        return recipeBook;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        recipeBook.tick();
        // The book counts the network's items too, so recount when they change.
        if (menu.clientContents() != bookContentsFrom) {
            bookContentsFrom = menu.clientContents();
            if (recipeBook.isVisible()) {
                recipeBook.updateStackedContents();
            }
        }
    }

    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        return (!widthTooNarrow || !recipeBook.isVisible()) && super.isHovering(x, y, width, height, mouseX, mouseY);
    }

    @Override
    protected void slotClicked(Slot slot, int slotId, int mouseButton, ClickType type) {
        super.slotClicked(slot, slotId, mouseButton, type);
        recipeBook.slotClicked(slot);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (!searchBox.isFocused() && recipeBook.charTyped(codePoint, modifiers)) {
            return true;
        }
        return super.charTyped(codePoint, modifiers);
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

    private void setManagerOpen(boolean open) {
        managerOpen = open;
        scrollRow = 0;
        itemsTab.active = open;     // the open tab is shown pressed (inactive)
        managerTab.active = !open;
        sortButton.visible = !open;
        send(open ? ControllerMenu.SHOW_MEMBERS : ControllerMenu.HIDE_MEMBERS, ItemStack.EMPTY);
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
        if (managerOpen) {
            return Math.max(0, managerView().size() - MANAGER_ROWS);
        }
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

    // ---- recipe viewers (integration/) -------------------------------------------------------------------------

    /** The network item under the mouse in the item grid (for JEI/EMI/REI's show-recipe keys), or null. */
    @Nullable
    public ItemStack networkStackAt(double mouseX, double mouseY) {
        if (managerOpen || (recipeBook.isVisible() && widthTooNarrow)) {
            return null;
        }
        NetworkEntry entry = entryAt(mouseX, mouseY);
        return entry == null ? null : entry.prototype();
    }

    /** Screen area of the grid cell under the mouse, or null. */
    @Nullable
    public Rect2i networkCellAt(double mouseX, double mouseY) {
        if (!isOverGrid(mouseX, mouseY)) {
            return null;
        }
        int col = (int) (mouseX - leftPos - GRID_LEFT + 1) / 18;
        int row = (int) (mouseY - topPos - GRID_TOP + 1) / 18;
        return new Rect2i(leftPos + GRID_LEFT + col * 18, topPos + GRID_TOP + row * 18, 16, 16);
    }

    /**
     * Parts of the screen outside its main area that recipe viewers should keep clear of: the tabs. (The recipe
     * book, when open beside the terminal, is inside imageWidth.)
     */
    public List<Rect2i> extraAreas() {
        return List.of(new Rect2i(leftPos - 22, topPos + 4, 20, 42));
    }

    private int bookTop() {
        return widthTooNarrow ? (height - RecipeBookComponent.IMAGE_HEIGHT) / 2 : topPos;
    }

    // ---- rendering --------------------------------------------------------------------------------------------

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int progress = menu.sortProgress();
        sortAllButton.active = progress < 0;
        sortAllButton.setMessage(progress < 0 ? Component.translatable("lazystorage.gui.sort_all")
                : Component.translatable("lazystorage.gui.sort_all.running", progress));
        if (recipeBook.isVisible() && widthTooNarrow) {
            renderTransparentBackground(graphics); // not renderBackground: that draws the terminal too
            recipeBook.render(graphics, mouseX, mouseY, partialTick);
        } else {
            super.render(graphics, mouseX, mouseY, partialTick);
            recipeBook.render(graphics, mouseX, mouseY, partialTick);
            recipeBook.renderGhostRecipe(graphics, leftPos, topPos, true, partialTick);
            if (ClientConfig.terminalSearchAutofocus()) {
                drawKeyboardIcon(graphics);
            }
            drawClearIcon(graphics);
            graphics.renderItem(new ItemStack(Items.CHEST), itemsTab.getX() + 2, itemsTab.getY() + 2);
            graphics.renderItem(new ItemStack(ModRegistry.LAZY_CHEST), managerTab.getX() + 2, managerTab.getY() + 2);
            renderTerminalTooltips(graphics, mouseX, mouseY);
        }
        recipeBook.renderTooltip(graphics, leftPos, topPos, mouseX, mouseY);
    }

    /**
     * A 5x5 cross on the Clear button.
     * <pre>
     * #...#
     * .#.#.
     * ..#..
     * .#.#.
     * #...#
     * </pre>
     */
    private void drawClearIcon(GuiGraphics graphics) {
        int x = clearButton.getX() + 3;
        int y = clearButton.getY() + 3;
        int color = clearButton.isHoveredOrFocused() ? 0xFFFFFFA0 : 0xFFE0E0E0;
        for (int i = 0; i < 5; i++) {
            graphics.fill(x + i, y + i, x + i + 1, y + i + 1, color);
            graphics.fill(x + 4 - i, y + i, x + 5 - i, y + i + 1, color);
        }
    }

    private void renderTerminalTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
        if (managerOpen && !searchBox.isMouseOver(mouseX, mouseY)) {
            MemberInfo member = memberAt(mouseX, mouseY);
            if (member != null) {
                graphics.renderComponentTooltip(font, memberTooltip(member, isOverLocate(mouseX)), mouseX, mouseY);
            } else {
                renderTooltip(graphics, mouseX, mouseY);
            }
            return;
        }
        if (searchBox.isMouseOver(mouseX, mouseY) && !managerOpen) {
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
        graphics.blit(CHEST_BG, leftPos, topPos, 0, 0, TERMINAL_WIDTH, topHeight);
        graphics.blit(CHEST_BG, leftPos, topPos + topHeight, 0, 126, TERMINAL_WIDTH, 96);
        renderCraftingPanel(graphics);

        if (managerOpen) {
            renderManager(graphics, mouseX, mouseY);
        }
        List<NetworkEntry> view = managerOpen ? List.of() : view();
        int hoveredIndex = managerOpen ? -1 : cellIndexAt(mouseX, mouseY);
        for (int cell = 0; !managerOpen && cell < ControllerMenu.GRID_COLUMNS * ControllerMenu.GRID_ROWS; cell++) {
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
        graphics.drawString(font, Component.translatable("lazystorage.gui.crafting"), PANEL_LEFT + 7, 6, 0x404040, false);
    }

    /** The crafting panel: a vanilla-style raised panel with slot frames, an arrow and a big result frame. */
    private void renderCraftingPanel(GuiGraphics graphics) {
        int x = leftPos + PANEL_LEFT;
        int y = topPos;
        graphics.fill(x + 1, y, x + PANEL_WIDTH - 1, y + PANEL_HEIGHT, 0xFF000000);
        graphics.fill(x, y + 1, x + PANEL_WIDTH, y + PANEL_HEIGHT - 1, 0xFF000000);
        graphics.fill(x + 1, y + 1, x + PANEL_WIDTH - 1, y + PANEL_HEIGHT - 1, 0xFF555555);
        graphics.fill(x + 1, y + 1, x + PANEL_WIDTH - 2, y + PANEL_HEIGHT - 2, 0xFFFFFFFF);
        graphics.fill(x + 2, y + 2, x + PANEL_WIDTH - 2, y + PANEL_HEIGHT - 2, PANEL_COLOR);
        for (int i = ControllerMenu.CRAFT_SLOT_START; i < ControllerMenu.CRAFT_SLOT_END; i++) {
            Slot slot = menu.slots.get(i);
            drawSlotFrame(graphics, leftPos + slot.x - 1, topPos + slot.y - 1, 18);
        }
        drawSlotFrame(graphics, leftPos + ControllerMenu.RESULT_X - 5, topPos + ControllerMenu.RESULT_Y - 5, 26);
        // Down arrow from the grid to the result
        int ax = leftPos + ControllerMenu.CRAFT_GRID_X + 27;
        int ay = topPos + ControllerMenu.CRAFT_GRID_Y + 3 * 18 + 3;
        graphics.fill(ax - 2, ay, ax + 2, ay + 6, 0xFF8B8B8B);
        for (int row = 0; row < 5; row++) {
            int half = 5 - row;
            graphics.fill(ax - half, ay + 6 + row, ax + half, ay + 7 + row, 0xFF8B8B8B);
        }
    }

    /** A recessed vanilla slot frame of {@code size} pixels. */
    private static void drawSlotFrame(GuiGraphics graphics, int x, int y, int size) {
        graphics.fill(x, y, x + size, y + size, 0xFF373737);
        graphics.fill(x + 1, y + 1, x + size, y + size, 0xFFFFFFFF);
        graphics.fill(x + 1, y + 1, x + size - 1, y + size - 1, 0xFF8B8B8B);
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
        if (recipeBook.mouseClicked(mouseX, mouseY, button)) {
            setFocused(recipeBook);
            return true;
        }
        if (widthTooNarrow && recipeBook.isVisible()) {
            return true;
        }
        if (isOverGrid(mouseX, mouseY)) {
            searchBox.setFocused(false);
            if (managerOpen) {
                clickMember(memberAt(mouseX, mouseY), mouseX, button);
            } else {
                clickGrid(entryAt(mouseX, mouseY), button);
            }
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

    // ---- Chest Manager ----------------------------------------------------------------------------------------

    /** Linked storages matching the search, Filtered first (SPEC.md 5.2 order), then by priority and name. */
    private List<MemberInfo> managerView() {
        List<MemberInfo> members = menu.clientMembers();
        String query = searchBox.getValue().trim().toLowerCase(Locale.ROOT);
        if (members != managerViewFrom || !query.equals(managerQuery)) {
            List<MemberInfo> result = new ArrayList<>();
            for (MemberInfo member : members) {
                if (query.isEmpty() || member.name().getString().toLowerCase(Locale.ROOT).contains(query)) {
                    result.add(member);
                }
            }
            result.sort(Comparator.<MemberInfo>comparingInt(m -> m.online() ? 0 : 1)
                    .thenComparingInt(m -> roleRank(m.rules().role()))
                    .thenComparing(Comparator.comparingInt((MemberInfo m) -> m.rules().priority()).reversed())
                    .thenComparing(m -> m.name().getString().toLowerCase(Locale.ROOT)));
            managerView = result;
            managerViewFrom = members;
            managerQuery = query;
            scrollRow = Math.min(scrollRow, Math.max(0, result.size() - MANAGER_ROWS));
        }
        return managerView;
    }

    private static int roleRank(StorageRole role) {
        return switch (role) {
            case FILTERED -> 0;
            case OVERFLOW -> 1;
            case GENERAL -> 2;
            case MANUAL -> 3;
        };
    }

    private static int roleColor(StorageRole role) {
        return switch (role) {
            case FILTERED -> 0x2B5FA8;
            case OVERFLOW -> 0xA0601E;
            case GENERAL -> 0x404040;
            case MANUAL -> 0x707070;
        };
    }

    @Nullable
    private MemberInfo memberAt(double mouseX, double mouseY) {
        if (!isOverGrid(mouseX, mouseY)) {
            return null;
        }
        int index = scrollRow + (int) (mouseY - topPos - GRID_TOP + 1) / 18;
        List<MemberInfo> view = managerView();
        return index >= 0 && index < view.size() ? view.get(index) : null;
    }

    private boolean isOverLocate(double mouseX) {
        return mouseX >= leftPos + GRID_LEFT + LOCATE_X - 1;
    }

    private void renderManager(GuiGraphics graphics, int mouseX, int mouseY) {
        int left = leftPos + GRID_LEFT - 1;
        int top = topPos + GRID_TOP - 1;
        graphics.fill(left, top, left + ROW_WIDTH, top + GRID_HEIGHT, 0xFF8B8B8B);
        List<MemberInfo> view = managerView();
        if (view.isEmpty()) {
            Component empty = Component.translatable(menu.clientMembers().isEmpty() && searchBox.getValue().isEmpty()
                    ? "lazystorage.gui.manager.empty" : "lazystorage.gui.manager.no_match");
            List<net.minecraft.util.FormattedCharSequence> lines = font.split(empty, ROW_WIDTH - 10);
            for (int i = 0; i < lines.size(); i++) {
                graphics.drawString(font, lines.get(i), left + 5, top + 6 + i * font.lineHeight, 0xFFFFFF, false);
            }
            return;
        }
        MemberInfo hovered = memberAt(mouseX, mouseY);
        for (int row = 0; row < MANAGER_ROWS && scrollRow + row < view.size(); row++) {
            MemberInfo member = view.get(scrollRow + row);
            int y = top + row * 18;
            graphics.fill(left, y, left + ROW_WIDTH, y + 18, member == hovered ? 0xFFA8A8A8 : (row % 2 == 0 ? 0xFF9A9A9A : 0xFF8F8F8F));
            graphics.renderItem(member.icon(), left + 1, y + 1);
            graphics.drawString(font, font.plainSubstrByWidth(member.name().getString(), 112), left + 20, y + 1, 0xFFFFFF, true);
            graphics.drawString(font, summary(member), left + 20, y + 10, member.online() ? roleColor(member.rules().role()) | 0xFF000000 : 0xFF505050, false);
            if (member.totalSlots() > 0) {
                String slots = member.usedSlots() + "/" + member.totalSlots();
                graphics.drawString(font, slots, left + LOCATE_X - 2 - font.width(slots), y + 1, 0xFFE0E0E0, false);
            }
            drawLocateIcon(graphics, left + LOCATE_X + 2, y + 5, member == hovered && isOverLocate(mouseX));
        }
    }

    /** "Filtered · P5 · 3 filters", or "Not loaded". */
    private static Component summary(MemberInfo member) {
        if (!member.online()) {
            return Component.translatable("lazystorage.gui.manager.offline");
        }
        StorageRules rules = member.rules();
        net.minecraft.network.chat.MutableComponent text = Component.translatable("lazystorage.role." + rules.role().key());
        if (rules.role() == StorageRole.FILTERED) {
            text.append(" · ").append(Component.translatable(rules.blacklist() ? "lazystorage.gui.manager.blacklist" : "lazystorage.gui.manager.filters",
                    rules.filters().size()));
        }
        if (rules.priority() != 0) {
            text.append(" · ").append(Component.translatable("lazystorage.gui.manager.priority", rules.priority()));
        }
        if (rules.locked() && rules.role() != StorageRole.MANUAL) {
            text.append(" · ").append(Component.translatable("lazystorage.gui.manager.locked"));
        }
        return text;
    }

    private List<Component> memberTooltip(MemberInfo member, boolean overLocate) {
        List<Component> lines = new ArrayList<>();
        lines.add(member.name());
        BlockPos pos = member.pos();
        lines.add(Component.translatable("lazystorage.gui.manager.position", pos.getX(), pos.getY(), pos.getZ()).withStyle(ChatFormatting.GRAY));
        if (member.online() && member.rules().onlyExisting()) {
            lines.add(Component.translatable("lazystorage.gui.rules.only_existing").withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable(overLocate ? "lazystorage.gui.manager.locate" : member.online()
                ? "lazystorage.gui.manager.edit" : "lazystorage.gui.manager.offline_edit").withStyle(ChatFormatting.YELLOW));
        return lines;
    }

    private void clickMember(@Nullable MemberInfo member, double mouseX, int button) {
        if (member == null || button != 0 || minecraft == null || minecraft.player == null) {
            return;
        }
        if (isOverLocate(mouseX)) {
            LinkHighlights.locate(member.pos());
            BlockPos pos = member.pos();
            int distance = (int) Math.round(Math.sqrt(minecraft.player.blockPosition().distSqr(pos)));
            minecraft.player.displayClientMessage(Component.translatable("lazystorage.message.located",
                    member.name(), pos.getX(), pos.getY(), pos.getZ(), distance), false);
            minecraft.player.closeContainer();
        } else if (member.online()) {
            Services.PLATFORM.sendToServer(new EditMemberPayload(member.pos()));
        }
    }

    /**
     * A 7x7 target marking the Locate button.
     * <pre>
     * ...#...
     * .#####.
     * .#...#.
     * ##.#.##
     * .#...#.
     * .#####.
     * ...#...
     * </pre>
     */
    private static void drawLocateIcon(GuiGraphics graphics, int x, int y, boolean hovered) {
        int color = hovered ? 0xFFFFFF60 : 0xFFE0E0E0;
        graphics.fill(x + 1, y + 1, x + 6, y + 2, color);
        graphics.fill(x + 1, y + 5, x + 6, y + 6, color);
        graphics.fill(x + 1, y + 1, x + 2, y + 6, color);
        graphics.fill(x + 5, y + 1, x + 6, y + 6, color);
        graphics.fill(x + 3, y, x + 4, y + 1, color);
        graphics.fill(x + 3, y + 6, x + 4, y + 7, color);
        graphics.fill(x, y + 3, x + 1, y + 4, color);
        graphics.fill(x + 6, y + 3, x + 7, y + 4, color);
        graphics.fill(x + 3, y + 3, x + 4, y + 4, color);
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
        if (recipeBook.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** Outside means outside the terminal, its scrollbar, the crafting panel and the recipe book. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int mouseButton) {
        boolean overTerminal = mouseX >= guiLeft && mouseX < guiLeft + TERMINAL_WIDTH && mouseY >= guiTop && mouseY < guiTop + imageHeight;
        boolean overPanel = mouseX >= guiLeft + PANEL_LEFT && mouseX < guiLeft + PANEL_LEFT + PANEL_WIDTH
                && mouseY >= guiTop && mouseY < guiTop + PANEL_HEIGHT;
        boolean overBook = recipeBook.isVisible() && (widthTooNarrow
                ? mouseX >= (width - RecipeBookComponent.IMAGE_WIDTH) / 2.0 - 30 && mouseX < (width + RecipeBookComponent.IMAGE_WIDTH) / 2.0
                : mouseX >= bookLeft - BOOK_GAP && mouseX < bookLeft + RecipeBookComponent.IMAGE_WIDTH)
                && mouseY >= bookTop() && mouseY < bookTop() + RecipeBookComponent.IMAGE_HEIGHT;
        return !overTerminal && !overPanel && !overBook && !isOverScrollbar(mouseX, mouseY);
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
