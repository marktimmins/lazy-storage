package com.lazystorage.client;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import com.lazystorage.chest.FrontIcon;
import com.lazystorage.chest.LazyChestMenu;
import com.lazystorage.network.RenameChestPayload;
import com.lazystorage.platform.Services;
import com.lazystorage.registry.ModRegistry;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import yalter.mousetweaks.api.MouseTweaksDisableWheelTweak;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Lazy Chest GUI: vanilla chest look, only as tall as the chest needs (up to 6 rows, then a scrollbar).
 * <ul>
 *     <li>Sort button, or the sort key ({@link LazyKeys#SORT}, middle-click by default) in the chest area (SPEC.md 6.1)</li>
 *     <li>Sort-rule button</li>
 *     <li>Tabs on the left: the chest's items, and its routing rules</li>
 *     <li>Click the title (marked with a pencil) to rename: Enter saves, Esc cancels, empty clears the label</li>
 *     <li>Shift + drag across slots quick-moves every slot you pass over (left to Mouse Tweaks when installed)</li>
 * </ul>
 */
// The scroll wheel scrolls the chest; Mouse Tweaks would also move the stack under the mouse (playtest).
@MouseTweaksDisableWheelTweak
public class LazyChestScreen extends AbstractContainerScreen<LazyChestMenu> {

    private static final Identifier CHEST_BG = Identifier.withDefaultNamespace("textures/gui/container/generic_54.png");
    private static final int PANEL_COLOR = 0xFFC6C6C6;
    private static final int GRID_TOP = 18;
    private static final int SCROLLBAR_X = 176 + 2;
    private static final int SCROLLBAR_WIDTH = 8;
    private static final int THUMB_HEIGHT = 15;
    private static final int TITLE_WIDTH = 148; // the whole title row now (the sort buttons sit above the panel)
    private static final int PENCIL_SIZE = 7;
    /** Mouse Tweaks does shift-drag (and more) in every screen; when present, let it own the gesture. */
    private static final boolean MOUSE_TWEAKS = Services.PLATFORM.isModLoaded("mousetweaks");

    private final int gridHeight;
    private Button sortRuleButton;
    private Button sortButton;
    private boolean draggingScrollbar;
    private Component displayTitle;
    @Nullable
    private EditBox renameBox;
    private Button itemsTab;
    private Button rulesTab;
    private final ItemPicker iconPicker;
    /** Slots already quick-moved during the current shift-drag. */
    private final Set<Slot> shiftDragged = new HashSet<>();

    public LazyChestScreen(LazyChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.gridHeight = menu.viewRows() * 18;
        this.imageHeight = 114 + gridHeight;
        this.inventoryLabelY = this.imageHeight - 94;
        this.displayTitle = title;
        this.iconPicker = new ItemPicker(Minecraft.getInstance().font,
                Component.translatable("lazystorage.gui.icon.pick"), (item, shift) -> {
                    sendButton(LazyChestMenu.BUTTON_PICK_ICON_BASE + BuiltInRegistries.ITEM.getId(item));
                    return false;
                });
    }

    @Override
    protected void init() {
        super.init();
        // Tabs on the left, like the controller terminal: this chest's items, and its rules.
        itemsTab = addRenderableWidget(Button.builder(Component.empty(), b -> { })
                .bounds(leftPos - 22, topPos + 4, 20, 20)
                .tooltip(Tooltip.create(Component.translatable("lazystorage.gui.tab.items")))
                .build());
        itemsTab.active = false; // the open tab is shown pressed
        rulesTab = addRenderableWidget(Button.builder(Component.empty(), b -> sendButton(LazyChestMenu.BUTTON_OPEN_RULES))
                .bounds(leftPos - 22, topPos + 26, 20, 20)
                .tooltip(Tooltip.create(Component.translatable("lazystorage.gui.tab.rules")))
                .build());
        // Above the panel, right-aligned like the terminal's (decision 64): the sort rule, then Sort.
        sortRuleButton = addRenderableWidget(Button.builder(menu.sortRule().label(),
                        b -> sendButton(LazyChestMenu.BUTTON_CYCLE_SORT_RULE))
                .bounds(TopButtons.labelX(leftPos + imageWidth), TopButtons.y(topPos), TopButtons.LABEL_WIDTH, TopButtons.HEIGHT)
                .tooltip(Tooltip.create(Component.translatable("lazystorage.gui.sort_rule.tooltip")))
                .build());
        sortButton = addRenderableWidget(Button.builder(Component.empty(), b -> sendButton(LazyChestMenu.BUTTON_SORT))
                .bounds(TopButtons.iconX(leftPos + imageWidth), TopButtons.y(topPos), TopButtons.ICON_WIDTH, TopButtons.HEIGHT)
                .tooltip(Tooltip.create(Component.translatable("lazystorage.gui.sort").withStyle(ChatFormatting.YELLOW).append("\n")
                        .append(Component.translatable("lazystorage.gui.sort.tooltip", LazyKeys.sortKeyName())
                                .withStyle(ChatFormatting.GRAY))))
                .build());
        renameBox = null;
        // Over the chest grid and the main inventory: picking an icon needs neither.
        int pickerBottom = topPos + GRID_TOP + gridHeight + 13 + 3 * 18 + 1;
        addWidget(iconPicker.setBounds(leftPos + 6, topPos + 16, leftPos + imageWidth - 6, pickerBottom, leftPos + 8));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        sortRuleButton.setMessage(menu.sortRule().label());
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.item(new ItemStack(ModRegistry.LAZY_CHEST), itemsTab.getX() + 2, itemsTab.getY() + 2);
        graphics.item(new ItemStack(Items.HOPPER), rulesTab.getX() + 2, rulesTab.getY() + 2);
        TopButtons.drawSortIcon(graphics, sortButton, false);
        if (iconPicker.isOpen()) {
            iconPicker.extractRenderState(graphics, mouseX, mouseY, partialTick);
        } else if (isOverIcon(mouseX, mouseY)) {
            graphics.setComponentTooltipForNextFrame(font, iconTooltip(), mouseX, mouseY);
        } else {
        }
        if (renameBox == null && isOverTitle(mouseX, mouseY)) {
            graphics.setTooltipForNextFrame(font, Component.translatable("lazystorage.gui.rename.tooltip"), mouseX, mouseY);
        }
    }

    /**
     * Slots with stack upgrades can hold more than 99, which vanilla's count text can't fit: those counts are drawn
     * smaller so they fit the slot (exact up to 9,999, which covers every Lazy Chest slot).
     */
    @Override
    protected void extractSlot(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY) {
        ItemStack stack = slot.getItem();
        if (slot.index >= menu.viewSlots() || stack.getCount() <= 99) {
            super.extractSlot(graphics, slot, mouseX, mouseY);
            return;
        }
        graphics.pose().pushMatrix();
        graphics.item(stack, slot.x, slot.y, slot.x + slot.y * imageWidth);
        graphics.itemDecorations(font, stack, slot.x, slot.y, ""); // durability bar etc., no count
        StackCounts.render(graphics, font, StackCounts.compact(stack.getCount()), slot.x, slot.y);
        graphics.pose().popMatrix();
    }

    /** A visible slot holding more than one normal stack says how many it holds. */
    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        List<Component> lines = super.getTooltipFromContainerItem(stack);
        if (stack.getCount() > stack.getMaxStackSize()) {
            lines = new ArrayList<>(lines);
            lines.add(Component.translatable("lazystorage.gui.stored", NumberFormat.getIntegerInstance().format(stack.getCount()))
                    .withStyle(ChatFormatting.GOLD));
        }
        return lines;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        // Same two-part blit as vanilla's chest screens, cut to this chest's row count.
        int topHeight = gridHeight + 17;
        graphics.blit(RenderPipelines.GUI_TEXTURED, CHEST_BG, leftPos, topPos, 0.0F, 0.0F, imageWidth, topHeight, 256, 256);
        graphics.blit(RenderPipelines.GUI_TEXTURED, CHEST_BG, leftPos, topPos + topHeight, 0.0F, 126.0F, imageWidth, 96, 256, 256);

        // Cells past the chest's capacity (a partly used last row) blend into the panel.
        int firstIndex = menu.scrollRow() * LazyChestMenu.COLUMNS;
        for (int i = 0; i < menu.viewSlots(); i++) {
            if (firstIndex + i >= menu.visibleSlots()) {
                int x = leftPos + 7 + (i % LazyChestMenu.COLUMNS) * 18;
                int y = topPos + GRID_TOP - 1 + (i / LazyChestMenu.COLUMNS) * 18;
                graphics.fill(x, y, x + 18, y + 18, PANEL_COLOR);
            }
        }

        drawIconPanel(graphics);

        if (canScroll()) {
            int trackX = leftPos + SCROLLBAR_X;
            int trackY = topPos + GRID_TOP;
            graphics.fill(trackX - 1, trackY - 1, trackX + SCROLLBAR_WIDTH + 1, trackY + gridHeight + 1, 0xFF373737);
            graphics.fill(trackX, trackY, trackX + SCROLLBAR_WIDTH, trackY + gridHeight, 0xFF8B8B8B);
            int thumbY = trackY + Math.round((gridHeight - THUMB_HEIGHT) * (menu.scrollRow() / (float) menu.maxScrollRow()));
            graphics.fill(trackX, thumbY, trackX + SCROLLBAR_WIDTH, thumbY + THUMB_HEIGHT, PANEL_COLOR);
            graphics.fill(trackX + SCROLLBAR_WIDTH - 1, thumbY, trackX + SCROLLBAR_WIDTH, thumbY + THUMB_HEIGHT, 0xFF555555);
            graphics.fill(trackX, thumbY + THUMB_HEIGHT - 1, trackX + SCROLLBAR_WIDTH, thumbY + THUMB_HEIGHT, 0xFF555555);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (renameBox == null) {
            String shown = font.plainSubstrByWidth(displayTitle.getString(), TITLE_WIDTH);
            graphics.text(font, shown, titleLabelX, titleLabelY, 0xFF404040, false);
            drawPencil(graphics, titleLabelX + font.width(shown) + 3, titleLabelY,
                    isOverTitle(mouseX, mouseY));
        }
        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFF404040, false);
        if (canScroll()) {
            Component rows = Component.literal((menu.scrollRow() + 1) + "/" + (menu.maxScrollRow() + 1));
            graphics.text(font, rows, imageWidth - 8 - font.width(rows), inventoryLabelY, 0xFF707070, false);
        }
    }

    // ---- front icon slot -----------------------------------------------------------------------------------

    /** A small raised panel under the tabs holding the front icon slot, in vanilla's panel and slot colours. */
    private void drawIconPanel(GuiGraphicsExtractor graphics) {
        int x0 = leftPos + LazyChestMenu.ICON_X - 3;
        int y0 = topPos + LazyChestMenu.ICON_Y - 3;
        int x1 = x0 + 22;
        int y1 = y0 + 22;
        graphics.fill(x0, y0, x1, y1, 0xFF000000);
        graphics.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, 0xFF555555);
        graphics.fill(x0 + 1, y0 + 1, x1 - 2, y1 - 2, 0xFFFFFFFF);
        graphics.fill(x0 + 2, y0 + 2, x1 - 2, y1 - 2, PANEL_COLOR);
        int sx = leftPos + LazyChestMenu.ICON_X - 1;
        int sy = topPos + LazyChestMenu.ICON_Y - 1;
        graphics.fill(sx, sy, sx + 18, sy + 18, 0xFFFFFFFF);
        graphics.fill(sx, sy, sx + 17, sy + 17, 0xFF373737);
        graphics.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xFF8B8B8B);
        if (menu.frontIconMode() == FrontIcon.Mode.OFF) {
            // A faint cross: the front shows nothing.
            for (int k = 0; k < 8; k++) {
                pixel(graphics, sx + 5 + k, sy + 5 + k, 0xFF6B6B6B);
                pixel(graphics, sx + 12 - k, sy + 5 + k, 0xFF6B6B6B);
            }
        }
    }

    private List<Component> iconTooltip() {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("lazystorage.gui.icon"));
        FrontIcon.Mode mode = menu.frontIconMode();
        ItemStack shown = menu.getSlot(menu.iconSlotIndex()).getItem();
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

    private boolean isOverIcon(double mouseX, double mouseY) {
        int x = leftPos + LazyChestMenu.ICON_X - 1;
        int y = topPos + LazyChestMenu.ICON_Y - 1;
        return mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18;
    }

    /** Areas outside the panel that recipe viewers should keep clear of: the tabs and the icon slot. */
    public List<Rect2i> extraAreas() {
        return List.of(new Rect2i(leftPos - 23, topPos + 4, 22, LazyChestMenu.ICON_Y + 19 - 4),
                TopButtons.area(leftPos + imageWidth, topPos));
    }

    /** A 7x7 pixel pencil marking the title as editable. Brighter while hovered. */
    private static void drawPencil(GuiGraphicsExtractor graphics, int x, int y, boolean hovered) {
        int body = hovered ? 0xFFFFD34D : 0xFFD9A62E;
        int eraser = hovered ? 0xFFFF9C9C : 0xFFD97878;
        int wood = 0xFFE7C99A;
        int tip = 0xFF3A3A3A;
        for (int k = 1; k <= 4; k++) {          // diagonal body, two pixels thick
            pixel(graphics, x + k, y + 6 - k, body);
            pixel(graphics, x + k + 1, y + 6 - k, body);
        }
        pixel(graphics, x, y + 6, tip);
        pixel(graphics, x + 1, y + 6, wood);
        pixel(graphics, x, y + 5, wood);
        pixel(graphics, x + 5, y, eraser);
        pixel(graphics, x + 6, y, eraser);
        pixel(graphics, x + 6, y + 1, eraser);
    }

    private static void pixel(GuiGraphicsExtractor graphics, int x, int y, int color) {
        graphics.fill(x, y, x + 1, y + 1, color);
    }

    // ---- rename -----------------------------------------------------------------------------------------------

    private void startRename() {
        renameBox = new EditBox(font, leftPos + titleLabelX - 1, topPos + titleLabelY - 2, TITLE_WIDTH, 12,
                Component.translatable("lazystorage.gui.rename"));
        renameBox.setMaxLength(RenameChestPayload.MAX_LENGTH);
        // Start from the current label; the default "Lazy Chest" title starts empty.
        renameBox.setValue(displayTitle.equals(title) && title.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents
                ? "" : displayTitle.getString());
        addRenderableWidget(renameBox);
        setFocused(renameBox);
        renameBox.setFocused(true);
    }

    private void finishRename(boolean save) {
        if (renameBox == null) {
            return;
        }
        if (save) {
            String name = renameBox.getValue().strip();
            Services.PLATFORM.sendToServer(new RenameChestPayload(name));
            displayTitle = name.isEmpty() ? Component.translatable("container.lazystorage.lazy_chest") : Component.literal(name);
        }
        removeWidget(renameBox);
        renameBox = null;
        setFocused(null);
    }

    private void closePicker() {
        iconPicker.close();
        setFocused(null);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int keyCode = event.key();
        int scanCode = event.keycode();
        int modifiers = event.modifiers();

        if (iconPicker.isOpen()) {
            if (!iconPicker.keyPressed(event)) {
                return super.keyPressed(event);
            }
            if (!iconPicker.isOpen()) {
                setFocused(null);
            }
            return true;
        }
        if (renameBox != null) {
            if (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) {
                finishRename(true);
            } else if (keyCode == InputConstants.KEY_ESCAPE) {
                finishRename(false);
            } else {
                renameBox.keyPressed(event);
            }
            return true; // swallow everything else so e.g. "E" doesn't close the screen while typing
        }
        if (LazyKeys.sortMatchesKey(event)) {
            sendButton(LazyChestMenu.BUTTON_SORT); // the sort key bound to a keyboard key
            return true;
        }
        return super.keyPressed(event);
    }

    // ---- mouse ------------------------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();

        if (iconPicker.isOpen()) {
            if (iconPicker.mouseClicked(mouseX, mouseY, button, false)) {
                if (!iconPicker.isOpen()) {
                    setFocused(null);
                }
                return true;
            }
            closePicker(); // a click elsewhere closes it, and does nothing else
            return true;
        }
        if (button == 0 && isOverIcon(mouseX, mouseY) && menu.getCarried().isEmpty()) {
            iconPicker.open();
            setFocused(iconPicker.search());
            iconPicker.search().setFocused(true);
            return true;
        }
        if (renameBox != null && !renameBox.isMouseOver(mouseX, mouseY)) {
            finishRename(true); // clicking elsewhere saves, like most text fields
        }
        if (button == 0 && renameBox == null && isOverTitle(mouseX, mouseY)) {
            startRename();
            return true;
        }
        // The sort key (middle-click by default, rebindable). In creative, middle-clicking an item still picks it.
        if (LazyKeys.sortMatchesMouse(event) && isOverGrid(mouseX, mouseY)
                && !(button == 2 && minecraft.player.isCreative() && hoveredSlot != null && hoveredSlot.hasItem())) {
            sendButton(LazyChestMenu.BUTTON_SORT);
            return true;
        }
        if (button == 0 && isOverScrollbar(mouseX, mouseY)) {
            draggingScrollbar = true;
            scrollToMouse(mouseY);
            return true;
        }
        shiftDragged.clear();
        if (button == 0 && event.hasShiftDown() && hoveredSlot != null) {
            shiftDragged.add(hoveredSlot); // vanilla quick-moves this one; the drag handles the rest
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();

        if (draggingScrollbar) {
            scrollToMouse(mouseY);
            return true;
        }
        if (!MOUSE_TWEAKS && button == 0 && event.hasShiftDown() && menu.getCarried().isEmpty()) {
            Slot slot = hoveredSlot;
            if (slot != null && slot.hasItem() && shiftDragged.add(slot)) {
                slotClicked(slot, slot.index, 0, ContainerInput.QUICK_MOVE);
            }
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
        shiftDragged.clear();
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (iconPicker.isOpen()) {
            iconPicker.mouseScrolled(mouseX, mouseY, scrollY);
            return true;
        }
        if (canScroll() && (isOverGrid(mouseX, mouseY) || isOverScrollbar(mouseX, mouseY))) {
            scrollTo(menu.scrollRow() - (int) Math.signum(scrollY));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop) {
        return super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop) && !isOverScrollbar(mouseX, mouseY)
                && !isOverIcon(mouseX, mouseY);
    }

    private void scrollToMouse(double mouseY) {
        float fraction = (float) (mouseY - topPos - GRID_TOP - THUMB_HEIGHT / 2.0) / (gridHeight - THUMB_HEIGHT);
        scrollTo(Math.round(Math.max(0, Math.min(1, fraction)) * menu.maxScrollRow()));
    }

    /** Scrolls locally and tells the server, so both sides map viewport slots to the same chest slots. */
    private void scrollTo(int row) {
        int before = menu.scrollRow();
        menu.setScrollRow(row);
        if (menu.scrollRow() != before) {
            sendButton(LazyChestMenu.BUTTON_SCROLL_BASE + menu.scrollRow());
        }
    }

    private void sendButton(int id) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    private boolean canScroll() {
        return menu.maxScrollRow() > 0;
    }

    /** The title text plus its pencil icon (screen coordinates). */
    private boolean isOverTitle(double mouseX, double mouseY) {
        int width = font.width(font.plainSubstrByWidth(displayTitle.getString(), TITLE_WIDTH)) + 3 + PENCIL_SIZE;
        return mouseX >= leftPos + titleLabelX - 1 && mouseX < leftPos + titleLabelX + width + 1
                && mouseY >= topPos + titleLabelY - 2 && mouseY < topPos + titleLabelY + 10;
    }

    private boolean isOverGrid(double mouseX, double mouseY) {
        return mouseX >= leftPos + 7 && mouseX < leftPos + 7 + LazyChestMenu.COLUMNS * 18
                && mouseY >= topPos + GRID_TOP - 1 && mouseY < topPos + GRID_TOP - 1 + gridHeight;
    }

    private boolean isOverScrollbar(double mouseX, double mouseY) {
        return canScroll() && mouseX >= leftPos + SCROLLBAR_X - 1 && mouseX < leftPos + SCROLLBAR_X + SCROLLBAR_WIDTH + 1
                && mouseY >= topPos + GRID_TOP && mouseY < topPos + GRID_TOP + gridHeight;
    }
}
