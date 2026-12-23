package com.lazystorage.client;

import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.CharacterEvent;
import com.lazystorage.network.ControllerActionPayload;
import com.lazystorage.platform.Services;
import com.lazystorage.storage.ControllerMenu;
import com.lazystorage.storage.NetworkEntry;
import com.lazystorage.storage.NetworkGroup;
import com.lazystorage.storage.TerminalGroups;
import com.lazystorage.network.EditMemberPayload;
import com.lazystorage.registry.ModRegistry;
import com.lazystorage.routing.StorageRole;
import com.lazystorage.storage.MemberInfo;
import com.lazystorage.storage.SmelterStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Controller terminal: every item in the network, merged into one stack per item type with its total.
 * Tabs on the left (SPEC.md 4.4): All Items, By Category, By Chest (both in collapsible sections, sent by the
 * server as {@link NetworkGroup}s) and the Chest Manager.
 * <ul>
 *     <li>Search box ({@link TerminalSearch}): plain words match names and enchantments, {@code @mod} the mod,
 *     {@code #tag} item tags, {@code $text} the tooltip, {@code -word} excludes; several words must all match</li>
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

    private static final Identifier CHEST_BG = Identifier.withDefaultNamespace("textures/gui/container/generic_54.png");
    private static final int GRID_LEFT = 8;
    private static final int GRID_TOP = 18;
    private static final int SCROLLBAR_X = 176 + 2;
    private static final int SCROLLBAR_WIDTH = 8;
    private static final int THUMB_HEIGHT = 15;
    /** Width of the terminal itself; the crafting panel is to its right. */
    private static final int TERMINAL_WIDTH = 176;
    private static final int PANEL_LEFT = ControllerMenu.PANEL_LEFT;
    private static final int PANEL_WIDTH = ControllerMenu.PANEL_WIDTH;
    private static final int PANEL_HEIGHT = 148;
    private static final int PANEL_COLOR = 0xFFC6C6C6;
    /** Icon buttons (Deposit, Only stored, Sort All) on the right of the "Inventory" label row; tooltips say what they do. */
    private static final int ICON_BUTTON = 11;
    /** Room for the terminal's tabs on its left. */
    private static final int TABS_WIDTH = 22;
    /** Width of terminal plus crafting panel, without the book. */
    private static final int BASE_WIDTH = PANEL_LEFT + PANEL_WIDTH;
    /**
     * Crafting panel to recipe book: the book's category tabs (30 px showing) plus the same 14 px gap as between
     * the terminal and the crafting panel.
     */
    private static final int BOOK_GAP = (PANEL_LEFT - TERMINAL_WIDTH) + 30;

    /** The terminal's tabs (SPEC.md 4.4), top to bottom. */
    private enum Tab {
        ITEMS("items", ControllerMenu.HIDE_MEMBERS),
        CATEGORIES("categories", ControllerMenu.SHOW_CATEGORIES),
        CHESTS("chests", ControllerMenu.SHOW_CHESTS),
        MANAGER("manager", ControllerMenu.SHOW_MEMBERS),
        SMELTERS("smelters", ControllerMenu.SHOW_SMELTERS);

        final String key;
        /** Tells the server what this tab needs sent. */
        final int action;

        Tab(String key, int action) {
            this.key = key;
            this.action = action;
        }

        boolean grouped() {
            return this == CATEGORIES || this == CHESTS;
        }

        ItemStack icon() {
            return new ItemStack(switch (this) {
                case ITEMS -> Items.CHEST;
                case CATEGORIES -> Items.BOOKSHELF;
                case CHESTS -> ModRegistry.LAZY_CHEST;
                case MANAGER -> Items.WRITABLE_BOOK;
                case SMELTERS -> Items.FURNACE;
            });
        }
    }

    /** Which tab is open. Remembered while the game runs, so Back from the rules editor returns to the manager. */
    private static Tab tab = Tab.ITEMS;
    /**
     * Sections of the By Category / By Chest views whose state differs from {@link #sectionsCollapsed}, by
     * {@link NetworkGroup#key()}. Kept while the game runs. Expand all / collapse all set the base and clear this.
     */
    private static final Set<String> toggled = new HashSet<>();
    /** Whether sections are collapsed unless toggled; starts from the client setting. Null until first used. */
    @Nullable
    private static Boolean sectionsCollapsed;
    private static final int TAB_SPACING = 22;
    private static final int ROW_WIDTH = ControllerMenu.GRID_COLUMNS * 18;
    private static final int LOCATE_X = ROW_WIDTH - 12;
    /** The Sort button, left of Locate (Lazy Chests only). */
    private static final int SORT_X = LOCATE_X - 11;

    private EditBox searchBox;
    private final List<Button> tabButtons = new ArrayList<>();
    /** Mouse Tweaks does shift + drag over real slots itself (as in the Lazy Chest screen); ours then stays out. */
    private static final boolean MOUSE_TWEAKS = Services.PLATFORM.isModLoaded("mousetweaks");
    /** Shift + drag: inventory slots already stored, and terminal items already taken, during this drag. */
    private final Set<Slot> shiftDraggedSlots = new HashSet<>();
    private final List<DraggedItem> shiftDraggedItems = new ArrayList<>();

    /** A terminal item taken during a shift + drag: the item type and, in the By Chest view, the chest. */
    private record DraggedItem(ItemStack prototype, @Nullable BlockPos source) {
        boolean matches(ItemStack stack, @Nullable BlockPos from) {
            return java.util.Objects.equals(source, from) && ItemStack.isSameItemSameComponents(prototype, stack);
        }
    }
    /** Chest Manager drag-to-reorder (decision 62): the row pressed, where, and whether it's being dragged yet. */
    @Nullable
    private MemberInfo pressedMember;
    private double pressedY;
    private double dragMouseY;
    private boolean draggingMember;
    private List<MemberInfo> managerView = List.of();
    @Nullable
    private List<MemberInfo> managerViewFrom;
    private String managerQuery = "";
    private Button searchModeButton;
    private Button sortButton;
    private Button sortAllButton;
    /** Expand all / collapse all (By Category and By Chest only). */
    private Button allSectionsButton;
    private Button depositButton;
    private Button onlyStoredButton;
    private ViewSort viewSort = ViewSort.NAME;
    private int scrollRow;
    private boolean draggingScrollbar;

    /** A line of a sectioned view: a section header (items null) or up to 9 of its items. */
    private record Row(NetworkGroup group, @Nullable List<NetworkEntry> items, int shownTypes) {
        boolean header() {
            return items == null;
        }
    }

    private List<Row> rows = List.of();
    @Nullable
    private List<NetworkGroup> rowsFrom;
    private String rowsQuery = "";
    private ViewSort rowsSort = ViewSort.NAME;
    private int rowsCollapsedVersion = -1;
    private static int collapsedVersion;

    private List<NetworkEntry> filtered = List.of();
    @Nullable
    private List<NetworkEntry> filteredFrom;
    private String filteredQuery = "";
    private ViewSort filteredSort = ViewSort.NAME;

    private final TerminalRecipeBook recipeBook = new TerminalRecipeBook(menu);
    private boolean widthTooNarrow;
    /** Left edge of the recipe book when it's open beside the terminal. */
    private int bookLeft;
    private Button clearButton;
    @Nullable
    private List<NetworkEntry> bookContentsFrom;

    /** Grid rows shown: as many as fit the screen (decision 81), never fewer than the menu's own 6. */
    private int gridRows = ControllerMenu.GRID_ROWS;
    /** Space kept above (the buttons over the terminal) and below the terminal. */
    private static final int SCREEN_MARGIN = 13;
    /** Rows left unused so the terminal doesn't fill the window edge to edge (playtest: too snug). */
    private static final int SPARE_ROWS = 3;

    private int gridHeight() {
        return gridRows * 18;
    }

    public ControllerScreen(ControllerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = BASE_WIDTH;
        this.imageHeight = 114 + gridHeight();
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected void init() {
        String query = searchBox != null ? searchBox.getValue() : "";
        // As tall as the screen allows (decision 81). The menu lays its inventory slots out for 6 rows; move them down.
        gridRows = Math.max(ControllerMenu.GRID_ROWS, (height - 114 - 2 * SCREEN_MARGIN) / 18 - SPARE_ROWS);
        imageHeight = 114 + gridHeight();
        inventoryLabelY = imageHeight - 94;
        int inventoryTop = 18 + gridHeight() + 13;
        for (int i = ControllerMenu.INVENTORY_START; i < ControllerMenu.INVENTORY_START + 36; i++) {
            int n = i - ControllerMenu.INVENTORY_START;
            menu.slots.get(i).y = n < 27 ? inventoryTop + (n / 9) * 18 : inventoryTop + 58;
        }
        // The recipe book opens to the right of the crafting panel, top-aligned with it, and counts as part of the
        // screen while open (imageWidth includes it), so JEI/REI put their item list beside it. If everything
        // doesn't fit, the book covers the screen while it's open, as in vanilla.
        int fullWidth = BASE_WIDTH + BOOK_GAP + RecipeBookComponent.IMAGE_WIDTH;
        widthTooNarrow = TABS_WIDTH + fullWidth > width;
        boolean bookBeside = minecraft.player.getRecipeBook().isOpen(menu.getRecipeBookType()) && !widthTooNarrow;
        imageWidth = bookBeside ? fullWidth : BASE_WIDTH;
        super.init();
        if (bookBeside) {
            leftPos = (width - TABS_WIDTH - imageWidth) / 2 + TABS_WIDTH; // centre the tabs too
        }
        updateScreenPositions(); // the slots follow leftPos
        bookLeft = leftPos + BASE_WIDTH + BOOK_GAP;
        // Vanilla places the book from the screen size; ours sits at (bookLeft, topPos), or in the middle when it
        // covers the screen. The width passed only says whether it fits (vanilla: narrower than 379 doesn't).
        recipeBook.placeAt(widthTooNarrow ? (width - RecipeBookComponent.IMAGE_WIDTH) / 2 : bookLeft, bookTop());
        recipeBook.init(widthTooNarrow ? 0 : Math.max(width, 379), height, minecraft);
        bookContentsFrom = menu.clientContents();

        searchBox = new EditBox(font, leftPos + 8, topPos + 4, 150, 11, Component.translatable("lazystorage.gui.search"));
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
                .bounds(leftPos + 161, topPos + 4, 11, 11)
                .tooltip(searchModeTooltip())
                .build());
        sortButton = addRenderableWidget(Button.builder(viewSort.label(), b -> {
                    viewSort = ViewSort.values()[(viewSort.ordinal() + 1) % ViewSort.values().length];
                    b.setMessage(viewSort.label());
                })
                .bounds(TopButtons.labelX(leftPos + TERMINAL_WIDTH), TopButtons.y(topPos), TopButtons.LABEL_WIDTH, TopButtons.HEIGHT)
                .tooltip(Tooltip.create(Component.translatable("lazystorage.gui.view_sort.tooltip")))
                .build());
        allSectionsButton = addRenderableWidget(Button.builder(Component.empty(), b -> setAllCollapsed(anySectionOpen()))
                .bounds(TopButtons.extraIconX(leftPos + TERMINAL_WIDTH), TopButtons.y(topPos), TopButtons.ICON_WIDTH, TopButtons.HEIGHT)
                .build());
        tabButtons.clear();
        for (Tab t : Tab.values()) {
            tabButtons.add(addRenderableWidget(new TabButton(leftPos - 22, topPos + 4 + t.ordinal() * TAB_SPACING,
                    Component.translatable("lazystorage.gui.tab." + t.key), b -> setTab(t))));
        }
        setTab(tab);
        // Above the terminal, right-aligned (decision 64): the view order, then Sort All.
        sortAllButton = addRenderableWidget(Button.builder(Component.empty(), b -> send(ControllerMenu.SORT_ALL, ItemStack.EMPTY))
                .bounds(TopButtons.iconX(leftPos + TERMINAL_WIDTH), TopButtons.y(topPos), TopButtons.ICON_WIDTH, TopButtons.HEIGHT)
                .build());
        // Right of the inventory label: Deposit, then Only stored.
        int buttonY = topPos + inventoryLabelY - 2; // a pixel clear of the grids above and below
        int right = leftPos + TERMINAL_WIDTH - 8;
        onlyStoredButton = addRenderableWidget(Button.builder(Component.empty(), b -> {
                    ClientConfig.setDepositOnlyStored(!ClientConfig.depositOnlyStored());
                    updateDepositButtons();
                })
                .bounds(right - ICON_BUTTON, buttonY, ICON_BUTTON, ICON_BUTTON)
                .build());
        depositButton = addRenderableWidget(Button.builder(Component.empty(),
                        b -> send(ClientConfig.depositOnlyStored() ? ControllerMenu.DEPOSIT_STORED : ControllerMenu.DEPOSIT_INVENTORY, ItemStack.EMPTY))
                .bounds(right - 2 * ICON_BUTTON - 1, buttonY, ICON_BUTTON, ICON_BUTTON)
                .build());
        updateDepositButtons();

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
    public void fillGhostRecipe(RecipeDisplay display) {
        recipeBook.fillGhostRecipe(display);
    }

    @Override
    protected void extractSlots(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        super.extractSlots(graphics);
        recipeBook.extractGhostRecipe(graphics, leftPos, topPos, true);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (draggingMember) {
            int top = topPos + GRID_TOP - 1;
            if (dragMouseY < top + 6) {
                scrollRow = Math.max(0, scrollRow - 1);
            } else if (dragMouseY > top + gridHeight() - 6) {
                scrollRow = Math.min(maxScrollRow(), scrollRow + 1);
            }
        }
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
    protected void slotClicked(@Nullable SlotWidget slot, int slotId, int mouseButton, ContainerInput type) {
        super.slotClicked(slot, slotId, mouseButton, type);
        recipeBook.slotClicked(slot);
    }

    /** Empty crafting slots show the recipe book's ghost ingredients as their tooltip, as in vanilla. */
    @Override
    protected void updateSlotWidgets() {
        List<SlotWidget> widgets = new ArrayList<>();
        for (Slot slot : menu.slots) {
            widgets.add(new SlotWidget(slot, minecraft, imageWidth, leftPos, topPos,
                    SlotWidget.defaultTooltipWithCustomEmpty(minecraft, recipeBook::getGhostSlotTooltip)));
        }
        setSlotWidgets(widgets);
    }

    /** No slot counts as hovered while the recipe book covers the screen. */
    @Override
    @Nullable
    protected SlotWidget getHoveredSlot() {
        return widthTooNarrow && recipeBook.isVisible() ? null : super.getHoveredSlot();
    }

    /** The slot under the mouse, if any. */
    @Nullable
    private Slot hoveredSlot() {
        SlotWidget widget = getHoveredSlot();
        return widget == null ? null : widget.slot();
    }

    @Override
    public boolean charTyped(CharacterEvent event) {

        if (!searchBox.isFocused() && recipeBook.charTyped(event)) {
            return true;
        }
        return super.charTyped(event);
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
    private void drawKeyboardIcon(GuiGraphicsExtractor graphics) {
        int x = searchModeButton.getX() + (searchModeButton.getWidth() - 7) / 2;
        int y = searchModeButton.getY() + (searchModeButton.getHeight() - 5) / 2;
        int body = searchModeButton.isHighlighted() ? 0xFFFFFFA0 : 0xFFE0E0E0;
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

    private void setTab(Tab open) {
        if (open != tab) {
            menu.setClientGroups(List.of()); // don't show the other view's sections until the new ones arrive
        }
        tab = open;
        scrollRow = 0;
        for (int i = 0; i < tabButtons.size(); i++) {
            tabButtons.get(i).active = i != open.ordinal(); // the open tab is shown pressed (inactive)
        }
        sortButton.setVisible(open != Tab.MANAGER && open != Tab.SMELTERS);
        allSectionsButton.setVisible(groupsOpen());
        send(open.action, ItemStack.EMPTY);
    }

    /** The Chest Manager or the Smelters tab: both are lists of linked members, sharing this screen's list code. */
    private static boolean managerOpen() {
        return tab == Tab.MANAGER || tab == Tab.SMELTERS;
    }

    /** The Smelters tab (decision 86): only Smelter connectors, with their furnace status. */
    private static boolean smeltersOpen() {
        return tab == Tab.SMELTERS;
    }

    // ---- data -------------------------------------------------------------------------------------------------

    /** Filtered and sorted view, recomputed only when the contents, query or sort mode change. */
    private List<NetworkEntry> view() {
        List<NetworkEntry> contents = menu.clientContents();
        String query = searchBox.getValue().trim().toLowerCase(Locale.ROOT);
        if (contents != filteredFrom || !query.equals(filteredQuery) || viewSort != filteredSort) {
            if (contents != filteredFrom) {
                TerminalSearch.clearCache();
            }
            List<NetworkEntry> result = new ArrayList<>();
            String[] terms = TerminalSearch.terms(query);
            for (NetworkEntry entry : contents) {
                if (TerminalSearch.matchesAll(entry.prototype(), terms)) {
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

    /**
     * The By Category / By Chest view as rows: each section's header, then its items 9 to a row (none when
     * collapsed). A search shows only matching items, or a whole section when its name matches, and opens
     * collapsed sections. Categories are ordered by name with "Other" last; chests by name.
     */
    private List<Row> rows() {
        List<NetworkGroup> groups = menu.clientGroups();
        String query = searchBox.getValue().trim().toLowerCase(Locale.ROOT);
        if (groups != rowsFrom || !query.equals(rowsQuery) || viewSort != rowsSort || collapsedVersion != rowsCollapsedVersion) {
            if (groups != rowsFrom) {
                TerminalSearch.clearCache();
            }
            List<NetworkGroup> sorted = new ArrayList<>(groups);
            sorted.sort(Comparator.<NetworkGroup>comparingInt(g -> g.key().equals(TerminalGroups.OTHER) ? 1 : 0)
                    .thenComparing(g -> g.name().getString().toLowerCase(Locale.ROOT)));
            String[] terms = TerminalSearch.terms(query);
            Comparator<NetworkEntry> order = comparator(viewSort);
            List<Row> result = new ArrayList<>();
            for (NetworkGroup group : sorted) {
                boolean nameMatches = !query.isEmpty() && group.name().getString().toLowerCase(Locale.ROOT).contains(query);
                List<NetworkEntry> shown = new ArrayList<>();
                for (NetworkEntry entry : group.entries()) {
                    if (nameMatches || TerminalSearch.matchesAll(entry.prototype(), terms)) {
                        shown.add(entry);
                    }
                }
                if (!query.isEmpty() && shown.isEmpty() && !nameMatches) {
                    continue;
                }
                shown.sort(order);
                result.add(new Row(group, null, shown.size()));
                if (isCollapsed(group) && query.isEmpty()) {
                    continue;
                }
                for (int i = 0; i < shown.size(); i += ControllerMenu.GRID_COLUMNS) {
                    result.add(new Row(group, shown.subList(i, Math.min(shown.size(), i + ControllerMenu.GRID_COLUMNS)), shown.size()));
                }
                if (shown.isEmpty() && group.source().isPresent()) {
                    result.add(new Row(group, List.of(), 0)); // an empty chest: a row of empty cells to store into
                }
            }
            rows = result;
            rowsFrom = groups;
            rowsQuery = query;
            rowsSort = viewSort;
            rowsCollapsedVersion = collapsedVersion;
            scrollRow = Math.min(scrollRow, maxScrollRow());
        }
        return rows;
    }

    private static boolean isCollapsed(NetworkGroup group) {
        if (sectionsCollapsed == null) {
            sectionsCollapsed = ClientConfig.sectionsCollapsed();
        }
        return sectionsCollapsed != toggled.contains(group.key());
    }

    private static void toggleCollapsed(NetworkGroup group) {
        if (!toggled.remove(group.key())) {
            toggled.add(group.key());
        }
        collapsedVersion++;
    }

    /** Collapses or expands every section, in both views. */
    private static void setAllCollapsed(boolean collapse) {
        sectionsCollapsed = collapse;
        toggled.clear();
        collapsedVersion++;
    }

    /** Back to the client setting (called when it changes). */
    static void resetSections() {
        sectionsCollapsed = null;
        toggled.clear();
        collapsedVersion++;
    }

    /** True if any section of the open view is expanded (so the all-button collapses). */
    private boolean anySectionOpen() {
        for (NetworkGroup group : menu.clientGroups()) {
            if (!isCollapsed(group)) {
                return true;
            }
        }
        return false;
    }

    private static boolean groupsOpen() {
        return tab == Tab.CATEGORIES || tab == Tab.CHESTS;
    }

    /** The row under the mouse in a sectioned view, or null. */
    @Nullable
    private Row rowAt(double mouseX, double mouseY) {
        if (!tab.grouped() || !isOverGrid(mouseX, mouseY)) {
            return null;
        }
        int index = scrollRow + (int) (mouseY - topPos - GRID_TOP + 1) / 18;
        List<Row> view = rows();
        return index >= 0 && index < view.size() ? view.get(index) : null;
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
        if (managerOpen()) {
            return Math.max(0, managerView().size() - gridRows);
        }
        if (tab.grouped()) {
            return Math.max(0, rows.size() - gridRows);
        }
        return Math.max(0, (filtered.size() + ControllerMenu.GRID_COLUMNS - 1) / ControllerMenu.GRID_COLUMNS - gridRows);
    }

    @Nullable
    private NetworkEntry entryAt(double mouseX, double mouseY) {
        if (tab.grouped()) {
            Row row = rowAt(mouseX, mouseY);
            if (row == null || row.header()) {
                return null;
            }
            int col = (int) (mouseX - leftPos - GRID_LEFT + 1) / 18;
            return col < row.items().size() ? row.items().get(col) : null;
        }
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

    /** The network item under the mouse in the item grid (for JEI/REI's show-recipe keys), or null. */
    @Nullable
    public ItemStack networkStackAt(double mouseX, double mouseY) {
        if (managerOpen() || (recipeBook.isVisible() && widthTooNarrow)) {
            return null;
        }
        NetworkEntry entry = entryAt(mouseX, mouseY);
        return entry == null ? null : entry.prototype();
    }

    /** Screen area of the grid cell under the mouse, or null. */
    @Nullable
    public Rect2i networkCellAt(double mouseX, double mouseY) {
        if (!isOverGrid(mouseX, mouseY) || entryAt(mouseX, mouseY) == null) {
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
        return List.of(new Rect2i(leftPos - 22, topPos + 4, 20, Tab.values().length * TAB_SPACING - 2),
                groupsOpen() ? TopButtons.areaWithExtra(leftPos + TERMINAL_WIDTH, topPos) : TopButtons.area(leftPos + TERMINAL_WIDTH, topPos));
    }

    private int bookTop() {
        return widthTooNarrow ? (height - RecipeBookComponent.IMAGE_HEIGHT) / 2 : topPos;
    }

    // ---- rendering --------------------------------------------------------------------------------------------

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        int progress = menu.sortProgress();
        sortAllButton.active = progress < 0;
        sortAllButton.setTooltip(Tooltip.create(progress < 0
                ? Component.translatable("lazystorage.gui.sort_all").withStyle(ChatFormatting.YELLOW).append("\n")
                        .append(Component.translatable("lazystorage.gui.sort_all.tooltip").withStyle(ChatFormatting.GRAY))
                : Component.translatable("lazystorage.gui.sort_all.running", progress)));
        if (recipeBook.isVisible() && widthTooNarrow) {
            extractTransparentBackground(graphics); // not extractBackground: that draws the terminal too
            graphics.nextStratum();
            recipeBook.extractRenderState(graphics);
        } else {
            extractContents(graphics);
            graphics.nextStratum();
            recipeBook.extractRenderState(graphics);
            if (ClientConfig.terminalSearchAutofocus()) {
                drawKeyboardIcon(graphics);
            }
            drawClearIcon(graphics);
            drawStorageIcons(graphics, menu.sortProgress());
            drawTotal(graphics, mouseX, mouseY);
            for (Tab t : Tab.values()) {
                Button button = tabButtons.get(t.ordinal());
                graphics.item(t.icon(), button.getX() + 2, button.getY() + 2);
            }
            renderTerminalTooltips(graphics, mouseX, mouseY);
        }
        graphics.nextStratum(); // the carried item goes over the book
        extractCarriedItem(graphics);
    }

    /** Total items in the network, worked out again only when new contents arrive. */
    private long totalItems;
    @Nullable
    private List<NetworkEntry> totalFrom;

    /**
     * "27,040 items" above the terminal's top-left corner (decision 83), with the number of item types as a tooltip.
     * The buttons above the terminal sit on the right, so the left is free.
     */
    private void drawTotal(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        List<NetworkEntry> contents = menu.clientContents();
        if (contents != totalFrom) {
            long total = 0;
            for (NetworkEntry entry : contents) {
                total += entry.count();
            }
            totalItems = total;
            totalFrom = contents;
        }
        java.text.NumberFormat format = java.text.NumberFormat.getIntegerInstance();
        Component text = Component.translatable("lazystorage.gui.total_items", format.format(totalItems));
        int x = leftPos + 4;
        int y = TopButtons.y(topPos) + 2;
        graphics.text(font, text, x, y, 0xFFE0E0E0, true);
        if (mouseX >= x && mouseX < x + font.width(text) && mouseY >= y - 1 && mouseY < y + font.lineHeight) {
            graphics.setTooltipForNextFrame(font, Component.translatable("lazystorage.gui.total_items.tooltip",
                    format.format(totalItems), format.format(contents.size())), mouseX, mouseY);
        }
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
    private void drawClearIcon(GuiGraphicsExtractor graphics) {
        int x = clearButton.getX() + 3;
        int y = clearButton.getY() + 3;
        int color = clearButton.isHighlighted() ? 0xFFFFFFA0 : 0xFFE0E0E0;
        for (int i = 0; i < 5; i++) {
            graphics.fill(x + i, y + i, x + i + 1, y + i + 1, color);
            graphics.fill(x + 4 - i, y + i, x + 5 - i, y + i + 1, color);
        }
    }

    private void renderTerminalTooltips(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (draggingMember) {
            return;
        }
        if (managerOpen() && !searchBox.isMouseOver(mouseX, mouseY)) {
            MemberInfo member = memberAt(mouseX, mouseY);
            if (member != null) {
                graphics.setComponentTooltipForNextFrame(font, memberTooltip(member, isOverLocate(mouseX), isOverSort(member, mouseX)), mouseX, mouseY);
            } else {
            }
            return;
        }
        if (searchBox.isMouseOver(mouseX, mouseY) && !managerOpen()) {
            List<FormattedCharSequence> lines = new ArrayList<>();
            lines.add(Component.translatable("lazystorage.gui.search.summary", menu.clientContents().size(), menu.clientChestCount()).getVisualOrderText());
            lines.addAll(font.split(Component.translatable("lazystorage.gui.search.help").withStyle(ChatFormatting.GRAY), 200));
            graphics.setTooltipForNextFrame(font, lines, mouseX, mouseY);
            return;
        }

        Row row = rowAt(mouseX, mouseY);
        if (row != null && row.header()) {
            graphics.setComponentTooltipForNextFrame(font, headerTooltip(row), mouseX, mouseY);
            return;
        }
        NetworkEntry hovered = menu.getCarried().isEmpty() ? entryAt(mouseX, mouseY) : null;
        if (hovered != null) {
            List<Component> lines = new ArrayList<>(getTooltipFromItem(minecraft, hovered.prototype()));
            lines.add(Component.translatable(tab == Tab.CHESTS ? "lazystorage.gui.stored_here" : "lazystorage.gui.stored",
                    NumberFormat.getIntegerInstance().format(hovered.count())).withStyle(ChatFormatting.GOLD));
            graphics.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY);
        } else {
        }
    }

    private List<Component> headerTooltip(Row row) {
        NetworkGroup group = row.group();
        List<Component> lines = new ArrayList<>();
        lines.add(group.name());
        lines.add(Component.translatable("lazystorage.gui.group.summary", NumberFormat.getIntegerInstance().format(group.total()),
                group.entries().size()).withStyle(ChatFormatting.GRAY));
        group.source().ifPresent(pos -> lines.add(Component.translatable("lazystorage.gui.manager.position",
                pos.getX(), pos.getY(), pos.getZ()).withStyle(ChatFormatting.GRAY)));
        if (!searchBox.getValue().trim().isEmpty()) {
            return lines;
        }
        lines.add(Component.translatable(isCollapsed(group) ? "lazystorage.gui.group.expand" : "lazystorage.gui.group.collapse")
                .withStyle(ChatFormatting.YELLOW));
        lines.add(Component.translatable(isCollapsed(group) ? "lazystorage.gui.group.expand_all" : "lazystorage.gui.group.collapse_all")
                .withStyle(ChatFormatting.GRAY));
        if (group.source().isPresent()) {
            lines.add(Component.translatable("lazystorage.gui.group.store_here").withStyle(ChatFormatting.YELLOW));
        }
        return lines;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        super.extractBackground(graphics);
        // Vanilla's 6-row chest background, with its row strip repeated for each grid row.
        graphics.blit(GuiPipeline.TEXTURED, CHEST_BG, leftPos, topPos, 0.0F, 0.0F, TERMINAL_WIDTH, 17, 256, 256);
        for (int r = 0; r < gridRows; r++) {
            graphics.blit(GuiPipeline.TEXTURED, CHEST_BG, leftPos, topPos + 17 + r * 18, 0.0F, 17.0F, TERMINAL_WIDTH, 18, 256, 256);
        }
        graphics.blit(GuiPipeline.TEXTURED, CHEST_BG, leftPos, topPos + gridHeight() + 17, 0.0F, 126.0F, TERMINAL_WIDTH, 96, 256, 256);
        renderCraftingPanel(graphics);

        if (managerOpen()) {
            renderManager(graphics, mouseX, mouseY);
        } else if (tab.grouped()) {
            renderSections(graphics, mouseX, mouseY);
        }
        boolean flat = tab == Tab.ITEMS;
        List<NetworkEntry> view = flat ? view() : List.of();
        int hoveredIndex = flat ? cellIndexAt(mouseX, mouseY) : -1;
        for (int cell = 0; flat && cell < ControllerMenu.GRID_COLUMNS * gridRows; cell++) {
            int index = scrollRow * ControllerMenu.GRID_COLUMNS + cell;
            int x = leftPos + GRID_LEFT + (cell % ControllerMenu.GRID_COLUMNS) * 18;
            int y = topPos + GRID_TOP + (cell / ControllerMenu.GRID_COLUMNS) * 18;
            if (index < view.size()) {
                NetworkEntry entry = view.get(index);
                graphics.item(entry.prototype(), x, y);
                graphics.itemDecorations(font, entry.prototype(), x, y, null); // durability bar etc., no count
                StackCounts.render(graphics, font, StackCounts.compact(entry.count()), x, y);
            }
            if (index == hoveredIndex) {
                SlotHighlight.front(graphics, x, y); // vanilla's hover overlay, drawn above the item
            }
        }

        if (maxScrollRow() > 0) {
            int trackX = leftPos + SCROLLBAR_X;
            int trackY = topPos + GRID_TOP;
            graphics.fill(trackX - 1, trackY - 1, trackX + SCROLLBAR_WIDTH + 1, trackY + gridHeight() + 1, 0xFF373737);
            graphics.fill(trackX, trackY, trackX + SCROLLBAR_WIDTH, trackY + gridHeight(), 0xFF8B8B8B);
            int thumbY = trackY + Math.round((gridHeight() - THUMB_HEIGHT) * (scrollRow / (float) maxScrollRow()));
            graphics.fill(trackX, thumbY, trackX + SCROLLBAR_WIDTH, thumbY + THUMB_HEIGHT, 0xFFC6C6C6);
            graphics.fill(trackX + SCROLLBAR_WIDTH - 1, thumbY, trackX + SCROLLBAR_WIDTH, thumbY + THUMB_HEIGHT, 0xFF555555);
            graphics.fill(trackX, thumbY + THUMB_HEIGHT - 1, trackX + SCROLLBAR_WIDTH, thumbY + THUMB_HEIGHT, 0xFF555555);
        }
    }

    /** The By Category / By Chest view: section headers across the grid, items in the chest-slot cells below them. */
    private void renderSections(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int left = leftPos + GRID_LEFT - 1;
        int top = topPos + GRID_TOP - 1;
        List<Row> view = rows();
        if (view.isEmpty()) {
            graphics.fill(left, top, left + ROW_WIDTH, top + gridHeight(), 0xFF8B8B8B);
            Component empty = Component.translatable(!searchBox.getValue().isEmpty() ? "lazystorage.gui.group.no_match"
                    : tab == Tab.CHESTS ? "lazystorage.gui.group.no_chests" : "lazystorage.gui.group.empty");
            List<FormattedCharSequence> lines = font.split(empty, ROW_WIDTH - 10);
            for (int i = 0; i < lines.size(); i++) {
                graphics.text(font, lines.get(i), left + 5, top + 6 + i * font.lineHeight, 0xFFFFFFFF, false);
            }
            return;
        }
        Row hoveredRow = rowAt(mouseX, mouseY);
        NetworkEntry hoveredEntry = entryAt(mouseX, mouseY);
        for (int r = 0; r < gridRows; r++) {
            int y = top + r * 18;
            if (scrollRow + r >= view.size()) {
                graphics.fill(left, y, left + ROW_WIDTH, y + 18, 0xFF8B8B8B); // below the last section
                continue;
            }
            Row row = view.get(scrollRow + r);
            if (row.header()) {
                renderHeader(graphics, row, left, y, row == hoveredRow);
                continue;
            }
            for (int col = 0; col < row.items().size(); col++) {
                NetworkEntry entry = row.items().get(col);
                int x = left + 1 + col * 18;
                graphics.item(entry.prototype(), x, y + 1);
                graphics.itemDecorations(font, entry.prototype(), x, y + 1, null);
                StackCounts.render(graphics, font, StackCounts.compact(entry.count()), x, y + 1);
                if (entry == hoveredEntry) {
                    SlotHighlight.front(graphics, x, y + 1);
                }
            }
        }
    }

    /**
     * A section header: open/closed arrow, icon, name, item count, and a Lazy Chest's front icon on the right.
     */
    private void renderHeader(GuiGraphicsExtractor graphics, Row row, int left, int y, boolean hovered) {
        NetworkGroup group = row.group();
        graphics.fill(left, y, left + ROW_WIDTH, y + 18, hovered ? 0xFF7A7A7A : 0xFF5E5E5E);
        graphics.fill(left, y + 17, left + ROW_WIDTH, y + 18, 0xFF373737);
        boolean open = !isCollapsed(group) || !searchBox.getValue().trim().isEmpty();
        drawArrow(graphics, left + 3, y + 6, open, hovered ? 0xFFFFFFA0 : 0xFFE0E0E0);
        graphics.item(group.icon(), left + 10, y + 1);
        int right = left + ROW_WIDTH - 4;
        String count = StackCounts.compact(group.total());
        right -= font.width(count);
        graphics.text(font, count, right, y + 5, 0xFFC0C0C0, false);
        int nameLeft = left + 28;
        graphics.text(font, font.plainSubstrByWidth(group.name().getString(), right - 4 - nameLeft), nameLeft, y + 5, 0xFFFFFFFF, true);
    }

    /**
     * Two stacked chevrons, 7x5: pointing up ("collapse all") while any section is open, down ("expand all") when
     * all are collapsed. Also sets the tooltip to match.
     */
    private void drawAllSectionsIcon(GuiGraphicsExtractor graphics) {
        boolean collapse = anySectionOpen();
        allSectionsButton.setTooltip(Tooltip.create(Component.translatable(
                collapse ? "lazystorage.gui.group.collapse_all.button" : "lazystorage.gui.group.expand_all.button")));
        int c = allSectionsButton.isHighlighted() ? 0xFFFFFFA0 : 0xFFE0E0E0;
        int x = allSectionsButton.getX() + 2;
        int y = allSectionsButton.getY() + 3;
        for (int chevron = 0; chevron < 2; chevron++) {
            int top = y + chevron * 3;
            // A 7-wide, 2-tall chevron: the tip row is 3 wide in the middle, the other row has the two ends.
            int tip = collapse ? top : top + 1;
            int ends = collapse ? top + 1 : top;
            graphics.fill(x + 2, tip, x + 5, tip + 1, c);
            graphics.fill(x, ends, x + 2, ends + 1, c);
            graphics.fill(x + 5, ends, x + 7, ends + 1, c);
        }
    }

    /** A small arrow: pointing down when the section is open, right when collapsed. */
    private static void drawArrow(GuiGraphicsExtractor graphics, int x, int y, boolean open, int color) {
        for (int i = 0; i < 3; i++) {
            if (open) {
                graphics.fill(x + i, y + 1 + i, x + 5 - i, y + 2 + i, color);
            } else {
                graphics.fill(x + 1 + i, y + i, x + 2 + i, y + 5 - i, color);
            }
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        // No title: the search box takes the title row.
        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFF404040, false);
        graphics.text(font, Component.translatable("lazystorage.gui.crafting"), PANEL_LEFT + 7, 6, 0xFF404040, false);
    }

    /** The crafting panel: a vanilla-style raised panel with slot frames, an arrow and a big result frame. */
    private void renderCraftingPanel(GuiGraphicsExtractor graphics) {
        drawPanel(graphics, leftPos + PANEL_LEFT, topPos, PANEL_WIDTH, PANEL_HEIGHT);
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

    /** Deposit's and Only stored's tooltips follow the saved mode (decision 63). */
    private void updateDepositButtons() {
        boolean only = ClientConfig.depositOnlyStored();
        depositButton.setTooltip(Tooltip.create(Component.translatable("lazystorage.gui.deposit").withStyle(ChatFormatting.YELLOW)
                .append("\n").append(Component.translatable(only ? "lazystorage.gui.deposit.tooltip.stored"
                        : "lazystorage.gui.deposit.tooltip").withStyle(ChatFormatting.GRAY))));
        onlyStoredButton.setTooltip(Tooltip.create(Component.translatable("lazystorage.gui.deposit.only_stored")
                .withStyle(ChatFormatting.YELLOW).append("\n").append(Component.translatable(only
                        ? "lazystorage.gui.deposit.only_stored.on" : "lazystorage.gui.deposit.only_stored.off")
                        .withStyle(ChatFormatting.GRAY))));
    }

    /**
     * Pixel icons on the three buttons (7x7 each):
     * <pre>
     * Deposit        Only stored    Sort All
     * ...#...        #######        #######
     * ...#...        .#####.        .......
     * .#.#.#.        ..###..        #####..
     * ..###..        ...#...        .......
     * ...#...        ...#...        ###....
     * #.....#        ...#...        .......
     * #######        ....... (lit green when on)
     * </pre>
     * Sort All shows a progress bar along its bottom while sorting.
     */
    private void drawStorageIcons(GuiGraphicsExtractor graphics, int progress) {
        int idle = 0xFFE0E0E0;
        int hover = 0xFFFFFFA0;

        int x = depositButton.getX() + 2;
        int y = depositButton.getY() + 2;
        int c = depositButton.isHighlighted() ? hover : idle;
        // An arrow up out of a tray: from the inventory (below) into the network (above).
        graphics.fill(x + 3, y, x + 4, y + 5, c);
        graphics.fill(x + 2, y + 1, x + 5, y + 2, c);
        graphics.fill(x + 1, y + 2, x + 2, y + 3, c);
        graphics.fill(x + 5, y + 2, x + 6, y + 3, c);
        graphics.fill(x, y + 5, x + 1, y + 7, c);
        graphics.fill(x + 6, y + 5, x + 7, y + 7, c);
        graphics.fill(x, y + 6, x + 7, y + 7, c);

        x = onlyStoredButton.getX() + 2;
        y = onlyStoredButton.getY() + 2;
        c = ClientConfig.depositOnlyStored() ? 0xFF55FF55 : onlyStoredButton.isHighlighted() ? hover : 0xFF8A8A8A;
        graphics.fill(x, y, x + 7, y + 1, c);
        graphics.fill(x + 1, y + 1, x + 6, y + 2, c);
        graphics.fill(x + 2, y + 2, x + 5, y + 3, c);
        graphics.fill(x + 3, y + 3, x + 4, y + 6, c);

        TopButtons.drawSortIcon(graphics, sortAllButton, progress >= 0);
        if (allSectionsButton.isVisible()) {
            drawAllSectionsIcon(graphics);
        }
        if (progress >= 0) {
            int left = sortAllButton.getX() + 2;
            int width = sortAllButton.getWidth() - 4;
            int bottom = sortAllButton.getY() + sortAllButton.getHeight() - 1;
            graphics.fill(left, bottom - 2, left + width, bottom, 0xFF303030);
            graphics.fill(left, bottom - 2, left + width * progress / 100, bottom, 0xFF55FF55);
        }
    }

    /** A vanilla-style raised panel. */
    private static void drawPanel(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        graphics.fill(x + 1, y, x + width - 1, y + height, 0xFF000000);
        graphics.fill(x, y + 1, x + width, y + height - 1, 0xFF000000);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xFF555555);
        graphics.fill(x + 1, y + 1, x + width - 2, y + height - 2, 0xFFFFFFFF);
        graphics.fill(x + 2, y + 2, x + width - 2, y + height - 2, PANEL_COLOR);
    }

    /** A recessed vanilla slot frame of {@code size} pixels. */
    private static void drawSlotFrame(GuiGraphicsExtractor graphics, int x, int y, int size) {
        graphics.fill(x, y, x + size, y + size, 0xFF373737);
        graphics.fill(x + 1, y + 1, x + size, y + size, 0xFFFFFFFF);
        graphics.fill(x + 1, y + 1, x + size - 1, y + size - 1, 0xFF8B8B8B);
    }

    // ---- input ------------------------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();

        shiftDraggedSlots.clear();
        shiftDraggedItems.clear();
        if (button == InputConstants.MOUSE_BUTTON_LEFT && event.hasShiftDown()) {
            // The click itself moves this one; a shift + drag from here moves the rest (see mouseDragged).
            NetworkEntry entry = managerOpen() ? null : entryAt(mouseX, mouseY);
            if (entry != null) {
                shiftDraggedItems.add(new DraggedItem(entry.prototype(), dragSource(mouseX, mouseY)));
            } else if (hoveredSlot() != null) {
                shiftDraggedSlots.add(hoveredSlot());
            }
        }
        if (recipeBook.mouseClicked(event, doubleClick)) {
            setFocused(recipeBook);
            return true;
        }
        if (widthTooNarrow && recipeBook.isVisible()) {
            return true;
        }
        if (isOverGrid(mouseX, mouseY)) {
            searchBox.setFocused(false);
            if (managerOpen()) {
                MemberInfo member = memberAt(mouseX, mouseY);
                if (button == InputConstants.MOUSE_BUTTON_LEFT && member != null && canDrag(member) && !isOverLocate(mouseX) && !isOverSort(member, mouseX)) {
                    pressedMember = member; // a click (edit) or the start of a drag: decided on release
                    pressedY = mouseY;
                    dragMouseY = mouseY;
                    draggingMember = false;
                } else {
                    clickMember(member, mouseX, button);
                }
            } else if (tab.grouped()) {
                clickSection(rowAt(mouseX, mouseY), entryAt(mouseX, mouseY), button);
            } else {
                clickGrid(entryAt(mouseX, mouseY), button, null);
            }
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT && isOverScrollbar(mouseX, mouseY)) {
            draggingScrollbar = true;
            scrollToMouse(mouseY);
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_RIGHT && searchBox.isMouseOver(mouseX, mouseY)) {
            searchBox.setValue(""); // right-click clears the search, like the creative inventory
            setFocused(searchBox);
            searchBox.setFocused(true);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    /**
     * A click in the item grid. {@code source} is the chest's position in the By Chest view: taking then uses only
     * that chest, and storing puts the item straight into it.
     */
    private void clickGrid(@Nullable NetworkEntry entry, int button, @Nullable BlockPos source) {
        ItemStack carried = menu.getCarried();
        ItemStack prototype = entry == null ? ItemStack.EMPTY : entry.prototype();
        // Like a chest slot (decision 95): click picks up a stack, holding an item stores it.
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            if (entry != null && minecraft.hasShiftDown()) {
                send(minecraft.hasControlDown() ? ControllerMenu.TAKE_ALL : ControllerMenu.TAKE_STACK, prototype, source);
            } else if (entry != null && minecraft.hasControlDown()) {
                send(ControllerMenu.TAKE_ONE, prototype, source);
            } else if (!carried.isEmpty()) {
                send(ControllerMenu.INSERT_CARRIED, ItemStack.EMPTY, source);
            } else if (entry != null) {
                send(ControllerMenu.TAKE_TO_CURSOR, prototype, source);
            }
        } else if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
            if (!carried.isEmpty()) {
                send(ControllerMenu.INSERT_ONE_CARRIED, ItemStack.EMPTY, source);
            } else if (entry != null) {
                send(ControllerMenu.TAKE_HALF, prototype, source);
            }
        }
    }

    /**
     * A click in a sectioned view. On a header: holding an item in the By Chest view stores it in that chest,
     * otherwise it opens or collapses the section. On items: as in the All Items grid.
     */
    private void clickSection(@Nullable Row row, @Nullable NetworkEntry entry, int button) {
        if (row == null) {
            if (!menu.getCarried().isEmpty()) {
                clickGrid(null, button, null); // below the last section: store through the routing rules
            }
            return;
        }
        BlockPos source = row.group().source().orElse(null);
        if (row.header()) {
            if (!menu.getCarried().isEmpty() && source != null) {
                clickGrid(null, button, source);
            } else if (button == InputConstants.MOUSE_BUTTON_LEFT && searchBox.getValue().trim().isEmpty()) {
                if (minecraft.hasShiftDown()) {
                    setAllCollapsed(!isCollapsed(row.group())); // Shift: every section follows this one
                } else {
                    toggleCollapsed(row.group());
                }
                minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                        net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK));
            }
            return;
        }
        clickGrid(entry, button, source);
    }

    // ---- Chest Manager ----------------------------------------------------------------------------------------

    /** Linked storages matching the search, Filtered first (SPEC.md 5.2 order), then by priority and name. */
    /** See {@link #ranks}. */
    private java.util.Map<BlockPos, Integer> managerRanks = java.util.Map.of();
    /** The tab {@link #managerView} was built for. */
    @Nullable
    private Tab managerViewTab;

    private List<MemberInfo> managerView() {
        List<MemberInfo> members = menu.clientMembers();
        String query = searchBox.getValue().trim().toLowerCase(Locale.ROOT);
        if (members != managerViewFrom || !query.equals(managerQuery) || tab != managerViewTab) {
            List<MemberInfo> result = new ArrayList<>();
            for (MemberInfo member : members) {
                // Smelters have their own tab; the Chest Manager lists storages.
                if (member.smelter() == smeltersOpen()
                        && (query.isEmpty() || member.name().getString().toLowerCase(Locale.ROOT).contains(query))) {
                    result.add(member);
                }
            }
            result.sort(Comparator.<MemberInfo>comparingInt(m -> m.online() ? 0 : 1)
                    .thenComparingInt(m -> roleRank(m.rules().role()))
                    .thenComparing(Comparator.comparingInt((MemberInfo m) -> m.rules().priority()).reversed())
                    .thenComparing(m -> m.name().getString().toLowerCase(Locale.ROOT)));
            managerView = result;
            managerRanks = ranks(members);
            managerViewFrom = members;
            managerViewTab = tab;
            managerQuery = query;
            scrollRow = Math.min(scrollRow, Math.max(0, result.size() - gridRows));
        }
        return managerView;
    }

    /** Each loaded storage's place in the full (unsearched) list, 1 = filled first: its priority (decision 80). */
    private static java.util.Map<BlockPos, Integer> ranks(List<MemberInfo> members) {
        List<MemberInfo> online = new ArrayList<>();
        for (MemberInfo member : members) {
            if (member.online() && !member.smelter()) {
                online.add(member);
            }
        }
        online.sort(Comparator.<MemberInfo>comparingInt(m -> roleRank(m.rules().role()))
                .thenComparing(Comparator.comparingInt((MemberInfo m) -> m.rules().priority()).reversed())
                .thenComparing(m -> m.name().getString().toLowerCase(Locale.ROOT)));
        java.util.Map<BlockPos, Integer> ranks = new java.util.HashMap<>();
        for (int i = 0; i < online.size(); i++) {
            ranks.put(online.get(i).pos(), i + 1);
        }
        return ranks;
    }

    private static int roleRank(StorageRole role) {
        return role.managerRank();
    }

    private static int roleColor(StorageRole role) {
        return switch (role) {
            case FILTERED -> 0x2B5FA8;
            case OVERFLOW -> 0xA0601E;
            case GENERAL -> 0x2F7A2F;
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

    /** Only Lazy Chests that are loaded can be sorted from here (SPEC.md 6.2). */
    private static boolean canSort(MemberInfo member) {
        return member.online() && member.totalSlots() > 0;
    }

    /** The sort button, or a Smelter's on/off button in the same place. */
    private boolean isOverSort(MemberInfo member, double mouseX) {
        double x = mouseX - leftPos - GRID_LEFT;
        return (canSort(member) || member.smelter() && member.online()) && x >= SORT_X - 1 && x < LOCATE_X - 1;
    }

    /**
     * A Smelters tab row: name, status line ("Cooking 62%", "Out of fuel"...), the input and fuel slots as items,
     * the on/off button and Locate.
     */
    private void renderSmelterRow(GuiGraphicsExtractor graphics, MemberInfo member, int left, int y, boolean hovered, int mouseX) {
        SmelterStatus status = member.status();
        int slotsX = left + SORT_X - 36;
        graphics.text(font, font.plainSubstrByWidth(member.name().getString(), slotsX - left - 22), left + 20, y + 1, 0xFFFFFFFF, true);
        graphics.text(font, font.plainSubstrByWidth(smelterState(status).getString(), slotsX - left - 22), left + 20, y + 10,
                net.minecraft.util.ARGB.opaque(smelterStateColor(status.state())), false);
        if (!status.input().isEmpty()) {
            graphics.item(status.input(), slotsX, y + 1);
            graphics.itemDecorations(font, status.input(), slotsX, y + 1);
        }
        if (!status.fuel().isEmpty()) {
            graphics.item(status.fuel(), slotsX + 17, y + 1);
            graphics.itemDecorations(font, status.fuel(), slotsX + 17, y + 1);
        }
        boolean on = member.rules().role() != StorageRole.MANUAL;
        drawPowerIcon(graphics, left + SORT_X + 1, y + 5, on, hovered && isOverSort(member, mouseX));
        drawLocateIcon(graphics, left + LOCATE_X + 2, y + 5, hovered && isOverLocate(mouseX));
    }

    /** "Cooking 62%", "Idle", "Out of fuel", "Output full", "Off". */
    private static Component smelterState(SmelterStatus status) {
        return switch (status.state()) {
            case SmelterStatus.STATE_COOKING -> status.progress() >= 0
                    ? Component.translatable("lazystorage.gui.smelters.cooking_progress", status.progress())
                    : Component.translatable("lazystorage.gui.smelters.cooking");
            case SmelterStatus.STATE_IDLE -> Component.translatable("lazystorage.gui.smelters.idle");
            case SmelterStatus.STATE_NO_FUEL -> Component.translatable("lazystorage.gui.smelters.no_fuel");
            case SmelterStatus.STATE_OUTPUT_FULL -> Component.translatable("lazystorage.gui.smelters.output_full");
            case SmelterStatus.STATE_OFF -> Component.translatable("lazystorage.gui.smelters.off");
            case SmelterStatus.STATE_CANNOT_COOK -> Component.translatable("lazystorage.gui.smelters.cannot_cook");
            default -> Component.empty();
        };
    }

    private static int smelterStateColor(int state) {
        return switch (state) {
            case SmelterStatus.STATE_COOKING -> 0xFF1E6E1E;
            case SmelterStatus.STATE_NO_FUEL, SmelterStatus.STATE_OUTPUT_FULL, SmelterStatus.STATE_CANNOT_COOK -> 0xFFA02020;
            case SmelterStatus.STATE_OFF -> 0xFF606060;
            default -> 0xFF404040;
        };
    }

    /**
     * A 7x7 power symbol: green when the smelter is on, grey when off; yellow while hovered.
     * <pre>
     * ...#...
     * .#.#.#.
     * #..#..#
     * #.....#
     * #.....#
     * .#...#.
     * ..###..
     * </pre>
     */
    private static void drawPowerIcon(GuiGraphicsExtractor graphics, int x, int y, boolean on, boolean hovered) {
        int c = hovered ? 0xFFFFFF60 : on ? 0xFF55DD55 : 0xFF707070;
        graphics.fill(x + 3, y, x + 4, y + 3, c);
        graphics.fill(x + 1, y + 1, x + 2, y + 2, c);
        graphics.fill(x + 5, y + 1, x + 6, y + 2, c);
        graphics.fill(x, y + 2, x + 1, y + 5, c);
        graphics.fill(x + 6, y + 2, x + 7, y + 5, c);
        graphics.fill(x + 1, y + 5, x + 2, y + 6, c);
        graphics.fill(x + 5, y + 5, x + 6, y + 6, c);
        graphics.fill(x + 2, y + 6, x + 5, y + 7, c);
    }

    private void renderManager(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int left = leftPos + GRID_LEFT - 1;
        int top = topPos + GRID_TOP - 1;
        graphics.fill(left, top, left + ROW_WIDTH, top + gridHeight(), 0xFF8B8B8B);
        List<MemberInfo> view = managerView();
        if (view.isEmpty()) {
            Component empty = Component.translatable(!searchBox.getValue().isEmpty() ? "lazystorage.gui.manager.no_match"
                    : smeltersOpen() ? "lazystorage.gui.smelters.empty" : "lazystorage.gui.manager.empty");
            List<FormattedCharSequence> lines = font.split(empty, ROW_WIDTH - 10);
            for (int i = 0; i < lines.size(); i++) {
                graphics.text(font, lines.get(i), left + 5, top + 6 + i * font.lineHeight, 0xFFFFFFFF, false);
            }
            return;
        }
        MemberInfo hovered = draggingMember ? null : memberAt(mouseX, mouseY);
        for (int row = 0; row < gridRows && scrollRow + row < view.size(); row++) {
            MemberInfo member = view.get(scrollRow + row);
            int y = top + row * 18;
            boolean lifted = draggingMember && pressedMember != null && member.pos().equals(pressedMember.pos());
            graphics.fill(left, y, left + ROW_WIDTH, y + 18, lifted ? 0xFF6F6F6F
                    : member == hovered ? 0xFFA8A8A8 : (row % 2 == 0 ? 0xFF9A9A9A : 0xFF8F8F8F));
            graphics.item(member.icon(), left + 1, y + 1);
            if (member.smelter()) {
                renderSmelterRow(graphics, member, left, y, member == hovered, mouseX);
                continue;
            }
            int nameRight = left + LOCATE_X - 2;
            if (member.totalSlots() > 0) {
                String slots = member.usedSlots() + "/" + member.totalSlots();
                nameRight = left + SORT_X - 3 - font.width(slots);
                graphics.text(font, slots, nameRight, y + 1, 0xFFE0E0E0, false);
                nameRight -= 3;
            }
            graphics.text(font, font.plainSubstrByWidth(member.name().getString(), nameRight - left - 20), left + 20, y + 1, 0xFFFFFFFF, true);
            StorageRole shownRole = member.smelter() && member.rules().role() == StorageRole.OVERFLOW ? StorageRole.GENERAL : member.rules().role();
            // Clipped before the row's icons, so a long summary never runs off the terminal.
            int summaryWidth = (canSort(member) ? SORT_X - 3 : LOCATE_X - 2) - 20;
            graphics.text(font, font.plainSubstrByWidth(summary(member).getString(), summaryWidth),
                    left + 20, y + 10, net.minecraft.util.ARGB.opaque(member.online() ? roleColor(shownRole) | 0xFF000000 : 0xFF505050), false);
            if (canSort(member)) {
                drawSortIcon(graphics, left + SORT_X + 1, y + 6, member == hovered && isOverSort(member, mouseX));
            }
            drawLocateIcon(graphics, left + LOCATE_X + 2, y + 5, member == hovered && isOverLocate(mouseX));
        }
        if (draggingMember && pressedMember != null) {
            int target = dropIndex(pressedMember, dragMouseY);
            int lineY = top + (target - scrollRow) * 18;
            if (lineY >= top - 1 && lineY <= top + gridHeight()) {
                graphics.fill(left, lineY - 1, left + ROW_WIDTH, lineY + 1, 0xFFFFFF60);
            }
            // The lifted row follows the mouse.
            int ghostY = (int) dragMouseY - 9;
            graphics.nextStratum(); // the lifted row floats over the list
            graphics.pose().pushMatrix();
            graphics.fill(left, ghostY, left + ROW_WIDTH, ghostY + 18, 0xC0303030);
            graphics.item(pressedMember.icon(), left + 1, ghostY + 1);
            graphics.text(font, font.plainSubstrByWidth(pressedMember.name().getString(), ROW_WIDTH - 24), left + 20, ghostY + 5, 0xFFFFFFFF, true);
            graphics.pose().popMatrix();
        }
    }

    /** Rows can be dragged when the storage is loaded and no search is narrowing the list. */
    private boolean canDrag(MemberInfo member) {
        return member.online() && !member.smelter() && searchBox.getValue().trim().isEmpty();
    }

    /** What's in the furnace, and why it's stuck when it is. */
    private static void smelterTooltip(MemberInfo member, List<Component> lines) {
        SmelterStatus status = member.status();
        addSlotLine(lines, "lazystorage.gui.smelters.input", status.input());
        addSlotLine(lines, "lazystorage.gui.smelters.fuel", status.fuel());
        addSlotLine(lines, "lazystorage.gui.smelters.output", status.output());
        if (member.rules().role() == StorageRole.FILTERED) {
            if (member.rules().fullBatches()) {
                lines.add(Component.translatable("lazystorage.gui.smelters.full_batches").withStyle(ChatFormatting.DARK_GRAY));
            }
            if (member.rules().stockLimit() > 0) {
                lines.add(Component.translatable("lazystorage.gui.smelters.stock", member.rules().stockLimit()).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        String why = switch (status.state()) {
            case SmelterStatus.STATE_NO_FUEL -> member.rules().keepFuel() ? "lazystorage.gui.smelters.no_fuel.network"
                    : "lazystorage.gui.smelters.no_fuel.off";
            case SmelterStatus.STATE_OUTPUT_FULL -> member.rules().collectOutput() ? "lazystorage.gui.smelters.output_full.network"
                    : "lazystorage.gui.smelters.output_full.off";
            case SmelterStatus.STATE_IDLE -> member.rules().role() == StorageRole.FILTERED ? "lazystorage.gui.smelters.idle.filtered"
                    : "lazystorage.gui.smelters.idle.general";
            case SmelterStatus.STATE_CANNOT_COOK -> "lazystorage.gui.smelters.cannot_cook.why";
            default -> null;
        };
        if (why != null) {
            lines.add(Component.translatable(why).withStyle(ChatFormatting.GOLD));
        }
    }

    private static void addSlotLine(List<Component> lines, String key, ItemStack stack) {
        if (!stack.isEmpty()) {
            lines.add(Component.translatable(key, stack.getHoverName(), stack.getCount()).withStyle(ChatFormatting.GRAY));
        }
    }

    /** The [start, end) range of rows sharing the dragged row's role (drags stay inside it). */
    private int[] roleRange(MemberInfo member) {
        List<MemberInfo> view = managerView();
        int start = -1;
        int end = -1;
        for (int i = 0; i < view.size(); i++) {
            MemberInfo m = view.get(i);
            if (m.online() && m.rules().role() == member.rules().role()) {
                if (start < 0) {
                    start = i;
                }
                end = i + 1;
            }
        }
        return new int[]{Math.max(0, start), Math.max(0, end)};
    }

    /** The row boundary (0 = above the first row) the dragged row would drop at, kept within its role. */
    private int dropIndex(MemberInfo member, double mouseY) {
        int top = topPos + GRID_TOP - 1;
        int boundary = (int) Math.floor((mouseY - top) / 18.0 + 0.5) + scrollRow;
        int[] range = roleRange(member);
        return Math.max(range[0], Math.min(range[1], boundary));
    }

    /** Sends the role's new order; the server renumbers priorities to match (decision 62). */
    private void dropMember(MemberInfo member, double mouseY) {
        List<MemberInfo> view = managerView();
        int[] range = roleRange(member);
        List<BlockPos> order = new ArrayList<>();
        for (int i = range[0]; i < range[1]; i++) {
            order.add(view.get(i).pos());
        }
        int from = order.indexOf(member.pos());
        int to = dropIndex(member, mouseY) - range[0];
        if (from < 0) {
            return;
        }
        if (to > from) {
            to--;
        }
        if (to == from) {
            return;
        }
        order.add(to, order.remove(from));
        Services.PLATFORM.sendToServer(new com.lazystorage.network.ReorderMembersPayload(order));
    }

    /** "#2 · Filters: 3", "#5 · General", or "Not loaded". */
    private Component summary(MemberInfo member) {
        if (!member.online()) {
            return Component.translatable("lazystorage.gui.manager.offline");
        }
        return com.lazystorage.routing.RulesSummary.forManager(member.rules(), managerRanks.getOrDefault(member.pos(), 0), member.smelter());
    }

    private List<Component> memberTooltip(MemberInfo member, boolean overLocate, boolean overSort) {
        List<Component> lines = new ArrayList<>();
        lines.add(member.name());
        BlockPos pos = member.pos();
        lines.add(Component.translatable("lazystorage.gui.manager.position", pos.getX(), pos.getY(), pos.getZ()).withStyle(ChatFormatting.GRAY));
        if (member.online() && member.rules().onlyExisting() && !member.smelter()) {
            lines.add(Component.translatable("lazystorage.gui.rules.only_existing").withStyle(ChatFormatting.GRAY));
        }
        if (member.smelter() && member.online()) {
            smelterTooltip(member, lines);
        }
        lines.add(Component.translatable(overLocate ? "lazystorage.gui.manager.locate"
                : overSort ? (member.smelter() ? "lazystorage.gui.smelters.toggle" : "lazystorage.gui.manager.sort") : member.online()
                ? "lazystorage.gui.manager.edit" : "lazystorage.gui.manager.offline_edit").withStyle(ChatFormatting.YELLOW));
        if (!overLocate && !overSort && canDrag(member)) {
            lines.add(Component.translatable("lazystorage.gui.manager.drag").withStyle(ChatFormatting.YELLOW));
        }
        return lines;
    }

    private void clickMember(@Nullable MemberInfo member, double mouseX, int button) {
        if (member == null || button != InputConstants.MOUSE_BUTTON_LEFT || minecraft == null || minecraft.player == null) {
            return;
        }
        if (isOverLocate(mouseX)) {
            LinkHighlights.locate(member.pos());
            BlockPos pos = member.pos();
            int distance = (int) Math.round(Math.sqrt(minecraft.player.blockPosition().distSqr(pos)));
            minecraft.player.sendSystemMessage(Component.translatable("lazystorage.message.located",
                    member.name(), pos.getX(), pos.getY(), pos.getZ(), distance));
            minecraft.player.playSound(net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP, 0.4f, 1.4f);
            minecraft.player.closeContainer();
        } else if (isOverSort(member, mouseX)) {
            Services.PLATFORM.sendToServer(new EditMemberPayload(member.pos(),
                    member.smelter() ? EditMemberPayload.TOGGLE_SMELTER : EditMemberPayload.SORT));
        } else if (member.online()) {
            Services.PLATFORM.sendToServer(new EditMemberPayload(member.pos(), EditMemberPayload.EDIT));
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
    private static void drawLocateIcon(GuiGraphicsExtractor graphics, int x, int y, boolean hovered) {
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

    /**
     * A 7x5 "sort" mark (bars getting shorter), for the Chest Manager's Sort button.
     * <pre>
     * #######
     * .
     * #####
     * .
     * ###
     * </pre>
     */
    private static void drawSortIcon(GuiGraphicsExtractor graphics, int x, int y, boolean hovered) {
        int color = hovered ? 0xFFFFFF60 : 0xFFE0E0E0;
        graphics.fill(x, y, x + 7, y + 1, color);
        graphics.fill(x, y + 2, x + 5, y + 3, color);
        graphics.fill(x, y + 4, x + 3, y + 5, color);
    }

    private void send(int action, ItemStack prototype) {
        send(action, prototype, null);
    }

    private void send(int action, ItemStack prototype, @Nullable BlockPos source) {
        Services.PLATFORM.sendToServer(new ControllerActionPayload(action, prototype, Optional.ofNullable(source)));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();

        if (pressedMember != null) {
            dragMouseY = mouseY;
            if (!draggingMember && Math.abs(mouseY - pressedY) > 4) {
                draggingMember = true;
            }
            return true;
        }
        if (draggingScrollbar) {
            scrollToMouse(mouseY);
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT && event.hasShiftDown() && menu.getCarried().isEmpty() && shiftDrag(mouseX, mouseY)) {
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    /**
     * Shift + drag, like shift-clicking every cell the mouse passes over once: over the terminal's items it takes a
     * stack of each (from that chest in the By Chest view); over your inventory it stores each stack. Only the main
     * inventory and hotbar, never the crafting grid or its result. Returns whether the mouse is over either area.
     */
    private boolean shiftDrag(double mouseX, double mouseY) {
        if (isOverGrid(mouseX, mouseY)) {
            NetworkEntry entry = managerOpen() ? null : entryAt(mouseX, mouseY);
            BlockPos source = dragSource(mouseX, mouseY);
            if (entry != null && shiftDraggedItems.stream().noneMatch(d -> d.matches(entry.prototype(), source))) {
                shiftDraggedItems.add(new DraggedItem(entry.prototype(), source));
                send(ControllerMenu.TAKE_STACK, entry.prototype(), source);
            }
            return true;
        }
        SlotWidget widget = getHoveredSlot();
        Slot slot = widget == null ? null : widget.slot();
        if (MOUSE_TWEAKS || slot == null || slot.index < ControllerMenu.INV_SLOT_START || slot.index >= ControllerMenu.INV_SLOT_END) {
            return false;
        }
        if (slot.hasItem() && shiftDraggedSlots.add(slot)) {
            slotClicked(widget, slot.index, 0, ContainerInput.QUICK_MOVE);
        }
        return true;
    }

    /** The chest under the mouse in the By Chest view (null elsewhere: the whole network). */
    @Nullable
    private BlockPos dragSource(double mouseX, double mouseY) {
        Row row = tab == Tab.CHESTS ? rowAt(mouseX, mouseY) : null;
        return row == null ? null : row.group().source().orElse(null);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();

        ButtonFocus.release(this);
        shiftDraggedSlots.clear();
        shiftDraggedItems.clear();
        if (pressedMember != null && button == InputConstants.MOUSE_BUTTON_LEFT) {
            MemberInfo member = pressedMember;
            boolean dragged = draggingMember;
            pressedMember = null;
            draggingMember = false;
            if (dragged) {
                dropMember(member, mouseY);
            } else {
                clickMember(member, mouseX, button);
            }
            return true;
        }
        draggingScrollbar = false;
        return super.mouseReleased(event);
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
    public boolean keyPressed(KeyEvent event) {
        int keyCode = event.key();
        int scanCode = event.keycode();
        int modifiers = event.modifiers();

        if (searchBox.isFocused() && keyCode != InputConstants.KEY_ESCAPE) {
            searchBox.keyPressed(event);
            return true; // so typing "e" doesn't close the screen
        }
        if (recipeBook.keyPressed(event)) {
            return true;
        }
        return super.keyPressed(event);
    }

    /** Outside means outside the terminal, its scrollbar, the crafting panel and the recipe book. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY) {
        int guiLeft = leftPos;
        int guiTop = topPos;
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
        float fraction = (float) (mouseY - topPos - GRID_TOP - THUMB_HEIGHT / 2.0) / (gridHeight() - THUMB_HEIGHT);
        scrollRow = Math.round(Math.max(0, Math.min(1, fraction)) * maxScrollRow());
    }

    private boolean isOverGrid(double mouseX, double mouseY) {
        return mouseX >= leftPos + GRID_LEFT - 1 && mouseX < leftPos + GRID_LEFT - 1 + ControllerMenu.GRID_COLUMNS * 18
                && mouseY >= topPos + GRID_TOP - 1 && mouseY < topPos + GRID_TOP - 1 + gridHeight();
    }

    private boolean isOverScrollbar(double mouseX, double mouseY) {
        return maxScrollRow() > 0 && mouseX >= leftPos + SCROLLBAR_X - 1 && mouseX < leftPos + SCROLLBAR_X + SCROLLBAR_WIDTH + 1
                && mouseY >= topPos + GRID_TOP && mouseY < topPos + GRID_TOP + gridHeight();
    }
}
