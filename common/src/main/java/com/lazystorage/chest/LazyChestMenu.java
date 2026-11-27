package com.lazystorage.chest;

import com.lazystorage.network.RenameChestPayload;
import com.lazystorage.registry.ModRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import com.lazystorage.routing.StorageRulesMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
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
 */
public class LazyChestMenu extends AbstractContainerMenu {

    public static final int COLUMNS = 9;
    public static final int MAX_VIEW_ROWS = 6;

    public static final int BUTTON_SORT = 0;
    public static final int BUTTON_CYCLE_SORT_RULE = 1;
    public static final int BUTTON_OPEN_RULES = 2;
    /** Button ids from this value upward set the scroll row: id = BUTTON_SCROLL_BASE + row. */
    public static final int BUTTON_SCROLL_BASE = 100;

    private static final int DATA_VISIBLE_SLOTS = 0;
    private static final int DATA_SORT_RULE = 1;
    private static final int DATA_COUNT = 2;

    private final Container container;
    private final ContainerData data;
    /** Server side only (null on the client). */
    @Nullable
    private final LazyChestBlockEntity chest;
    private final int viewRows;
    private int scrollRow;

    /** Client constructor. */
    public LazyChestMenu(int containerId, Inventory inventory, int viewRows) {
        this(containerId, inventory, new SimpleContainer(2 * ChestUpgrades.MAX_VISIBLE_SLOTS),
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
        if (id >= BUTTON_SCROLL_BASE) {
            setScrollRow(id - BUTTON_SCROLL_BASE);
            return true;
        }
        if (chest == null) {
            return false;
        }
        switch (id) {
            case BUTTON_SORT -> chest.sortContents();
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
        chest.rename(label);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < viewSlots()) {
            if (!moveItemStackTo(stack, viewSlots(), slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            // Insert into the whole chest, not just the rows in view.
            int before = stack.getCount();
            ItemStack remainder = ContainerInsert.insert(container, stack.copy(), visibleSlots());
            if (remainder.getCount() == before) {
                return ItemStack.EMPTY;
            }
            stack.setCount(remainder.getCount());
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return container.stillValid(player);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        container.stopOpen(player);
    }

    /** A viewport slot whose backing container index follows the scroll position. */
    private final class ViewSlot extends Slot {

        private final int viewIndex;

        ViewSlot(int viewIndex, int x, int y) {
            super(LazyChestMenu.this.container, viewIndex, x, y);
            this.viewIndex = viewIndex;
        }

        private int backingIndex() {
            return scrollRow * COLUMNS + viewIndex;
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
            return inBounds() ? container.getItem(backingIndex()) : ItemStack.EMPTY;
        }

        @Override
        public void set(ItemStack stack) {
            if (inBounds()) {
                container.setItem(backingIndex(), stack);
                setChanged();
            }
        }

        @Override
        public ItemStack remove(int amount) {
            return inBounds() ? container.removeItem(backingIndex(), amount) : ItemStack.EMPTY;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return isActive() && container.canPlaceItem(backingIndex(), stack);
        }

        @Override
        public boolean mayPickup(Player player) {
            return isActive();
        }
    }
}
