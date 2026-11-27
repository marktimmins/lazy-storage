package com.lazystorage.client;

import com.lazystorage.network.RulesActionPayload;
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
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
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

    private static final ResourceLocation CHEST_BG = ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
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

    private enum Picker { NONE, CATEGORY, ITEM }

    private EditBox nameBox;
    private EditBox addBox;
    private EditBox itemSearch;
    private Button roleButton;
    private Button modeButton;
    private Button minusButton;
    private Button plusButton;
    private Button categoryButton;
    @Nullable
    private Button itemsTab;
    @Nullable
    private Button rulesTab;
    private boolean nameInitialised;
    private String sentName = "";
    private Picker picker = Picker.NONE;
    private int pickerScroll;
    private int gridScroll;
    private boolean draggingScrollbar;
    private int addBoxErrorTicks;
    /** Pixels the panel grew upwards for extra grid rows (0 with two rows or when filters are hidden). */
    private int extra;
    @Nullable
    private List<Item> allItems;
    private List<Item> pickerItems = List.of();

    public StorageRulesScreen(StorageRulesMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageHeight = StorageRulesMenu.IMAGE_HEIGHT;
        this.inventoryLabelY = imageHeight - 94;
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
        String search = itemSearch == null ? "" : itemSearch.getValue();
        boolean nameFocused = nameBox != null && nameBox.isFocused();
        boolean addFocused = addBox != null && addBox.isFocused();

        super.init();
        extra = wantedExtra();
        topPos += extra / 2; // keep the grown panel centred
        int top = panelTop();
        boolean hasBack = menu.origin() == StorageRulesMenu.ORIGIN_CONTROLLER;
        nameBox = new EditBox(font, leftPos + 8, top + 6, hasBack ? 126 : 160, 12, Component.translatable("lazystorage.gui.rename"));
        nameBox.setMaxLength(StorageRulesMenu.MAX_NAME_LENGTH);
        if (name != null) {
            nameBox.setValue(name);
            nameBox.setHint(state().defaultName().copy().withStyle(ChatFormatting.DARK_GRAY));
        }
        addRenderableWidget(nameBox);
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
            itemsTab = addRenderableWidget(Button.builder(Component.empty(), b -> {
                        sendName();
                        send(StorageRulesMenu.BACK, 0, "");
                    })
                    .bounds(leftPos - 22, top + 4, 20, 20)
                    .tooltip(Tooltip.create(Component.translatable("lazystorage.gui.tab.items")))
                    .build());
            rulesTab = addRenderableWidget(Button.builder(Component.empty(), b -> { })
                    .bounds(leftPos - 22, top + 26, 20, 20)
                    .tooltip(Tooltip.create(Component.translatable("lazystorage.gui.tab.rules")))
                    .build());
            rulesTab.active = false; // the open tab is shown pressed
        }
        roleButton = addRenderableWidget(Button.builder(Component.empty(), b -> send(StorageRulesMenu.CYCLE_ROLE, hasShiftDown() ? -1 : 1, ""))
                .bounds(leftPos + 8, top + 31, 80, 14)
                .build());
        modeButton = addRenderableWidget(Button.builder(Component.empty(), b -> send(StorageRulesMenu.TOGGLE_BLACKLIST, 0, ""))
                .bounds(leftPos + 90, top + 31, 78, 14)
                .build());
        minusButton = addRenderableWidget(Button.builder(Component.literal("-"), b -> send(StorageRulesMenu.ADD_PRIORITY, hasShiftDown() ? -10 : -1, ""))
                .bounds(leftPos + 96, top + 49, 14, 14)
                .tooltip(Tooltip.create(Component.translatable("lazystorage.gui.rules.priority.tooltip")))
                .build());
        plusButton = addRenderableWidget(Button.builder(Component.literal("+"), b -> send(StorageRulesMenu.ADD_PRIORITY, hasShiftDown() ? 10 : 1, ""))
                .bounds(leftPos + 154, top + 49, 14, 14)
                .tooltip(Tooltip.create(Component.translatable("lazystorage.gui.rules.priority.tooltip")))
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
        itemSearch = new EditBox(font, leftPos + 9, top + PICKER_TOP + 3, imageWidth - 18, 12, Component.translatable("lazystorage.gui.search"));
        itemSearch.setHint(Component.translatable("lazystorage.gui.rules.item_search").withStyle(ChatFormatting.DARK_GRAY));
        itemSearch.setValue(search);
        itemSearch.setResponder(s -> refreshPickerItems());
        addWidget(itemSearch);

        if (nameFocused) {
            setFocused(nameBox);
        } else if (addFocused) {
            setFocused(addBox);
        } else if (picker == Picker.ITEM) {
            setFocused(itemSearch);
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
        roleButton.setTooltip(Tooltip.create(Component.translatable("lazystorage.role." + rules.role().key() + ".tooltip")));
        modeButton.setMessage(Component.translatable(rules.blacklist() ? "lazystorage.gui.rules.blacklist" : "lazystorage.gui.rules.whitelist"));
        modeButton.setTooltip(Tooltip.create(Component.translatable(rules.blacklist()
                ? "lazystorage.gui.rules.blacklist.tooltip" : "lazystorage.gui.rules.whitelist.tooltip")));
        roleButton.visible = !underPicker;
        modeButton.visible = filtered && !underPicker;
        minusButton.visible = !underPicker && receivesItems();
        plusButton.visible = !underPicker && receivesItems();
        addBox.visible = filtered && !underPicker;
        categoryButton.visible = filtered && !underPicker;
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
        if (next == Picker.ITEM) {
            itemSearch.setValue("");
            refreshPickerItems();
            setFocused(itemSearch);
        } else if (getFocused() == itemSearch) {
            setFocused(null);
        }
        if (roleButton != null) {
            updateWidgets();
        }
    }

    // ---- rendering --------------------------------------------------------------------------------------------

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        // generic_54 pieces: the top edge, a plain strip tiled down the editor area, then the inventory part.
        int top = panelTop();
        int bottomStart = topPos + imageHeight - 96;
        graphics.blit(CHEST_BG, leftPos, top, 0, 0, imageWidth, 4);
        for (int y = top + 4; y < bottomStart; y += 12) {
            graphics.blit(CHEST_BG, leftPos, y, 0, 4, imageWidth, Math.min(12, bottomStart - y));
        }
        graphics.blit(CHEST_BG, leftPos, bottomStart, 0, 126, imageWidth, 96);

        if (itemsTab != null && rulesTab != null) {
            graphics.renderItem(new ItemStack(ModRegistry.LAZY_CHEST), itemsTab.getX() + 2, itemsTab.getY() + 2);
            graphics.renderItem(new ItemStack(Items.HOPPER), rulesTab.getX() + 2, rulesTab.getY() + 2);
        }

        if (filtersShown()) {
            renderGrid(graphics, mouseX, mouseY);
        } else {
            drawRoleDescription(graphics);
        }

        // Checkboxes. Auto-sort is greyed out for connected inventories, which can't sort themselves.
        if (picker == Picker.NONE) {
            drawCheckbox(graphics, top + autoSortY(), rules().autoSort() && state().sortable(),
                    state().sortable() && isOverCheckbox(mouseX, mouseY, autoSortY(), AUTO_SORT_KEY), !state().sortable());
        }
        if (!receivesItems()) {
            return;
        }
        drawCheckbox(graphics, top + CHECKBOX_Y, rules().onlyExisting(), isOverCheckbox(mouseX, mouseY, CHECKBOX_Y, ONLY_EXISTING_KEY), false);
        drawCheckbox(graphics, top + LOCK_Y, rules().locked(), isOverCheckbox(mouseX, mouseY, LOCK_Y, LOCKED_KEY), false);
    }

    private void drawCheckbox(GuiGraphics graphics, int y, boolean checked, boolean hovered, boolean disabled) {
        int x = leftPos + CHECKBOX_X;
        graphics.fill(x, y, x + 10, y + 10, hovered ? 0xFFFFFFFF : disabled ? 0xFF8B8B8B : 0xFF373737);
        graphics.fill(x + 1, y + 1, x + 9, y + 9, disabled ? 0xFFA8A8A8 : 0xFF8B8B8B);
        if (checked) {
            graphics.fill(x + 3, y + 3, x + 7, y + 7, 0xFF1E5A1E);
        }
    }

    private void renderGrid(GuiGraphics graphics, int mouseX, int mouseY) {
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
                graphics.renderItem(iconFor(entry), x, y);
            } else if (i == filters.size()) {
                drawPlus(graphics, x + 5, y + 5, i == hovered); // where the next filter goes
            }
            if (i == hovered) {
                renderSlotHighlight(graphics, x, y, 0);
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
    private void drawRoleDescription(GuiGraphics graphics) {
        int left = leftPos + GRID_LEFT - 1;
        int right = left + GRID_COLUMNS * 18;
        int top = panelTop() + (receivesItems() ? ADD_ROW_Y - 1 : MANUAL_AUTO_SORT_Y + 14);
        int bottom = editorBottom() - 1;
        drawInset(graphics, left, top, right, bottom, 0xFFB4B4B4);
        Component text = Component.translatable("lazystorage.role." + rules().role().key() + ".description");
        List<FormattedCharSequence> lines = font.split(text, right - left - 8);
        int y = top + Math.max(4, (bottom - top - lines.size() * font.lineHeight) / 2 + 1);
        for (FormattedCharSequence line : lines) {
            if (y + font.lineHeight > bottom - 1) {
                break;
            }
            graphics.drawString(font, line, left + 4, y, 0x303030, false);
            y += font.lineHeight;
        }
    }

    /** A recessed box like a vanilla slot: dark top-left edge, white bottom-right edge. */
    private static void drawInset(GuiGraphics graphics, int left, int top, int right, int bottom, int inside) {
        graphics.fill(left, top, right, bottom, 0xFF373737);
        graphics.fill(left + 1, top + 1, right, bottom, 0xFFFFFFFF);
        graphics.fill(left + 1, top + 1, right - 1, bottom - 1, inside);
    }

    private void drawSlot(GuiGraphics graphics, int x, int y, int inside) {
        graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xFF373737);
        graphics.fill(x, y, x + 17, y + 17, 0xFFFFFFFF);
        graphics.fill(x, y, x + 16, y + 16, inside);
    }

    /** A 6x6 "+" marking the next free filter slot. */
    private static void drawPlus(GuiGraphics graphics, int x, int y, boolean hovered) {
        int color = hovered ? 0xFFFFFFFF : 0xFFB4B4B4;
        graphics.fill(x + 2, y, x + 4, y + 6, color);
        graphics.fill(x, y + 2, x + 6, y + 4, color);
    }

    /** Light tint per filter kind, so tags, mods and categories stand out from plain items. */
    private static int kindColor(FilterEntry.Kind kind) {
        return switch (kind) {
            case ITEM -> 0xFF8B8B8B;
            case TAG -> 0xFF7D8DB5;
            case MOD -> 0xFFA084B5;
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
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        int top = -extra; // labels are drawn relative to topPos
        graphics.drawString(font, font.substrByWidth(state().status(), 160).getString(), 8, top + 20,
                state().status().getStyle().getColor() == null ? 0x404040 : state().status().getStyle().getColor().getValue(), false);
        if (picker == Picker.NONE && receivesItems()) {
            graphics.drawString(font, Component.translatable("lazystorage.gui.rules.priority"), 8, top + 52, 0x404040, false);
            String priority = Integer.toString(rules().priority());
            graphics.drawString(font, priority, 132 - font.width(priority) / 2, top + 52, 0x404040, false);
        }
        if (picker == Picker.NONE) {
            graphics.drawString(font, Component.translatable(AUTO_SORT_KEY), CHECKBOX_X + 14, top + autoSortY() + 1,
                    state().sortable() ? 0x404040 : 0x8B8B8B, false);
        }
        if (receivesItems()) {
            graphics.drawString(font, Component.translatable(ONLY_EXISTING_KEY), CHECKBOX_X + 14, top + CHECKBOX_Y + 1, 0x404040, false);
            graphics.drawString(font, Component.translatable(LOCKED_KEY), CHECKBOX_X + 14, top + LOCK_Y + 1, 0x404040, false);
        }
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0x404040, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (picker != Picker.NONE) {
            renderPicker(graphics, mouseX, mouseY, partialTick);
            return;
        }
        int index = filterIndexAt(mouseX, mouseY);
        if (index >= 0 && menu.getCarried().isEmpty()) {
            if (index < rules().filters().size()) {
                graphics.renderComponentTooltip(font, entryTooltip(rules().filters().get(index)), mouseX, mouseY);
            } else {
                graphics.renderComponentTooltip(font, List.of(
                        Component.translatable("lazystorage.gui.rules.empty_slot"),
                        Component.translatable("lazystorage.gui.rules.empty_slot.pick").withStyle(ChatFormatting.GRAY),
                        Component.translatable("lazystorage.gui.rules.empty_slot.carry").withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
            }
        } else if (isOverCheckbox(mouseX, mouseY, CHECKBOX_Y, ONLY_EXISTING_KEY)) {
            graphics.renderTooltip(font, font.split(Component.translatable(ONLY_EXISTING_KEY + ".tooltip"), 200), mouseX, mouseY);
        } else if (isOverCheckbox(mouseX, mouseY, LOCK_Y, LOCKED_KEY)) {
            graphics.renderTooltip(font, font.split(Component.translatable(LOCKED_KEY + ".tooltip"), 200), mouseX, mouseY);
        } else if (isOverCheckbox(mouseX, mouseY, autoSortY(), AUTO_SORT_KEY)) {
            String key = AUTO_SORT_KEY + (state().sortable() ? ".tooltip" : ".unavailable");
            graphics.renderTooltip(font, font.split(Component.translatable(key), 200), mouseX, mouseY);
        } else {
            renderTooltip(graphics, mouseX, mouseY);
        }
    }

    private List<Component> entryTooltip(FilterEntry entry) {
        List<Component> lines = new ArrayList<>();
        lines.add(switch (entry.kind()) {
            case ITEM -> entry.displayStack().getHoverName().copy();
            case TAG -> Component.translatable("lazystorage.filter.tag", entry.value());
            case MOD -> Component.translatable("lazystorage.filter.mod", entry.value());
            case CATEGORY -> {
                Category.Info info = category(entry);
                yield Component.translatable("lazystorage.filter.category", info == null ? Component.literal(entry.value()) : info.name());
            }
        });
        if (entry.icon().isPresent()) {
            lines.add(Component.translatable("lazystorage.gui.rules.entry.cycle").withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("lazystorage.gui.rules.entry.remove").withStyle(ChatFormatting.GRAY));
        return lines;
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

    /** Category picker: two columns of names. */
    private int categoryRows() {
        return (pickerBottom() - pickerTopY() - 6) / PICKER_ROW;
    }

    /** Item picker: a search box, then a 9-wide grid of items. */
    private int itemGridTop() {
        return pickerTopY() + 18;
    }

    private int itemRows() {
        return (pickerBottom() - itemGridTop() - 1) / 18;
    }

    private void renderPicker(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 300); // above the items in the filter grid
        int left = pickerLeft();
        int right = pickerRight();
        int top = pickerTopY();
        int bottom = pickerBottom();
        // A raised panel in the usual GUI grey with a dark outline, so it reads as a popup over the editor.
        graphics.fill(left - 1, top - 1, right + 1, bottom + 1, 0xFF000000);
        graphics.fill(left, top, right, bottom, 0xFFFFFFFF);
        graphics.fill(left + 1, top + 1, right, bottom, 0xFF555555);
        graphics.fill(left + 1, top + 1, right - 1, bottom - 1, PANEL_COLOR);
        if (picker == Picker.CATEGORY) {
            renderCategoryPicker(graphics, mouseX, mouseY);
        } else {
            renderItemPicker(graphics, mouseX, mouseY, partialTick);
        }
        graphics.pose().popPose();
    }

    private void renderCategoryPicker(GuiGraphics graphics, int mouseX, int mouseY) {
        int left = pickerLeft();
        int top = pickerTopY();
        List<Category.Info> categories = state().categories();
        if (categories.isEmpty()) {
            graphics.drawString(font, Component.translatable("lazystorage.gui.rules.no_categories"), left + 4, top + 4, 0x404040, false);
        }
        int columnWidth = (pickerRight() - left - 6) / 2;
        int hovered = categoryIndexAt(mouseX, mouseY);
        for (int slot = 0; slot < categoryRows() * 2; slot++) {
            int index = pickerScroll * 2 + slot;
            if (index >= categories.size()) {
                break;
            }
            int x = left + 3 + (slot % 2) * columnWidth;
            int y = top + 3 + (slot / 2) * PICKER_ROW;
            if (index == hovered) {
                graphics.fill(x, y, x + columnWidth - 2, y + PICKER_ROW, 0xFFFFFFFF);
                graphics.fill(x + 1, y + 1, x + columnWidth - 3, y + PICKER_ROW - 1, 0xFFA8B8D0);
            }
            String name = font.plainSubstrByWidth(categories.get(index).name().getString(), columnWidth - 6);
            graphics.drawString(font, name, x + 2, y + 2, 0x202020, false);
        }
    }

    private void renderItemPicker(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        itemSearch.render(graphics, mouseX, mouseY, partialTick);
        int hovered = itemIndexAt(mouseX, mouseY);
        // Every visible cell is drawn as a slot, filled or not, so the picker looks like an inventory.
        for (int cell = 0; cell < itemRows() * GRID_COLUMNS; cell++) {
            int index = pickerScroll * GRID_COLUMNS + cell;
            int x = leftPos + GRID_LEFT + (cell % GRID_COLUMNS) * 18;
            int y = itemGridTop() + (cell / GRID_COLUMNS) * 18;
            drawSlot(graphics, x, y, 0xFF8B8B8B);
            if (index >= pickerItems.size()) {
                continue;
            }
            graphics.renderItem(new ItemStack(pickerItems.get(index)), x, y);
            if (index == hovered) {
                graphics.fill(x, y, x + 16, y + 16, 0x80FFFFFF);
            }
        }
        if (pickerItems.isEmpty()) {
            graphics.drawString(font, Component.translatable("lazystorage.gui.rules.no_items"), leftPos + GRID_LEFT + 2, itemGridTop() + 5, 0xE0E0E0, true);
        }
        if (hovered >= 0) {
            ItemStack stack = new ItemStack(pickerItems.get(hovered));
            graphics.renderComponentTooltip(font, List.of(stack.getHoverName(),
                    Component.translatable("lazystorage.gui.rules.item_pick").withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
        }
    }

    /** Every item, in creative-inventory order where possible, then anything the creative tabs leave out. */
    private List<Item> allItems() {
        if (allItems == null) {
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

    private void refreshPickerItems() {
        String query = itemSearch == null ? "" : itemSearch.getValue().trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) {
            pickerItems = allItems();
        } else {
            List<Item> matches = new ArrayList<>();
            for (Item item : allItems()) {
                if (BuiltInRegistries.ITEM.getKey(item).toString().contains(query)
                        || new ItemStack(item).getHoverName().getString().toLowerCase(Locale.ROOT).contains(query)) {
                    matches.add(item);
                }
            }
            pickerItems = matches;
        }
        pickerScroll = 0;
    }

    private int categoryIndexAt(double mouseX, double mouseY) {
        int left = pickerLeft();
        int columnWidth = (pickerRight() - left - 6) / 2;
        int col = (int) (mouseX - left - 3) / columnWidth;
        int row = (int) (mouseY - pickerTopY() - 3) / PICKER_ROW;
        if (mouseX < left + 3 || col < 0 || col > 1 || mouseY < pickerTopY() + 3 || row >= categoryRows()) {
            return -1;
        }
        int index = (pickerScroll + row) * 2 + col;
        return index < state().categories().size() ? index : -1;
    }

    private int itemIndexAt(double mouseX, double mouseY) {
        int x = (int) Math.floor(mouseX - leftPos - GRID_LEFT + 1);
        int y = (int) Math.floor(mouseY - itemGridTop() + 1);
        if (x < 0 || y < 0 || x >= GRID_COLUMNS * 18 || y >= itemRows() * 18) {
            return -1;
        }
        int index = (pickerScroll + y / 18) * GRID_COLUMNS + x / 18;
        return index < pickerItems.size() ? index : -1;
    }

    private boolean isOverPicker(double mouseX, double mouseY) {
        return mouseX >= pickerLeft() && mouseX < pickerRight() && mouseY >= pickerTopY() && mouseY < pickerBottom();
    }

    private int maxPickerScroll() {
        return picker == Picker.CATEGORY
                ? Math.max(0, (state().categories().size() + 1) / 2 - categoryRows())
                : Math.max(0, (pickerItems.size() + GRID_COLUMNS - 1) / GRID_COLUMNS - itemRows());
    }

    // ---- input ------------------------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (picker != Picker.NONE) {
            if (isOverPicker(mouseX, mouseY)) {
                clickPicker(mouseX, mouseY, button);
                return true;
            }
            openPicker(Picker.NONE); // a click elsewhere closes it (and still does what it would normally do)
        }
        int index = filterIndexAt(mouseX, mouseY);
        if (index >= 0) {
            clickFilter(index, button);
            return true;
        }
        if (button == 0 && isOverScrollbar(mouseX, mouseY)) {
            draggingScrollbar = true;
            scrollGridToMouse(mouseY);
            return true;
        }
        if (button == 0 && isOverCheckbox(mouseX, mouseY, CHECKBOX_Y, ONLY_EXISTING_KEY)) {
            send(StorageRulesMenu.TOGGLE_ONLY_EXISTING, 0, "");
            return true;
        }
        if (button == 0 && isOverCheckbox(mouseX, mouseY, LOCK_Y, LOCKED_KEY)) {
            send(StorageRulesMenu.TOGGLE_LOCKED, 0, "");
            return true;
        }
        if (button == 0 && state().sortable() && isOverCheckbox(mouseX, mouseY, autoSortY(), AUTO_SORT_KEY)) {
            send(StorageRulesMenu.TOGGLE_AUTO_SORT, 0, "");
            return true;
        }
        if (button == 1 && addBox.visible && addBox.isMouseOver(mouseX, mouseY)) {
            addBox.setValue("");
            return true;
        }
        boolean wasNameFocused = nameBox.isFocused();
        boolean handled = super.mouseClicked(mouseX, mouseY, button);
        if (wasNameFocused && !nameBox.isFocused()) {
            sendName();
        }
        return handled;
    }

    private void clickPicker(double mouseX, double mouseY, int button) {
        if (picker == Picker.CATEGORY) {
            int index = categoryIndexAt(mouseX, mouseY);
            if (index >= 0) {
                send(StorageRulesMenu.ADD_TEXT, 0, "%" + state().categories().get(index).id());
                openPicker(Picker.NONE);
            }
            return;
        }
        if (itemSearch.isMouseOver(mouseX, mouseY)) {
            if (button == 1) {
                itemSearch.setValue("");
            }
            itemSearch.mouseClicked(mouseX, mouseY, button);
            setFocused(itemSearch);
            return;
        }
        int index = itemIndexAt(mouseX, mouseY);
        if (index >= 0) {
            send(StorageRulesMenu.ADD_TEXT, 0, BuiltInRegistries.ITEM.getKey(pickerItems.get(index)).toString());
            if (!hasShiftDown()) {
                openPicker(Picker.NONE);
            }
        }
    }

    private void clickFilter(int index, int button) {
        boolean hasEntry = index < rules().filters().size();
        if (!menu.getCarried().isEmpty() && button == 0) {
            send(StorageRulesMenu.ADD_CARRIED, 0, "");
        } else if (hasEntry && button == 0) {
            send(StorageRulesMenu.CYCLE_ENTRY, index, "");
        } else if (hasEntry && button == 1) {
            send(StorageRulesMenu.REMOVE_ENTRY, index, "");
        } else if (!hasEntry && button == 0) {
            openPicker(Picker.ITEM);
        }
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingScrollbar) {
            scrollGridToMouse(mouseY);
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
        int step = -(int) Math.signum(scrollY);
        if (picker != Picker.NONE && isOverPicker(mouseX, mouseY)) {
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
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int mouseButton) {
        boolean outsidePanel = mouseX < guiLeft || mouseY < guiTop - extra
                || mouseX >= guiLeft + imageWidth || mouseY >= guiTop + imageHeight;
        return outsidePanel && !isOverScrollbar(mouseX, mouseY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        boolean enter = keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER;
        if (keyCode == InputConstants.KEY_ESCAPE && picker != Picker.NONE) {
            openPicker(Picker.NONE);
            return true;
        }
        if (picker == Picker.ITEM && itemSearch.isFocused()) {
            itemSearch.keyPressed(keyCode, scanCode, modifiers);
            return true; // so typing "e" doesn't close the screen
        }
        if (addBox.isFocused() && keyCode != InputConstants.KEY_ESCAPE) {
            if (enter) {
                submitAddBox();
            } else {
                addBox.keyPressed(keyCode, scanCode, modifiers);
            }
            return true;
        }
        if (nameBox.isFocused() && keyCode != InputConstants.KEY_ESCAPE) {
            if (enter) {
                sendName();
                nameBox.setFocused(false);
                setFocused(null);
            } else {
                nameBox.keyPressed(keyCode, scanCode, modifiers);
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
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

    private void sendName() {
        if (!nameInitialised) {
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

    private boolean isOverCheckbox(double mouseX, double mouseY, int y, String labelKey) {
        int width = 14 + font.width(Component.translatable(labelKey));
        return picker == Picker.NONE && (receivesItems() || labelKey.equals(AUTO_SORT_KEY)) && mouseX >= leftPos + CHECKBOX_X && mouseX < leftPos + CHECKBOX_X + width
                && mouseY >= panelTop() + y && mouseY < panelTop() + y + 10;
    }
}
