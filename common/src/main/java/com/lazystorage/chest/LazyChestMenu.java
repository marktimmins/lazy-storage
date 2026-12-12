package com.lazystorage.chest;

import com.lazystorage.network.RenameChestPayload;
import com.lazystorage.registry.ModRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import com.lazystorage.routing.StorageRulesMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Lazy Chest menu: a 9-wide viewport of {@link ViewSlot}s that scrolls over the chest's slots, plus the player
 * inventory.
 * <p>
 * The viewport height ({@code viewRows}, 1 to 6) is chosen when the menu opens and sent to the client as
 * open data, so the screen is only as tall as the chest needs. If the chest grows while open, the extra rows are
 * reachable by scrolling. The live slot count and sort rule are synced through {@link ContainerData}.
 * <p>
 * Simple actions use vanilla menu buttons ({@link #clickMenuButton}); renaming uses {@link RenameChestPayload}.
 * <p>
 * <b>Stack upgrades (SPEC.md 3.4):</b> each view slot is a <i>visible</i> slot, backed by a group of real chest
 * slots. On the server it shows the group's total as one stack (the count can exceed 64, which vanilla's slot sync
 * carries fine), and clicks on it are handled here ({@link #clickView}) rather than by vanilla, since the cursor
 * can only ever hold one normal stack. The client doesn't predict those clicks; it waits for the server's sync.
 */
public class LazyChestMenu extends AbstractContainerMenu {

    public static final int COLUMNS = 9;
    public static final int MAX_VIEW_ROWS = 6;

    public static final int BUTTON_SORT = 0;
    public static final int BUTTON_CYCLE_SORT_RULE = 1;
    public static final int BUTTON_OPEN_RULES = 2;
    /** Button ids from this value upward set the scroll row: id = BUTTON_SCROLL_BASE + row. */
    public static final int BUTTON_SCROLL_BASE = 100;
    /**
     * Button ids from this value upward pin an item from the icon picker as the front icon:
     * id = BUTTON_PICK_ICON_BASE + the item's registry id (synced between client and server).
     */
    public static final int BUTTON_PICK_ICON_BASE = 1_000_000;

    private static final int DATA_VISIBLE_SLOTS = 0;
    private static final int DATA_SORT_RULE = 1;
    private static final int DATA_MULTIPLIER = 2;
    private static final int DATA_ICON_MODE = 3;
    private static final int DATA_COUNT = 4;
    /** The front icon slot, left of the panel under the tabs (menu coordinates). */
    public static final int ICON_X = -20;
    private static final int SORT_COOLDOWN_TICKS = 4;
    public static final int ICON_Y = 54;

    private final Container container;
    private final ContainerData data;
    /** Server side only (null on the client). */
    @Nullable
    private final LazyChestBlockEntity chest;
    private final int viewRows;
    private int scrollRow;
    private long lastSortTick = Long.MIN_VALUE / 2;

    /** Client constructor. */
    public LazyChestMenu(int containerId, Inventory inventory, int viewRows) {
        this(containerId, inventory, new DisplayContainer(2 * ChestUpgrades.HARD_MAX_VISIBLE_SLOTS),
                new SimpleContainerData(DATA_COUNT), null, viewRows);
    }

    /** Server constructor. */
    public LazyChestMenu(int containerId, Inventory inventory, LazyChestBlockEntity chest) {
        this(containerId, inventory, chest, serverData(chest), chest, viewRowsFor(chest));
    }

    private LazyChestMenu(int containerId, Inventory inventory, Container container, ContainerData data,
                          @Nullable LazyChestBlockEntity chest, int viewRows) {
        super(ModRegistry.LAZY_CHEST_MENU, containerId);
        this.container = container;
        this.data = data;
        this.chest = chest;
        this.viewRows = Math.max(1, Math.min(viewRows, MAX_VIEW_ROWS));
        container.startOpen(inventory.player);

        for (int row = 0; row < this.viewRows; row++) {
            for (int col = 0; col < COLUMNS; col++) {
                addSlot(new ViewSlot(row * COLUMNS + col, 8 + col * 18, 18 + row * 18));
            }
        }
        int inventoryTop = 18 + this.viewRows * 18 + 13;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, inventoryTop + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, inventoryTop + 58));
        }
        // Last, so the view and inventory slot indices stay as they were.
        addSlot(new IconSlot());
        addDataSlots(data);
    }

    /** Rows the screen should show: just enough for the chest, up to 6 (then it scrolls). */
    public static int viewRowsFor(LazyChestBlockEntity chest) {
        return Math.min(MAX_VIEW_ROWS, (chest.visibleSlots() + COLUMNS - 1) / COLUMNS);
    }

    private static ContainerData serverData(LazyChestBlockEntity chest) {
        return new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case DATA_VISIBLE_SLOTS -> chest.visibleSlots();
                    case DATA_SORT_RULE -> chest.sortRule().ordinal();
                    case DATA_MULTIPLIER -> chest.multiplier();
                    case DATA_ICON_MODE -> chest.frontIcon().mode().ordinal();
                    default -> 0;
                };
            }

            @Override
            public void set(int index, int value) {
                // Server-authoritative; clients never write these.
            }

            @Override
            public int getCount() {
                return DATA_COUNT;
            }
        };
    }

    // ---- state shared with the screen -------------------------------------------------------------------------

    public int viewRows() {
        return viewRows;
    }

    public int viewSlots() {
        return viewRows * COLUMNS;
    }

    public int visibleSlots() {
        return Math.min(data.get(DATA_VISIBLE_SLOTS), container.getContainerSize());
    }

    public SortRule sortRule() {
        return SortRule.byId(data.get(DATA_SORT_RULE));
    }

    /** Real slots per visible slot (the stack upgrade's multiplier). */
    public int multiplier() {
        return Math.max(1, data.get(DATA_MULTIPLIER));
    }

    public FrontIcon.Mode frontIconMode() {
        return FrontIcon.Mode.byId(data.get(DATA_ICON_MODE));
    }

    /** Index of the front icon slot (after the player's inventory). */
    public int iconSlotIndex() {
        return viewSlots() + 36;
    }

    public int totalRows() {
        return (visibleSlots() + COLUMNS - 1) / COLUMNS;
    }

    public int maxScrollRow() {
        return Math.max(0, totalRows() - viewRows);
    }

    public int scrollRow() {
        return scrollRow;
    }

    public void setScrollRow(int row) {
        scrollRow = Math.max(0, Math.min(row, maxScrollRow()));
    }

    // ---- actions (server) -------------------------------------------------------------------------------------

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id >= BUTTON_PICK_ICON_BASE) {
            Item item = BuiltInRegistries.ITEM.byId(id - BUTTON_PICK_ICON_BASE);
            if (chest != null && item != Items.AIR) {
                setFrontIcon(FrontIcon.pin(new ItemStack(item)));
            }
            return true;
        }
        if (id >= BUTTON_SCROLL_BASE) {
            setScrollRow(id - BUTTON_SCROLL_BASE);
            // The client caches contents by chest slot, but the server only re-sends menu slots it thinks changed.
            // Re-send them all, or a slot that was cached from an earlier scroll would show stale ("ghost") items.
            sendAllDataToRemote();
            return true;
        }
        if (chest == null) {
            return false;
        }
        switch (id) {
            case BUTTON_SORT -> {
                // One sort per few ticks: a sort walks the whole chest, and a modified client could spam it.
                long now = player.level().getGameTime();
                if (now - lastSortTick >= SORT_COOLDOWN_TICKS) {
                    lastSortTick = now;
                    chest.sortByPlayer();
                }
            }
            case BUTTON_CYCLE_SORT_RULE -> chest.cycleSortRule();
            case BUTTON_OPEN_RULES -> {
                if (player instanceof ServerPlayer serverPlayer) {
                    StorageRulesMenu.open(serverPlayer, chest, null, StorageRulesMenu.ORIGIN_CHEST);
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Renames the chest; a blank name clears the label. */
    public void rename(String name) {
        if (chest == null) {
            return;
        }
        String trimmed = name.strip();
        if (trimmed.length() > RenameChestPayload.MAX_LENGTH) {
            trimmed = trimmed.substring(0, RenameChestPayload.MAX_LENGTH);
        }
        Component label = trimmed.isEmpty() ? null : Component.literal(trimmed);
        if (label != null && chest.rules().autoName()) {
            chest.setRules(chest.rules().withAutoName(false)); // a typed name wins over the auto name
        }
        chest.rename(label);
    }

    // ---- clicks -------------------------------------------------------------------------------------------------

    @Override
    public void clicked(int slotId, int button, ContainerInput clickType, Player player) {
        if (slotId == iconSlotIndex()) {
            if (chest != null && clickType == ContainerInput.PICKUP) {
                clickIcon(button);
            }
            return; // never takes or holds items
        }
        boolean viewSlot = slotId >= 0 && slotId < viewSlots();
        boolean handled = clickType == ContainerInput.PICKUP || clickType == ContainerInput.QUICK_MOVE
                || clickType == ContainerInput.SWAP || clickType == ContainerInput.THROW;
        if (viewSlot && handled) {
            ViewSlot slot = (ViewSlot) slots.get(slotId);
            if (chest != null && slot.isActive() && validButton(clickType, button)) {
                clickView(slot.group(), button, clickType, player);
            }
            return; // the client waits for the server
        }
        super.clicked(slotId, button, clickType, player);
    }

    /**
     * The buttons vanilla's own click handling accepts. A modified client can send anything; without this a hotbar
     * swap with button 41 would delete the items and 36-39 would put any stack into the armour slots.
     */
    private static boolean validButton(ContainerInput clickType, int button) {
        return switch (clickType) {
            case SWAP -> button >= 0 && button < Inventory.getSelectionSize() || button == Inventory.SLOT_OFFHAND;
            case PICKUP, THROW -> button == 0 || button == 1;
            default -> true;
        };
    }

    /**
     * The front icon slot (decision 56): left-click with an item pins it (nothing is used up), right-click turns
     * Auto off, or switches back to Auto from Off or a pinned item. Left-click empty-handed opens the item picker
     * on the client, which pins with {@link #BUTTON_PICK_ICON_BASE}.
     */
    private void clickIcon(int button) {
        ItemStack carried = getCarried();
        if (button == 1) {
            setFrontIcon(chest.frontIcon().mode() == FrontIcon.Mode.AUTO ? FrontIcon.OFF : FrontIcon.DEFAULT);
        } else if (!carried.isEmpty()) {
            setFrontIcon(FrontIcon.pin(carried));
        }
    }

    private void setFrontIcon(FrontIcon icon) {
        if (!icon.equals(chest.frontIcon())) {
            chest.setFrontIcon(icon);
            chest.playSound(icon.mode() == FrontIcon.Mode.PINNED ? SoundEvents.ITEM_FRAME_ADD_ITEM
                    : SoundEvents.ITEM_FRAME_REMOVE_ITEM, 1.0f);
        }
    }

    /**
     * A click on a visible slot (SPEC.md 3.4):
     * <ul>
     *     <li>left-click takes up to one normal stack, right-click half of that</li>
     *     <li>holding an item: left-click stores all of it, right-click stores one; a different item is swapped
     *     only if the slot's contents fit on the cursor</li>
     *     <li>shift-click moves as much as fits into the inventory</li>
     *     <li>number keys swap with the hotbar, Q drops one (Ctrl + Q a stack)</li>
     * </ul>
     */
    private void clickView(int group, int button, ContainerInput clickType, Player player) {
        ItemStack shown = chest.groupDisplay(group);
        int stack = shown.isEmpty() ? 0 : Math.min(shown.getCount(), shown.getMaxStackSize());
        ItemStack carried = getCarried();
        switch (clickType) {
            case PICKUP -> {
                if (carried.isEmpty()) {
                    if (!shown.isEmpty()) {
                        setCarried(chest.removeFromGroup(group, button == 1 ? (stack + 1) / 2 : stack));
                    }
                } else if (shown.isEmpty() || ItemStack.isSameItemSameComponents(shown, carried)) {
                    int amount = button == 1 ? 1 : carried.getCount();
                    ItemStack rest = chest.insertIntoGroup(group, carried.split(amount));
                    carried.grow(rest.getCount());
                    setCarried(carried);
                } else if (shown.getCount() <= shown.getMaxStackSize() && carried.getCount() <= chest.groupCapacity(carried)) {
                    ItemStack taken = chest.removeFromGroup(group, shown.getCount());
                    chest.insertIntoGroup(group, carried);
                    setCarried(taken);
                }
            }
            case QUICK_MOVE -> {
                while (true) {
                    ItemStack now = chest.groupDisplay(group);
                    if (now.isEmpty()) {
                        break;
                    }
                    ItemStack taken = chest.removeFromGroup(group, Math.min(now.getCount(), now.getMaxStackSize()));
                    int before = taken.getCount();
                    moveItemStackTo(taken, viewSlots(), iconSlotIndex(), true);
                    if (!taken.isEmpty()) {
                        chest.insertIntoGroup(group, taken); // inventory full: put the rest back
                    }
                    if (!taken.isEmpty() || taken.getCount() == before) {
                        break;
                    }
                }
            }
            case SWAP -> {
                Inventory inventory = player.getInventory();
                ItemStack held = inventory.getItem(button);
                if (held.isEmpty()) {
                    if (!shown.isEmpty()) {
                        inventory.setItem(button, chest.removeFromGroup(group, stack));
                    }
                } else if (shown.isEmpty() || ItemStack.isSameItemSameComponents(shown, held)) {
                    inventory.setItem(button, chest.insertIntoGroup(group, held.copy()));
                } else if (shown.getCount() <= shown.getMaxStackSize() && held.getCount() <= chest.groupCapacity(held)) {
                    ItemStack taken = chest.removeFromGroup(group, shown.getCount());
                    chest.insertIntoGroup(group, held.copy());
                    inventory.setItem(button, taken);
                }
            }
            case THROW -> {
                if (carried.isEmpty() && !shown.isEmpty()) {
                    player.drop(chest.removeFromGroup(group, button == 1 ? stack : 1), true, net.minecraft.util.Prediction.PREDICTED);
                }
            }
            default -> {
            }
        }
    }

    /** Shift-click in the inventory stores the stack in the whole chest, not just the rows in view. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (index < viewSlots() || index >= iconSlotIndex() || !slot.hasItem() || chest == null) {
            return ItemStack.EMPTY; // view slots are handled by clickView; the client waits for the server
        }
        ItemStack stack = slot.getItem();
        int before = stack.getCount();
        ItemStack remainder = ContainerInsert.insert(chest, stack.copy(), chest.getContainerSize());
        if (remainder.getCount() == before) {
            return ItemStack.EMPTY;
        }
        slot.setByPlayer(remainder);
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return container.stillValid(player);
    }

    /** Whether this menu shows the given chest (server side). */
    public boolean isFor(LazyChestBlockEntity chest) {
        return container == chest;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        container.stopOpen(player);
    }

    /**
     * The client's copy of the visible slots. Vanilla's {@link SimpleContainer} trims every stack it's given to 64
     * (or 99), which would cut a 1,024-item slot from the server's sync down to 64, so this one keeps the count.
     */
    private static final class DisplayContainer extends SimpleContainer {

        DisplayContainer(int size) {
            super(size);
        }

        @Override
        public int getMaxStackSize(ItemStack stack) {
            return Integer.MAX_VALUE;
        }

        @Override
        public int getMaxStackSize() {
            return Integer.MAX_VALUE;
        }
    }

    /**
     * Shows the chest's front icon. Clicks never move items ({@link #clicked}); on the server it reads the
     * chest, on the client it holds what vanilla's menu sync sent.
     */
    private final class IconSlot extends Slot {

        IconSlot() {
            super(new SimpleContainer(1), 0, ICON_X, ICON_Y);
        }

        @Override
        public ItemStack getItem() {
            return chest != null ? chest.displayIcon() : super.getItem();
        }

        @Override
        public void set(ItemStack stack) {
            if (chest == null) {
                super.set(stack);
            }
        }

        @Override
        public ItemStack remove(int amount) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }
    }

    /**
     * A viewport slot showing one visible slot, which follows the scroll position. On the server it reads and
     * writes the chest's slot group; on the client it holds whatever the server synced.
     */
    private final class ViewSlot extends Slot {

        private final int viewIndex;

        ViewSlot(int viewIndex, int x, int y) {
            super(LazyChestMenu.this.container, viewIndex, x, y);
            this.viewIndex = viewIndex;
        }

        private int backingIndex() {
            return scrollRow * COLUMNS + viewIndex;
        }

        /** The visible slot this shows. */
        int group() {
            return backingIndex();
        }

        @Override
        public int getContainerSlot() {
            return backingIndex();
        }

        @Override
        public boolean isActive() {
            return backingIndex() < visibleSlots();
        }

        // get/set/remove only bounds-check: on the client, contents can arrive before the synced slot count,
        // and dropping them would leave the viewport blank.
        private boolean inBounds() {
            return backingIndex() < container.getContainerSize();
        }

        @Override
        public ItemStack getItem() {
            if (chest != null) {
                return isActive() ? chest.groupDisplay(group()) : ItemStack.EMPTY;
            }
            return inBounds() ? container.getItem(backingIndex()) : ItemStack.EMPTY;
        }

        @Override
        public void set(ItemStack stack) {
            if (chest != null) {
                if (isActive()) {
                    chest.setGroup(group(), stack);
                }
            } else if (inBounds()) {
                container.setItem(backingIndex(), stack);
                setChanged();
            }
        }

        @Override
        public ItemStack remove(int amount) {
            if (chest != null) {
                ItemStack shown = getItem();
                return shown.isEmpty() ? ItemStack.EMPTY : chest.removeFromGroup(group(), Math.min(amount, shown.getMaxStackSize()));
            }
            return inBounds() ? container.removeItem(backingIndex(), amount) : ItemStack.EMPTY;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            if (!isActive()) {
                return false;
            }
            return chest == null || chest.groupRoom(group(), stack) > 0;
        }

        @Override
        public int getMaxStackSize(ItemStack stack) {
            int perSlot = LazyChestBlockEntity.isCounted(stack) ? LazyChestBlockEntity.countedStack() : stack.getMaxStackSize();
            return multiplier() * perSlot;
        }

        @Override
        public boolean mayPickup(Player player) {
            return isActive();
        }
    }
}
