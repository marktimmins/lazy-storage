package com.lazystorage.client;

import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import com.lazystorage.network.RulesActionPayload;
import com.lazystorage.chest.FrontIcon;
import com.lazystorage.network.RulesStatePayload;
import com.lazystorage.platform.Services;
import com.lazystorage.registry.ModRegistry;
import com.lazystorage.routing.Category;
import com.lazystorage.routing.FilterEntry;
import com.lazystorage.routing.StorageRole;
import com.lazystorage.routing.StorageRules;
import com.lazystorage.routing.StorageRulesMenu;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Rules editor for one storage (SPEC.md 5.1): label, role, priority, "only items it already holds", and for Filtered
 * storages the whitelist/blacklist switch and the filters.
 * <ul>
 *     <li>Filter grid: click with an item to add it, click an empty slot to pick from every item, click an entry to
 *     cycle it (item, tags, mod, categories), right-click to remove. Shift-clicking an item in your inventory adds it
 *     too. The grid always keeps one free slot: it grows a row at a time (the panel grows upwards) and scrolls past
 *     {@link #MAX_VISIBLE_ROWS} rows.</li>
 *     <li>The text box adds {@code #tag}, {@code @mod}, {@code %category} or an item id; the Category button opens a
 *     picker.</li>
 *     <li>Opened from a Lazy Chest, tabs on the left switch back to the chest's items.</li>
 * </ul>
 * Editor coordinates are relative to the panel top ({@link #panelTop()}), which sits {@link #extra} pixels above
 * {@code topPos} when the grid has grown; the player inventory stays where the menu put it, relative to
 * {@code topPos}.
 */
public class StorageRulesScreen extends AbstractContainerScreen<StorageRulesMenu> {

    private static final Identifier CHEST_BG = Identifier.withDefaultNamespace("textures/gui/container/generic_54.png");
    private static final int PANEL_COLOR = 0xFFC6C6C6;
    private static final int GRID_LEFT = 8;
    /** Top of the filter grid in editor coordinates. */
    private static final int GRID_TOP = 124;
    private static final int GRID_COLUMNS = 9;
    private static final int MIN_ROWS = 2;
    private static final int MAX_VISIBLE_ROWS = 4;
    private static final int ADD_ROW_Y = 109;
    private static final int CHECKBOX_X = 8;
    private static final int CHECKBOX_Y = 67;
    private static final int LOCK_Y = 81;
    /** Auto-sort is the only checkbox a Manual storage has: it goes where the priority row would be. */
    private static final int AUTO_SORT_Y = 95;
    private static final int MANUAL_AUTO_SORT_Y = 49;
    /** Pickers cover the editor from the role row down to the bottom of the grid. */
    private static final int PICKER_TOP = 31;
    private static final int PICKER_ROW = 11;
    private static final int SCROLLBAR_X = 176 + 2;
    private static final int SCROLLBAR_WIDTH = 8;
    private static final int THUMB_HEIGHT = 15;
    private static final String ONLY_EXISTING_KEY = "lazystorage.gui.rules.only_existing";
    private static final String LOCKED_KEY = "lazystorage.gui.rules.locked";
    private static final String AUTO_SORT_KEY = "lazystorage.gui.rules.auto_sort";
    /** A Filtered smelter's third checkbox, where storages have auto-sort (decision 88). */
    private static final String FULL_BATCHES_KEY = "lazystorage.gui.rules.full_batches";

    /** A Filtered smelter: it takes items from the network, so it has full batches and a stock limit (decision 88). */
    private boolean smelterFeeds() {
        return state().smelter() && rules().role() == StorageRole.FILTERED;
    }

    /** The first storage checkbox, or "Add fuel when needed" on a Smelter (decision 84). */
    private String firstKey() {
        return state().smelter() ? "lazystorage.gui.rules.keep_fuel" : ONLY_EXISTING_KEY;
    }

    /** The second storage checkbox, or "Collect smelted items" on a Smelter. */
    private String secondKey() {
        return state().smelter() ? "lazystorage.gui.rules.collect_output" : LOCKED_KEY;
    }

    private enum Picker { NONE, CATEGORY, ITEM, OPTIONS, ICON }

    private EditBox nameBox;
    private EditBox addBox;
    private Button roleButton;
    /** A Filtered smelter's stock limit steps, in the row where storages show their priority (decision 88). */
    private Button stockMinus;
    private Button stockPlus;
    private Button modeButton;
    private Button categoryButton;
    @Nullable
    private Button itemsTab;
    @Nullable
    private Button rulesTab;
    private boolean nameInitialised;
    /** Whether the name box currently shows the auto name. Typing over it turns auto name off. */
    private boolean autoNameShown;
    /** Set when typing turned auto name off, until the server's rules confirm it (so the typing isn't reset). */
    private boolean autoNameTurningOff;
    private Button autoNameButton;
    private String sentName = "";
    private Picker picker = Picker.NONE;
    /** The filter whose options the OPTIONS popup lists. */
    private int optionsFilter = -1;
    private int pickerScroll;
    private int gridScroll;
    private boolean draggingScrollbar;
    private int addBoxErrorTicks;
    /** Pixels the panel grew upwards for extra grid rows (0 with two rows or when filters are hidden). */
    private int extra;
    private final ItemPicker itemPicker;
    /** Picks the chest's front icon (decision 96); shares the item picker's place and drawing. */
    private final ItemPicker iconPicker;

    public StorageRulesScreen(StorageRulesMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageHeight = StorageRulesMenu.IMAGE_HEIGHT;
        this.inventoryLabelY = imageHeight - 94;
        this.itemPicker = new ItemPicker(Minecraft.getInstance().font, Component.translatable("lazystorage.gui.rules.item_pick"),
                (item, shift) -> {
                    send(StorageRulesMenu.ADD_TEXT, 0, BuiltInRegistries.ITEM.getKey(item).toString());
                    if (!shift) {
                        openPicker(Picker.NONE);
                    }
                    return shift;
                });
        this.iconPicker = new ItemPicker(Minecraft.getInstance().font, Component.translatable("lazystorage.gui.icon.pick"),
                (item, shift) -> {
                    send(StorageRulesMenu.ICON_PICK, BuiltInRegistries.ITEM.getId(item), "");
                    openPicker(Picker.NONE);
                    return false;
                });
    }

    /** The item list that's open: filters or the front icon. */
    private ItemPicker listPicker() {
        return picker == Picker.ICON ? iconPicker : itemPicker;
    }

    private boolean listPickerOpen() {
        return picker == Picker.ITEM || picker == Picker.ICON;
    }

    /** Whether this editor shows the chest's front icon slot: only as the Lazy Chest's tab. */
    private boolean iconShown() {
        return state().iconMode() >= 0;
    }

    /** Areas outside the panel that recipe viewers should keep clear of: the chest's tabs and front icon slot. */
    public List<net.minecraft.client.renderer.Rect2i> extraAreas() {
        if (itemsTab == null) {
            return List.of();
        }
        net.minecraft.client.renderer.Rect2i tabs = new net.minecraft.client.renderer.Rect2i(leftPos - 23, panelTop() + 4, 22, 44);
        return iconShown() ? List.of(tabs, FrontIconPanel.area(leftPos, panelTop())) : List.of(tabs);
    }

    private boolean isOverIcon(double mouseX, double mouseY) {
        return iconShown() && FrontIconPanel.isOver(leftPos, panelTop(), mouseX, mouseY);
    }

    private RulesStatePayload state() {
        return menu.clientState();
    }

    private StorageRules rules() {
        return state().rules();
    }

    private boolean filtersShown() {
        return rules().role() == StorageRole.FILTERED;
    }

    /** Priority and "only items it already holds" mean nothing for a Manual storage, which never receives items. */
    private boolean receivesItems() {
        return rules().role() != StorageRole.MANUAL;
    }

    private int autoSortY() {
        return receivesItems() ? AUTO_SORT_Y : MANUAL_AUTO_SORT_Y;
    }

    // ---- grid geometry ----------------------------------------------------------------------------------------

    /** Rows the grid needs: at least two, and always room for one more filter. */
    private int gridRows() {
        return Math.max(MIN_ROWS, rules().filters().size() / GRID_COLUMNS + 1);
    }

    private int visibleRows() {
        return filtersShown() ? Math.min(gridRows(), MAX_VISIBLE_ROWS) : MIN_ROWS;
    }

    private int maxGridScroll() {
        return Math.max(0, gridRows() - visibleRows());
    }

    private int wantedExtra() {
        return (visibleRows() - MIN_ROWS) * 18;
    }

    private int panelTop() {
        return topPos - extra;
    }

    /** Bottom of the editor area (grid or role description) in screen coordinates. */
    private int editorBottom() {
        return topPos + GRID_TOP + MIN_ROWS * 18;
    }

    private int gridTop() {
        return panelTop() + GRID_TOP;
    }

    // ---- widgets ----------------------------------------------------------------------------------------------

    @Override
    protected void init() {
        // Keep typed text and focus across rebuilds (the panel is rebuilt when the grid grows or shrinks).
        String name = nameBox == null ? null : nameBox.getValue();
        String add = addBox == null ? null : addBox.getValue();
        boolean nameFocused = nameBox != null && nameBox.isFocused();
        boolean addFocused = addBox != null && addBox.isFocused();

        super.init();
        extra = wantedExtra();
        topPos += extra / 2; // keep the grown panel centred
        int top = panelTop();
        boolean hasBack = menu.origin() == StorageRulesMenu.ORIGIN_CONTROLLER;
        int nameWidth = hasBack ? 112 : 146;
        nameBox = new EditBox(font, leftPos + 8, top + 6, nameWidth, 12, Component.translatable("lazystorage.gui.rename"));
        nameBox.setMaxLength(StorageRulesMenu.MAX_NAME_LENGTH);
        if (name != null) {
            nameBox.setValue(name);
            nameBox.setHint(state().defaultName().copy().withStyle(ChatFormatting.DARK_GRAY));
        }
        nameBox.setResponder(this::nameEdited);
        addRenderableWidget(nameBox);
        autoNameButton = addRenderableWidget(Button.builder(Component.literal("A"), b -> {
                    sendName(); // keep anything typed before switching
                    send(StorageRulesMenu.TOGGLE_AUTO_NAME, 0, "");
                })
                .bounds(leftPos + 8 + nameWidth + 2, top + 6, 12, 12)
                .build());
        if (hasBack) {
            addRenderableWidget(Button.builder(Component.translatable("lazystorage.gui.rules.back"), b -> {
                        sendName();
                        send(StorageRulesMenu.BACK, 0, "");
                    })
                    .bounds(leftPos + 138, top + 6, 30, 12)
                    .build());
        }
        itemsTab = null;
        rulesTab = null;
        if (menu.origin() == StorageRulesMenu.ORIGIN_CHEST) {
            itemsTab = addRenderableWidget(new TabButton(leftPos - 22, top + 4,
                    Component.translatable("lazystorage.gui.tab.items"), b -> {
                        sendName();
                        send(StorageRulesMenu.BACK, 0, "");
                    }));
            rulesTab = addRenderableWidget(new TabButton(leftPos - 22, top + 26,
                    Component.translatable("lazystorage.gui.tab.rules"), b -> { }));
            rulesTab.active = false; // the open tab is shown pressed
        }
        roleButton = addRenderableWidget(Button.builder(Component.empty(), b -> send(StorageRulesMenu.CYCLE_ROLE, minecraft.hasShiftDown() ? -1 : 1, ""))
                .bounds(leftPos + 8, top + 31, 80, 14)
                .build());
        modeButton = addRenderableWidget(Button.builder(Component.empty(), b -> send(StorageRulesMenu.TOGGLE_BLACKLIST, 0, ""))
                .bounds(leftPos + 90, top + 31, 78, 14)
                .build());
        stockMinus = addRenderableWidget(Button.builder(Component.literal("-"), b -> send(StorageRulesMenu.STOCK_STEP, -1, ""))
                .bounds(leftPos + 110, top + 49, 14, 14)
                .tooltip(Tooltip.create(Component.translatable("lazystorage.gui.rules.stock.tooltip")))
                .build());
        stockPlus = addRenderableWidget(Button.builder(Component.literal("+"), b -> send(StorageRulesMenu.STOCK_STEP, 1, ""))
                .bounds(leftPos + 154, top + 49, 14, 14)
                .tooltip(Tooltip.create(Component.translatable("lazystorage.gui.rules.stock.tooltip")))
                .build());
        addBox = new EditBox(font, leftPos + 8, top + ADD_ROW_Y, 108, 12, Component.translatable("lazystorage.gui.rules.add"));
        addBox.setMaxLength(100);
        addBox.setHint(Component.translatable("lazystorage.gui.rules.add.hint").withStyle(ChatFormatting.DARK_GRAY));
        addBox.setTooltip(Tooltip.create(Component.translatable("lazystorage.gui.rules.add.tooltip")));
        if (add != null) {
            addBox.setValue(add);
        }
        addRenderableWidget(addBox);
        categoryButton = addRenderableWidget(Button.builder(Component.translatable("lazystorage.gui.rules.category"),
                        b -> openPicker(picker == Picker.CATEGORY ? Picker.NONE : Picker.CATEGORY))
                .bounds(leftPos + 118, top + ADD_ROW_Y, 50, 12)
                .tooltip(Tooltip.create(Component.translatable("lazystorage.gui.rules.category.tooltip")))
                .build());
        // Drawn by renderPicker (above the overlay), so only added as a plain child.
        addWidget(itemPicker.setBounds(pickerLeft(), pickerTopY(), pickerRight(), pickerBottom(), leftPos + GRID_LEFT));
        addWidget(iconPicker.setBounds(pickerLeft(), pickerTopY(), pickerRight(), pickerBottom(), leftPos + GRID_LEFT));

        if (nameFocused) {
            setFocused(nameBox);
        } else if (addFocused) {
            setFocused(addBox);
        } else if (listPickerOpen()) {
            setFocused(listPicker().search());
        }
        updateWidgets();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (wantedExtra() != extra) {
            rebuildWidgets();
        }
        updateWidgets();
        if (addBoxErrorTicks > 0 && --addBoxErrorTicks == 0) {
            addBox.setTextColor(0xE0E0E0);
        }
    }

    /** Buttons show the synced state, which can arrive after the screen opens. */
    private void updateWidgets() {
        StorageRules rules = rules();
        boolean filtered = filtersShown();
        if (!filtered && picker != Picker.NONE) {
            openPicker(Picker.NONE);
        }
        gridScroll = Math.min(gridScroll, maxGridScroll());
        boolean underPicker = picker != Picker.NONE;
        roleButton.setMessage(Component.translatable("lazystorage.gui.rules.role",
                Component.translatable("lazystorage.role." + rules.role().key())));
        roleButton.setTooltip(Tooltip.create(Component.translatable((state().smelter() ? "lazystorage.smelter.role." : "lazystorage.role.")
                + rules.role().key() + ".tooltip")));
        modeButton.setMessage(Component.translatable(rules.blacklist() ? "lazystorage.gui.rules.blacklist" : "lazystorage.gui.rules.whitelist"));
        modeButton.setTooltip(Tooltip.create(Component.translatable(rules.blacklist()
                ? "lazystorage.gui.rules.blacklist.tooltip" : "lazystorage.gui.rules.whitelist.tooltip")));
        roleButton.setVisible(!underPicker);
        modeButton.setVisible(filtered && !underPicker);
        stockMinus.setVisible(smelterFeeds() && !underPicker);
        stockPlus.setVisible(smelterFeeds() && !underPicker);
        addBox.setVisible(filtered && !underPicker);
        categoryButton.setVisible(filtered && !underPicker);
        boolean autoName = rules.autoName();
        autoNameButton.setMessage(Component.literal("A").withStyle(autoName ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
        autoNameButton.setTooltip(Tooltip.create(Component.translatable(autoName
                ? "lazystorage.gui.rules.auto_name.on" : "lazystorage.gui.rules.auto_name.off")));
        if (nameInitialised) {
            if (!autoName) {
                autoNameTurningOff = false;
            }
            if (autoName && !autoNameTurningOff) {
                // Shows the auto name (or the usual name when there's no filter to name it after).
                autoNameShown = true;
                String shown = state().defaultName().getString();
                if (!nameBox.getValue().equals(shown)) {
                    nameBox.setValue(shown);
                }
            } else if (!autoName && autoNameShown) {
                autoNameShown = false;
                sentName = state().label().map(Component::getString).orElse("");
                nameBox.setValue(sentName);
            }
        }
        if (!nameInitialised && !state().defaultName().getString().isEmpty()) {
            nameInitialised = true;
            sentName = state().label().map(Component::getString).orElse("");
            nameBox.setValue(sentName);
            nameBox.setHint(state().defaultName().copy().withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    private void openPicker(Picker next) {
        picker = next;
        pickerScroll = 0;
        for (ItemPicker list : List.of(itemPicker, iconPicker)) {
            if (list.isOpen()) {
                list.close();
            }
            if (getFocused() == list.search()) {
                setFocused(null);
            }
        }
        if (listPickerOpen()) {
            listPicker().open();
            setFocused(listPicker().search());
            listPicker().search().setFocused(true);
        }
        if (roleButton != null) {
            updateWidgets();
        }
    }

    // ---- rendering --------------------------------------------------------------------------------------------

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        super.extractBackground(graphics);
        // generic_54 pieces: the top edge, a plain strip tiled down the editor area, then the inventory part.
        int top = panelTop();
        int bottomStart = topPos + imageHeight - 96;
        graphics.blit(GuiPipeline.TEXTURED, CHEST_BG, leftPos, top, 0.0F, 0.0F, imageWidth, 4, 256, 256);
        for (int y = top + 4; y < bottomStart; y += 12) {
            graphics.blit(GuiPipeline.TEXTURED, CHEST_BG, leftPos, y, 0.0F, 4.0F, imageWidth, Math.min(12, bottomStart - y), 256, 256);
        }
        graphics.blit(GuiPipeline.TEXTURED, CHEST_BG, leftPos, bottomStart, 0.0F, 126.0F, imageWidth, 96, 256, 256);

        if (filtersShown()) {
            renderGrid(graphics, mouseX, mouseY);
        } else {
            drawRoleDescription(graphics);
        }

        // Checkboxes. Auto-sort is greyed out for connected inventories, which can't sort themselves.
        if (picker == Picker.NONE && !state().smelter()) { // smelters can't sort themselves
            drawCheckbox(graphics, top + autoSortY(), rules().autoSort() && state().sortable(),
                    state().sortable() && isOverCheckbox(mouseX, mouseY, autoSortY(), AUTO_SORT_KEY), !state().sortable());
        } else if (picker == Picker.NONE && smelterFeeds()) {
            drawCheckbox(graphics, top + autoSortY(), rules().fullBatches(), isOverCheckbox(mouseX, mouseY, autoSortY(), FULL_BATCHES_KEY), false);
        }
        if (!receivesItems()) {
            return;
        }
        boolean smelter = state().smelter();
        drawCheckbox(graphics, top + CHECKBOX_Y, smelter ? rules().keepFuel() : rules().onlyExisting(),
                isOverCheckbox(mouseX, mouseY, CHECKBOX_Y, firstKey()), false);
        drawCheckbox(graphics, top + LOCK_Y, smelter ? rules().collectOutput() : rules().locked(),
                isOverCheckbox(mouseX, mouseY, LOCK_Y, secondKey()), false);
    }

    private void drawCheckbox(GuiGraphicsExtractor graphics, int y, boolean checked, boolean hovered, boolean disabled) {
        int x = leftPos + CHECKBOX_X;
        graphics.fill(x, y, x + 10, y + 10, hovered ? 0xFFFFFFFF : disabled ? 0xFF8B8B8B : 0xFF373737);
        graphics.fill(x + 1, y + 1, x + 9, y + 9, disabled ? 0xFFA8A8A8 : 0xFF8B8B8B);
        if (checked) {
            graphics.fill(x + 3, y + 3, x + 7, y + 7, 0xFF1E5A1E);
        }
    }

    private void renderGrid(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        List<FilterEntry> filters = rules().filters();
        int hovered = picker == Picker.NONE ? filterIndexAt(mouseX, mouseY) : -1;
        int first = gridScroll * GRID_COLUMNS;
        for (int cell = 0; cell < visibleRows() * GRID_COLUMNS; cell++) {
            int i = first + cell;
            int x = leftPos + GRID_LEFT + (cell % GRID_COLUMNS) * 18;
            int y = gridTop() + (cell / GRID_COLUMNS) * 18;
            FilterEntry entry = i < filters.size() ? filters.get(i) : null;
            drawSlot(graphics, x, y, entry == null ? 0xFF8B8B8B : kindColor(entry.kind()));
            if (entry != null) {
                graphics.item(iconFor(entry), x, y);
            } else if (i == filters.size()) {
                drawPlus(graphics, x + 5, y + 5, i == hovered); // where the next filter goes
            }
            if (i == hovered) {
                SlotHighlight.front(graphics, x, y);
            }
        }
        if (maxGridScroll() > 0) {
            int trackX = leftPos + SCROLLBAR_X;
            int trackY = gridTop();
            int trackHeight = visibleRows() * 18;
            graphics.fill(trackX - 1, trackY - 1, trackX + SCROLLBAR_WIDTH + 1, trackY + trackHeight + 1, 0xFF373737);
            graphics.fill(trackX, trackY, trackX + SCROLLBAR_WIDTH, trackY + trackHeight, 0xFF8B8B8B);
            int thumbY = trackY + Math.round((trackHeight - THUMB_HEIGHT) * (gridScroll / (float) maxGridScroll()));
            graphics.fill(trackX, thumbY, trackX + SCROLLBAR_WIDTH, thumbY + THUMB_HEIGHT, PANEL_COLOR);
            graphics.fill(trackX + SCROLLBAR_WIDTH - 1, thumbY, trackX + SCROLLBAR_WIDTH, thumbY + THUMB_HEIGHT, 0xFF555555);
            graphics.fill(trackX, thumbY + THUMB_HEIGHT - 1, trackX + SCROLLBAR_WIDTH, thumbY + THUMB_HEIGHT, 0xFF555555);
        }
    }

    /**
     * What the role does, in a recessed box where the filters would be for roles that don't use them. A Manual
     * storage has no priority or checkbox either, so its box starts higher up.
     */
    private void drawRoleDescription(GuiGraphicsExtractor graphics) {
        int left = leftPos + GRID_LEFT - 1;
        int right = left + GRID_COLUMNS * 18;
        int top = panelTop() + (receivesItems() ? ADD_ROW_Y - 1 : MANUAL_AUTO_SORT_Y + 14);
        int bottom = editorBottom() - 1;
        drawInset(graphics, left, top, right, bottom, 0xFFB4B4B4);
        Component text = Component.translatable((state().smelter() ? "lazystorage.smelter.role." : "lazystorage.role.")
                + rules().role().key() + ".description");
        List<FormattedCharSequence> lines = font.split(text, right - left - 8);
        int y = top + Math.max(4, (bottom - top - lines.size() * font.lineHeight) / 2 + 1);
        for (FormattedCharSequence line : lines) {
            if (y + font.lineHeight > bottom - 1) {
                break;
            }
            graphics.text(font, line, left + 4, y, 0xFF303030, false);
            y += font.lineHeight;
        }
    }

    /** A recessed box like a vanilla slot: dark top-left edge, white bottom-right edge. */
    private static void drawInset(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int inside) {
        graphics.fill(left, top, right, bottom, 0xFF373737);
        graphics.fill(left + 1, top + 1, right, bottom, 0xFFFFFFFF);
        graphics.fill(left + 1, top + 1, right - 1, bottom - 1, inside);
    }

    private void drawSlot(GuiGraphicsExtractor graphics, int x, int y, int inside) {
        graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xFF373737);
        graphics.fill(x, y, x + 17, y + 17, 0xFFFFFFFF);
        graphics.fill(x, y, x + 16, y + 16, inside);
    }

    /** A 6x6 "+" marking the next free filter slot. */
    private static void drawPlus(GuiGraphicsExtractor graphics, int x, int y, boolean hovered) {
        int color = hovered ? 0xFFFFFFFF : 0xFFB4B4B4;
        graphics.fill(x + 2, y, x + 4, y + 6, color);
        graphics.fill(x, y + 2, x + 6, y + 4, color);
    }

    /** Light tint per filter kind, so tags, mods and categories stand out from plain items. */
    private static int kindColor(FilterEntry.Kind kind) {
        return switch (kind) {
            case ITEM -> 0xFF8B8B8B;
            case EXACT -> 0xFFB59A5A;
            case TAG -> 0xFF7D8DB5;
            case MOD -> 0xFFA084B5;
            case TEXT -> 0xFFB58A7D;
            case CATEGORY -> 0xFF7FAF7F;
        };
    }

    private ItemStack iconFor(FilterEntry entry) {
        if (entry.kind() == FilterEntry.Kind.CATEGORY && entry.icon().isEmpty()) {
            Category.Info info = category(entry);
            if (info != null) {
                return info.icon();
            }
        }
        return entry.displayStack();
    }

    @Nullable
    private Category.Info category(FilterEntry entry) {
        for (Category.Info info : state().categories()) {
            if (info.id().toString().equals(entry.value())) {
                return info;
            }
        }
        return null;
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        int top = -extra; // labels are drawn relative to topPos
        graphics.text(font, font.substrByWidth(state().status(), 160).getString(Integer.MAX_VALUE), 8, top + 20,
                net.minecraft.util.ARGB.opaque(state().status().getStyle().getColor() == null ? 0x404040 : state().status().getStyle().getColor().getValue()), false);
        if (picker == Picker.NONE && smelterFeeds()) {
            // A Filtered smelter's stock limit (decision 88): "Keep in stock" ... - 128 +
            graphics.text(font, Component.translatable("lazystorage.gui.rules.stock"), 8, top + 52, 0xFF404040, false);
            String limit = rules().stockLimit() > 0 ? Integer.toString(rules().stockLimit())
                    : Component.translatable("lazystorage.gui.rules.stock.none").getString();
            graphics.text(font, limit, 139 - font.width(limit) / 2, top + 52, 0xFF404040, false);
        } else if (picker == Picker.NONE && receivesItems()) {
            // Read-only (decision 80): the Chest Manager's order sets it. Smelters aren't storages, so instead: what it does.
            Component line = Component.translatable(!state().smelter() ? "lazystorage.gui.rules.priority.managed"
                    : "lazystorage.gui.rules.smelter.no_input");
            // Clipped to the panel, whatever the language (playtest: it ran off the edge).
            graphics.text(font, font.substrByWidth(line, PANEL_TEXT_WIDTH).getString(Integer.MAX_VALUE), 8, top + 52, 0xFF404040, false);
        }
        if (picker == Picker.NONE && !state().smelter()) { // smelters can't sort themselves
            graphics.text(font, Component.translatable(AUTO_SORT_KEY), CHECKBOX_X + 14, top + autoSortY() + 1,
                    net.minecraft.util.ARGB.opaque(state().sortable() ? 0x404040 : 0x8B8B8B), false);
        } else if (picker == Picker.NONE && smelterFeeds()) {
            graphics.text(font, Component.translatable(FULL_BATCHES_KEY), CHECKBOX_X + 14, top + autoSortY() + 1, 0xFF404040, false);
        }
        if (receivesItems()) {
            graphics.text(font, Component.translatable(firstKey()), CHECKBOX_X + 14, top + CHECKBOX_Y + 1, 0xFF404040, false);
            graphics.text(font, Component.translatable(secondKey()), CHECKBOX_X + 14, top + LOCK_Y + 1, 0xFF404040, false);
        }
        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFF404040, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        super.extractRenderState(graphics);
        if (itemsTab != null && rulesTab != null) { // after the widgets, or the tab buttons cover their icons
            graphics.item(new ItemStack(ModRegistry.LAZY_CHEST), itemsTab.getX() + 2, itemsTab.getY() + 2);
            graphics.item(new ItemStack(Items.HOPPER), rulesTab.getX() + 2, rulesTab.getY() + 2);
        }
        if (iconShown()) {
            FrontIconPanel.draw(graphics, leftPos, panelTop(), FrontIcon.Mode.byId(state().iconMode()), state().chestLook());
            int iconX = FrontIconPanel.itemX(leftPos);
            int iconY = FrontIconPanel.itemY(panelTop());
            graphics.item(state().icon(), iconX, iconY);
            if (picker == Picker.NONE && isOverIcon(mouseX, mouseY)) {
                graphics.fill(iconX, iconY, iconX + 16, iconY + 16, 0x80FFFFFF); // like a hovered slot
                graphics.setComponentTooltipForNextFrame(font,
                        FrontIconPanel.tooltip(FrontIcon.Mode.byId(state().iconMode()), state().icon()), mouseX, mouseY);
            }
        }
        if (picker != Picker.NONE) {
            renderPicker(graphics, mouseX, mouseY);
            return;
        }
        int index = filterIndexAt(mouseX, mouseY);
        if (index >= 0 && menu.getCarried().isEmpty()) {
            if (index < rules().filters().size()) {
                graphics.setComponentTooltipForNextFrame(font, entryTooltip(rules().filters().get(index)), mouseX, mouseY);
            } else {
                graphics.setComponentTooltipForNextFrame(font, List.of(
                        Component.translatable("lazystorage.gui.rules.empty_slot"),
                        Component.translatable("lazystorage.gui.rules.empty_slot.pick").withStyle(ChatFormatting.GRAY),
                        Component.translatable("lazystorage.gui.rules.empty_slot.carry").withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
            }
        } else if (isOverCheckbox(mouseX, mouseY, CHECKBOX_Y, firstKey())) {
            graphics.setTooltipForNextFrame(font, font.split(Component.translatable(firstKey() + ".tooltip"), 200), mouseX, mouseY);
        } else if (isOverCheckbox(mouseX, mouseY, LOCK_Y, secondKey())) {
            graphics.setTooltipForNextFrame(font, font.split(Component.translatable(secondKey() + ".tooltip"), 200), mouseX, mouseY);
        } else if (smelterFeeds() && isOverCheckbox(mouseX, mouseY, autoSortY(), FULL_BATCHES_KEY)) {
            graphics.setTooltipForNextFrame(font, font.split(Component.translatable(FULL_BATCHES_KEY + ".tooltip"), 200), mouseX, mouseY);
        } else if (picker == Picker.NONE && receivesItems() && isOverInfoLine(mouseX, mouseY)) {
            graphics.setTooltipForNextFrame(font, font.split(Component.translatable(smelterFeeds() ? "lazystorage.gui.rules.stock.tooltip"
                    : state().smelter() ? "lazystorage.gui.rules.smelter.tooltip" : "lazystorage.gui.rules.priority.tooltip"), 200), mouseX, mouseY);
        } else if (!state().smelter() && isOverCheckbox(mouseX, mouseY, autoSortY(), AUTO_SORT_KEY)) {
            String key = AUTO_SORT_KEY + (state().sortable() ? ".tooltip" : ".unavailable");
            graphics.setTooltipForNextFrame(font, font.split(Component.translatable(key), 200), mouseX, mouseY);
        } else {
        }
    }

    private List<Component> entryTooltip(FilterEntry entry) {
        List<Component> lines = new ArrayList<>();
        lines.add(entryLabel(entry));
        if (entry.kind() == FilterEntry.Kind.EXACT) {
            // What "exactly" means here: the stack's own tooltip lines (enchantments, damage...).
            List<Component> details = getTooltipFromItem(minecraft, entry.displayStack());
            for (int i = 1; i < details.size(); i++) {
                lines.add(details.get(i));
            }
            lines.add(Component.translatable("lazystorage.filter.exact.hint").withStyle(ChatFormatting.GRAY));
        }
        if (entry.icon().isPresent()) {
            lines.add(Component.translatable(entry.source().isEmpty() ? "lazystorage.gui.rules.entry.cycle"
                    : "lazystorage.gui.rules.entry.cycle_exact").withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("lazystorage.gui.rules.entry.remove").withStyle(ChatFormatting.GRAY));
        return lines;
    }

    /** "Oak Planks", "Tag: #minecraft:planks", "Category: Wood"... */
    private Component entryLabel(FilterEntry entry) {
        return switch (entry.kind()) {
            case ITEM -> entry.source().isEmpty() ? entry.displayStack().getHoverName().copy()
                    : Component.translatable("lazystorage.filter.any", entry.displayStack().getHoverName());
            case EXACT -> Component.translatable("lazystorage.filter.exact", entry.displayStack().getHoverName());
            case TAG -> Component.translatable("lazystorage.filter.tag", entry.value());
            case MOD -> Component.translatable("lazystorage.filter.mod", entry.value());
            case TEXT -> Component.translatable("lazystorage.filter.text", entry.value());
            case CATEGORY -> {
                Category.Info info = category(entry);
                yield Component.translatable("lazystorage.filter.category", info == null ? Component.literal(entry.value()) : info.name());
            }
        };
    }

    // ---- pickers ----------------------------------------------------------------------------------------------

    private int pickerLeft() {
        return leftPos + 6;
    }

    private int pickerRight() {
        return leftPos + imageWidth - 6;
    }

    private int pickerTopY() {
        return panelTop() + PICKER_TOP;
    }

    private int pickerBottom() {
        return gridTop() + visibleRows() * 18 + 1;
    }

    /** Rows in the category and options lists (one column, so names fit). */
    private int categoryRows() {
        return (pickerBottom() - pickerTopY() - 6) / PICKER_ROW;
    }

    private void renderPicker(GuiGraphicsExtractor graphics, int mouseX, int mouseY) { // batched text underneath would otherwise be drawn on top of the picker (see ItemPicker)
        graphics.nextStratum(); // above the filter grid's items and any stack counts
        graphics.pose().pushMatrix();
        int left = pickerLeft();
        int right = pickerRight();
        int top = pickerTopY();
        int bottom = pickerBottom();
        ItemPicker.drawPanel(graphics, left, top, right, bottom);
        if (picker == Picker.CATEGORY) {
            renderCategoryPicker(graphics, mouseX, mouseY);
        } else if (picker == Picker.OPTIONS) {
            renderOptionsPicker(graphics, mouseX, mouseY);
        } else {
            listPicker().renderContents(graphics);
        }
        if (picker == Picker.OPTIONS) {
            // Long tag names are cut off in the list: show the hovered one in full (above the popup).
            Component full = hoveredOptionLabel(mouseX, mouseY);
            if (full != null) {
                graphics.setTooltipForNextFrame(font, font.split(full, 300), mouseX, mouseY);
            }
        }
        graphics.pose().popMatrix();
    }

    private void renderCategoryPicker(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int left = pickerLeft();
        int top = pickerTopY();
        List<Category.Info> categories = state().categories();
        if (categories.isEmpty()) {
            graphics.text(font, Component.translatable("lazystorage.gui.rules.no_categories"), left + 4, top + 4, 0xFF404040, false);
        }
        int columnWidth = pickerRight() - left - 6;
        int hovered = categoryIndexAt(mouseX, mouseY);
        for (int slot = 0; slot < categoryRows(); slot++) {
            int index = pickerScroll + slot;
            if (index >= categories.size()) {
                break;
            }
            int x = left + 3;
            int y = top + 3 + slot * PICKER_ROW;
            if (index == hovered) {
                graphics.fill(x, y, x + columnWidth - 2, y + PICKER_ROW, 0xFFFFFFFF);
                graphics.fill(x + 1, y + 1, x + columnWidth - 3, y + PICKER_ROW - 1, 0xFFA8B8D0);
            }
            String name = font.plainSubstrByWidth(categories.get(index).name().getString(), columnWidth - 6);
            graphics.text(font, name, x + 2, y + 2, 0xFF202020, false);
        }
    }




    /** What filter {@code index} can switch to (from the server), or empty. */
    private List<String> filterOptions(int index) {
        List<List<String>> options = state().options();
        return index >= 0 && index < options.size() && index < rules().filters().size() ? options.get(index) : List.of();
    }

    /** Options popup: one row per option, the current one marked. */
    private void renderOptionsPicker(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        List<String> options = filterOptions(optionsFilter);
        if (options.isEmpty()) {
            return;
        }
        FilterEntry entry = rules().filters().get(optionsFilter);
        int left = pickerLeft() + 3;
        int width = pickerRight() - pickerLeft() - 6;
        int top = pickerTopY();
        int hovered = optionIndexAt(mouseX, mouseY);
        for (int row = 0; row < categoryRows(); row++) {
            int index = pickerScroll + row;
            if (index >= options.size()) {
                break;
            }
            int y = top + 3 + row * PICKER_ROW;
            if (index == hovered) {
                graphics.fill(left, y, left + width, y + PICKER_ROW, 0xFFFFFFFF);
                graphics.fill(left + 1, y + 1, left + width - 1, y + PICKER_ROW - 1, 0xFFA8B8D0);
            }
            String option = options.get(index);
            boolean current = option.equals(entry.filter());
            Component label = entryLabel(new FilterEntry(option, entry.icon(), entry.source()));
            String text = font.plainSubstrByWidth((current ? "> " : "") + label.getString(), width - 4);
            graphics.text(font, text, left + 2, y + 2, net.minecraft.util.ARGB.opaque(current ? 0x1E6E1E : 0x202020), false);
        }
    }

    /** The full label of the hovered option, or null if nothing is hovered or it fits in the list. */
    @Nullable
    private Component hoveredOptionLabel(double mouseX, double mouseY) {
        int index = optionIndexAt(mouseX, mouseY);
        if (index < 0) {
            return null;
        }
        FilterEntry entry = rules().filters().get(optionsFilter);
        Component label = entryLabel(new FilterEntry(filterOptions(optionsFilter).get(index), entry.icon(), entry.source()));
        int width = pickerRight() - pickerLeft() - 6;
        boolean current = filterOptions(optionsFilter).get(index).equals(entry.filter());
        return font.width((current ? "> " : "") + label.getString()) > width - 4 ? label : null;
    }

    private int optionIndexAt(double mouseX, double mouseY) {
        int row = (int) (mouseY - pickerTopY() - 3) / PICKER_ROW;
        if (mouseX < pickerLeft() + 3 || mouseX >= pickerRight() - 3 || mouseY < pickerTopY() + 3 || row >= categoryRows()) {
            return -1;
        }
        int index = pickerScroll + row;
        return index < filterOptions(optionsFilter).size() ? index : -1;
    }

    private int categoryIndexAt(double mouseX, double mouseY) {
        int left = pickerLeft();
        int row = (int) (mouseY - pickerTopY() - 3) / PICKER_ROW;
        if (mouseX < left + 3 || mouseX >= pickerRight() - 3 || mouseY < pickerTopY() + 3 || row >= categoryRows()) {
            return -1;
        }
        int index = pickerScroll + row;
        return index < state().categories().size() ? index : -1;
    }


    private boolean isOverPicker(double mouseX, double mouseY) {
        return mouseX >= pickerLeft() && mouseX < pickerRight() && mouseY >= pickerTopY() && mouseY < pickerBottom();
    }

    private int maxPickerScroll() {
        if (picker == Picker.OPTIONS) {
            return Math.max(0, filterOptions(optionsFilter).size() - categoryRows());
        }
        return Math.max(0, state().categories().size() - categoryRows());
    }

    // ---- input ------------------------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();

        if (picker != Picker.NONE) {
            if (isOverPicker(mouseX, mouseY)) {
                clickPicker(mouseX, mouseY, button);
                return true;
            }
            boolean reopenIcon = picker == Picker.ICON && isOverIcon(mouseX, mouseY);
            openPicker(Picker.NONE); // a click elsewhere closes it (and still does what it would normally do)
            if (reopenIcon) {
                return true; // clicking the slot again closes its picker
            }
        }
        if (isOverIcon(mouseX, mouseY)) {
            if (button == InputConstants.MOUSE_BUTTON_LEFT && menu.getCarried().isEmpty()) {
                openPicker(Picker.ICON);
            } else if (button == InputConstants.MOUSE_BUTTON_LEFT || button == InputConstants.MOUSE_BUTTON_RIGHT) {
                send(StorageRulesMenu.ICON_CLICK, button == InputConstants.MOUSE_BUTTON_RIGHT ? 1 : 0, "");
            }
            return true;
        }
        int index = filterIndexAt(mouseX, mouseY);
        if (index >= 0) {
            clickFilter(index, button);
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT && isOverScrollbar(mouseX, mouseY)) {
            draggingScrollbar = true;
            scrollGridToMouse(mouseY);
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT && isOverCheckbox(mouseX, mouseY, CHECKBOX_Y, firstKey())) {
            send(state().smelter() ? StorageRulesMenu.TOGGLE_KEEP_FUEL : StorageRulesMenu.TOGGLE_ONLY_EXISTING, 0, "");
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT && isOverCheckbox(mouseX, mouseY, LOCK_Y, secondKey())) {
            send(state().smelter() ? StorageRulesMenu.TOGGLE_COLLECT_OUTPUT : StorageRulesMenu.TOGGLE_LOCKED, 0, "");
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT && smelterFeeds() && isOverCheckbox(mouseX, mouseY, autoSortY(), FULL_BATCHES_KEY)) {
            send(StorageRulesMenu.TOGGLE_FULL_BATCHES, 0, "");
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT && state().sortable() && isOverCheckbox(mouseX, mouseY, autoSortY(), AUTO_SORT_KEY)) {
            send(StorageRulesMenu.TOGGLE_AUTO_SORT, 0, "");
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_RIGHT && addBox.isVisible() && addBox.isMouseOver(mouseX, mouseY)) {
            addBox.setValue("");
            return true;
        }
        boolean wasNameFocused = nameBox.isFocused();
        boolean handled = super.mouseClicked(event, doubleClick);
        if (wasNameFocused && !nameBox.isFocused()) {
            sendName();
        }
        return handled;
    }

    private void clickPicker(double mouseX, double mouseY, int button) {
        if (picker == Picker.OPTIONS) {
            int index = optionIndexAt(mouseX, mouseY);
            if (index >= 0) {
                send(StorageRulesMenu.SET_ENTRY, optionsFilter, filterOptions(optionsFilter).get(index));
                openPicker(Picker.NONE);
            }
            return;
        }
        if (picker == Picker.CATEGORY) {
            int index = categoryIndexAt(mouseX, mouseY);
            if (index >= 0) {
                send(StorageRulesMenu.ADD_TEXT, 0, "%" + state().categories().get(index).id());
                openPicker(Picker.NONE);
            }
            return;
        }
        listPicker().mouseClicked(mouseX, mouseY, button, minecraft.hasShiftDown());
    }

    private void clickFilter(int index, int button) {
        boolean hasEntry = index < rules().filters().size();
        if (!menu.getCarried().isEmpty() && button == InputConstants.MOUSE_BUTTON_LEFT) {
            send(StorageRulesMenu.ADD_CARRIED, 0, "");
        } else if (hasEntry && button == InputConstants.MOUSE_BUTTON_LEFT) {
            if (filterOptions(index).size() > 1) {
                optionsFilter = index;
                openPicker(Picker.OPTIONS);
            }
        } else if (hasEntry && button == InputConstants.MOUSE_BUTTON_RIGHT) {
            send(StorageRulesMenu.REMOVE_ENTRY, index, "");
        } else if (!hasEntry && button == InputConstants.MOUSE_BUTTON_LEFT) {
            openPicker(Picker.ITEM);
        }
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();

        if (draggingScrollbar) {
            scrollGridToMouse(mouseY);
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();

        ButtonFocus.release(this);
        draggingScrollbar = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int step = -(int) Math.signum(scrollY);
        if (listPickerOpen() && listPicker().mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        if ((picker == Picker.CATEGORY || picker == Picker.OPTIONS) && isOverPicker(mouseX, mouseY)) {
            pickerScroll = Math.max(0, Math.min(maxPickerScroll(), pickerScroll + step));
            return true;
        }
        if (filtersShown() && (isOverGrid(mouseX, mouseY) || isOverScrollbar(mouseX, mouseY))) {
            gridScroll = Math.max(0, Math.min(maxGridScroll(), gridScroll + step));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void scrollGridToMouse(double mouseY) {
        int trackHeight = visibleRows() * 18;
        float fraction = (float) (mouseY - gridTop() - THUMB_HEIGHT / 2.0) / (trackHeight - THUMB_HEIGHT);
        gridScroll = Math.round(Math.max(0, Math.min(1, fraction)) * maxGridScroll());
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY) {
        int guiLeft = leftPos;
        int guiTop = topPos;
        boolean outsidePanel = mouseX < guiLeft || mouseY < guiTop - extra
                || mouseX >= guiLeft + imageWidth || mouseY >= guiTop + imageHeight;
        return outsidePanel && !isOverScrollbar(mouseX, mouseY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int keyCode = event.key();
        int scanCode = event.keycode();
        int modifiers = event.modifiers();

        boolean enter = keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER;
        if (keyCode == InputConstants.KEY_ESCAPE && picker != Picker.NONE) {
            openPicker(Picker.NONE);
            return true;
        }
        if (listPickerOpen() && listPicker().search().isFocused()) {
            listPicker().search().keyPressed(event);
            return true; // so typing "e" doesn't close the screen
        }
        if (addBox.isFocused() && keyCode != InputConstants.KEY_ESCAPE) {
            if (enter) {
                submitAddBox();
            } else {
                addBox.keyPressed(event);
            }
            return true;
        }
        if (nameBox.isFocused() && keyCode != InputConstants.KEY_ESCAPE) {
            if (enter) {
                sendName();
                nameBox.setFocused(false);
                setFocused(null);
            } else {
                nameBox.keyPressed(event);
            }
            return true;
        }
        return super.keyPressed(event);
    }

    /**
     * Adds what was typed. Items and tags are checked here so a typo shows straight away (the box turns red);
     * categories are checked by the server, which also accepts a category without its namespace.
     */
    private void submitAddBox() {
        String text = addBox.getValue().trim();
        if (text.isEmpty()) {
            return;
        }
        FilterEntry entry = FilterEntry.parse(text);
        if (entry == null && !text.startsWith("%")) {
            addBox.setTextColor(0xFF5555);
            addBoxErrorTicks = 30;
            return;
        }
        send(StorageRulesMenu.ADD_TEXT, 0, text);
        addBox.setValue("");
    }

    /** Typing over the shown auto name turns auto name off and keeps what was typed (sent as the new name). */
    private void nameEdited(String value) {
        if (autoNameShown && !autoNameTurningOff && !value.equals(state().defaultName().getString())) {
            autoNameShown = false;
            autoNameTurningOff = true;
            sentName = state().label().map(Component::getString).orElse("");
            send(StorageRulesMenu.TOGGLE_AUTO_NAME, 0, "");
        }
    }

    private void sendName() {
        if (!nameInitialised || autoNameShown) {
            return;
        }
        String name = nameBox.getValue().strip();
        if (!name.equals(sentName)) {
            sentName = name;
            send(StorageRulesMenu.RENAME, 0, name);
        }
    }

    @Override
    public void onClose() {
        sendName();
        super.onClose();
    }

    private void send(int action, int index, String text) {
        Services.PLATFORM.sendToServer(new RulesActionPayload(action, index, text));
    }

    private boolean isOverGrid(double mouseX, double mouseY) {
        return mouseX >= leftPos + GRID_LEFT - 1 && mouseX < leftPos + GRID_LEFT - 1 + GRID_COLUMNS * 18
                && mouseY >= gridTop() - 1 && mouseY < gridTop() - 1 + visibleRows() * 18;
    }

    /** The filter index under the mouse (past the end for an empty slot), or -1. */
    private int filterIndexAt(double mouseX, double mouseY) {
        if (!filtersShown() || !isOverGrid(mouseX, mouseY)) {
            return -1;
        }
        int x = (int) Math.floor(mouseX - leftPos - GRID_LEFT + 1);
        int y = (int) Math.floor(mouseY - gridTop() + 1);
        return (gridScroll + y / 18) * GRID_COLUMNS + x / 18;
    }

    private boolean isOverScrollbar(double mouseX, double mouseY) {
        return filtersShown() && maxGridScroll() > 0
                && mouseX >= leftPos + SCROLLBAR_X - 1 && mouseX < leftPos + SCROLLBAR_X + SCROLLBAR_WIDTH + 1
                && mouseY >= gridTop() && mouseY < gridTop() + visibleRows() * 18;
    }

    /** Widest text line the panel fits (from x 8 to the right border). */
    private static final int PANEL_TEXT_WIDTH = 160;

    /** The line under the role buttons (priority, or what a smelter does). */
    private boolean isOverInfoLine(double mouseX, double mouseY) {
        // On a Filtered smelter only the "Keep in stock" label: the - / + buttons have their own tooltips.
        int width = smelterFeeds() ? font.width(Component.translatable("lazystorage.gui.rules.stock")) : PANEL_TEXT_WIDTH;
        return mouseX >= leftPos + 8 && mouseX < leftPos + 8 + width
                && mouseY >= panelTop() + 51 && mouseY < panelTop() + 61;
    }

    private boolean isOverCheckbox(double mouseX, double mouseY, int y, String labelKey) {
        int width = 14 + font.width(Component.translatable(labelKey));
        return picker == Picker.NONE && (receivesItems() || labelKey.equals(AUTO_SORT_KEY)) && mouseX >= leftPos + CHECKBOX_X && mouseX < leftPos + CHECKBOX_X + width
                && mouseY >= panelTop() + y && mouseY < panelTop() + y + 10;
    }
}
