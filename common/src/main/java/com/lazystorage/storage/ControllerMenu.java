package com.lazystorage.storage;

import com.lazystorage.network.NetworkContentsPayload;
import com.lazystorage.network.NetworkMembersPayload;
import com.lazystorage.routing.StorageRulesMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleMenuProvider;
import com.lazystorage.platform.Services;
import com.lazystorage.registry.ModRegistry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The controller terminal (SPEC.md 4). Holds only the player's inventory as real slots; the network's merged
 * item grid is virtual:
 * <ul>
 *     <li>the server sends the merged contents with {@link NetworkContentsPayload} (on open, then whenever they
 *     change, checked every {@link #REFRESH_TICKS} ticks)</li>
 *     <li>the client sends grid clicks as {@link com.lazystorage.network.ControllerActionPayload}, handled in
 *     {@link #handleAction}</li>
 * </ul>
 * The cursor and inventory changes the actions make are synced back by vanilla menu syncing.
 */
public class ControllerMenu extends AbstractContainerMenu {

    public static final int GRID_COLUMNS = 9;
    public static final int GRID_ROWS = 6;
    public static final int REFRESH_TICKS = 10;

    // Grid actions (SPEC.md 4.2 / 4.3)
    public static final int TAKE_ONE = 0;            // left-click: 1 onto the cursor
    public static final int TAKE_HALF = 1;           // right-click, empty cursor: half a stack onto the cursor
    public static final int TAKE_STACK = 2;          // shift-click: one full stack into the inventory
    public static final int TAKE_ALL = 3;            // ctrl-click: as many as fit into the inventory
    public static final int INSERT_CARRIED = 4;      // left-click holding a different item / empty cell: store it all
    public static final int INSERT_ONE_CARRIED = 5;  // right-click holding an item: store one
    public static final int DEPOSIT_INVENTORY = 6;   // "Deposit" button: store the main inventory (not the hotbar)
    public static final int SHOW_MEMBERS = 7;        // Chest Manager tab opened: start sending the member list
    public static final int HIDE_MEMBERS = 8;        // back to the item grid: stop sending it
    public static final int SORT_ALL = 9;            // "Sort All" button (SPEC.md 6.3)

    private static final int PLAYER_INVENTORY_SLOTS = 36;

    @Nullable
    private final StorageControllerBlockEntity controller;
    private final ContainerLevelAccess access;
    private final Player player;
    private int ticks;
    @Nullable
    private List<NetworkEntry> lastSent;
    private boolean membersWanted;
    @Nullable
    private List<MemberInfo> lastMembersSent;

    // Client-side view of the network
    private List<NetworkEntry> clientContents = List.of();
    private int clientChestCount;
    private List<MemberInfo> clientMembers = List.of();
    /** Sort All progress, synced by vanilla data slots: 0-100, or -1 when not sorting. */
    private final DataSlot sortProgress;

    /** Client constructor. */
    public ControllerMenu(int containerId, Inventory inventory, int openData) {
        this(containerId, inventory, null);
    }

    /** Opens the terminal of {@code controller} for a player. */
    public static void open(ServerPlayer player, StorageControllerBlockEntity controller) {
        Services.PLATFORM.openMenu(player, new SimpleMenuProvider(
                (id, inventory, p) -> new ControllerMenu(id, inventory, controller), controller.getBlockState().getBlock().getName()), 0);
    }

    /** Server constructor. */
    public ControllerMenu(int containerId, Inventory inventory, @Nullable StorageControllerBlockEntity controller) {
        super(ModRegistry.CONTROLLER_MENU, containerId);
        this.controller = controller;
        this.player = inventory.player;
        this.access = controller == null || controller.getLevel() == null ? ContainerLevelAccess.NULL
                : ContainerLevelAccess.create(controller.getLevel(), controller.getBlockPos());

        int inventoryTop = 18 + GRID_ROWS * 18 + 13;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, inventoryTop + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, inventoryTop + 58));
        }
        sortProgress = addDataSlot(new DataSlot() {
            private int value = -1;

            @Override
            public int get() {
                return controller != null ? controller.sortProgress() : value;
            }

            @Override
            public void set(int value) {
                this.value = value;
            }
        });
    }

    /** Sort All progress 0-100, or -1 when not sorting. */
    public int sortProgress() {
        return sortProgress.get();
    }

    // ---- client view ------------------------------------------------------------------------------------------

    public List<NetworkEntry> clientContents() {
        return clientContents;
    }

    public int clientChestCount() {
        return clientChestCount;
    }

    public List<MemberInfo> clientMembers() {
        return clientMembers;
    }

    public void setClientMembers(List<MemberInfo> members) {
        this.clientMembers = members;
    }

    public void setClientContents(List<NetworkEntry> contents, int chestCount) {
        this.clientContents = contents;
        this.clientChestCount = chestCount;
    }

    // ---- server sync ------------------------------------------------------------------------------------------

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (controller != null && player instanceof ServerPlayer serverPlayer && ticks++ % REFRESH_TICKS == 0) {
            sendContentsIfChanged(serverPlayer);
            if (membersWanted) {
                sendMembersIfChanged(serverPlayer);
            }
        }
    }

    private void sendMembersIfChanged(ServerPlayer serverPlayer) {
        controller.network(); // prunes links to storages that are gone
        List<MemberInfo> members = new ArrayList<>();
        for (BlockPos pos : controller.linkedPositions()) {
            members.add(MemberInfo.of(controller.getLevel(), pos));
        }
        if (lastMembersSent == null || !MemberInfo.same(members, lastMembersSent)) {
            lastMembersSent = members;
            Services.PLATFORM.sendToPlayer(serverPlayer, new NetworkMembersPayload(containerId, members));
        }
    }

    /** Opens the rules editor for a storage linked to this controller (from the Chest Manager). */
    public void editMember(ServerPlayer player, BlockPos pos) {
        if (controller == null || controller.getLevel() == null || !controller.isLinked(pos) || !controller.getLevel().isLoaded(pos)) {
            return;
        }
        if (controller.getLevel().getBlockEntity(pos) instanceof NetworkMember member
                && controller.getBlockPos().equals(member.controllerPos())) {
            StorageRulesMenu.open(player, member, controller, StorageRulesMenu.ORIGIN_CONTROLLER);
        }
    }

    private void sendContentsIfChanged(ServerPlayer serverPlayer) {
        StorageNetwork network = controller.network();
        List<NetworkEntry> contents = network.contents();
        if (lastSent == null || !NetworkEntry.sameContents(contents, lastSent)) {
            lastSent = contents;
            Services.PLATFORM.sendToPlayer(serverPlayer,
                    new NetworkContentsPayload(containerId, network.storages().size(), contents));
        }
    }

    // ---- actions (server) -------------------------------------------------------------------------------------

    /** Runs a grid action for this menu's player. {@code prototype} is the clicked item type (may be empty). */
    public void handleAction(int action, ItemStack prototype) {
        if (controller == null) {
            return;
        }
        StorageNetwork network = controller.network();
        ItemStack carried = getCarried();
        switch (action) {
            case TAKE_ONE -> takeToCursor(network, prototype, 1);
            case TAKE_HALF -> {
                if (carried.isEmpty() && !prototype.isEmpty()) {
                    long available = Math.min(network.count(prototype), prototype.getMaxStackSize());
                    takeToCursor(network, prototype, (int) ((available + 1) / 2));
                }
            }
            case TAKE_STACK -> takeToInventory(network, prototype, prototype.getMaxStackSize());
            case TAKE_ALL -> takeToInventory(network, prototype, Integer.MAX_VALUE);
            case INSERT_CARRIED -> {
                if (!carried.isEmpty()) {
                    ItemStack remainder = network.insert(carried.copy());
                    setCarried(remainder);
                    warnIfFull(remainder);
                }
            }
            case INSERT_ONE_CARRIED -> {
                if (!carried.isEmpty()) {
                    if (network.insert(carried.copyWithCount(1)).isEmpty()) {
                        carried.shrink(1);
                        setCarried(carried);
                    } else {
                        warnIfFull(carried);
                    }
                }
            }
            case DEPOSIT_INVENTORY -> depositMainInventory(network);
            case SHOW_MEMBERS -> {
                membersWanted = true;
                lastMembersSent = null;
                ticks = 0; // send on the next tick
                return;
            }
            case HIDE_MEMBERS -> {
                membersWanted = false;
                return;
            }
            case SORT_ALL -> {
                if (player instanceof ServerPlayer serverPlayer && !controller.startSortAll(serverPlayer)) {
                    player.displayClientMessage(Component.translatable("lazystorage.message.sort_all.running"), true);
                }
                return;
            }
            default -> {
                return;
            }
        }
        lastSent = null; // force a fresh contents packet on the next tick
    }

    private void takeToCursor(StorageNetwork network, ItemStack prototype, int amount) {
        ItemStack carried = getCarried();
        if (prototype.isEmpty() || (!carried.isEmpty() && !ItemStack.isSameItemSameComponents(carried, prototype))) {
            return;
        }
        int room = prototype.getMaxStackSize() - carried.getCount();
        ItemStack taken = network.extract(prototype, Math.min(amount, room));
        if (taken.isEmpty()) {
            return;
        }
        if (carried.isEmpty()) {
            setCarried(taken);
        } else {
            carried.grow(taken.getCount());
            setCarried(carried);
        }
    }

    private void takeToInventory(StorageNetwork network, ItemStack prototype, int limit) {
        if (prototype.isEmpty()) {
            return;
        }
        Inventory inventory = player.getInventory();
        int remaining = Math.min(limit, roomFor(inventory, prototype));
        while (remaining > 0) {
            ItemStack taken = network.extract(prototype, remaining);
            if (taken.isEmpty()) {
                return;
            }
            remaining -= taken.getCount();
            inventory.add(taken);
            if (!taken.isEmpty()) {
                network.insert(taken); // couldn't fit after all: put it back
                return;
            }
        }
    }

    /** How many of this item the main inventory (incl. hotbar) can still take. */
    private static int roomFor(Inventory inventory, ItemStack prototype) {
        int room = 0;
        for (int i = 0; i < PLAYER_INVENTORY_SLOTS; i++) {
            ItemStack stack = inventory.items.get(i);
            if (stack.isEmpty()) {
                room += prototype.getMaxStackSize();
            } else if (ItemStack.isSameItemSameComponents(stack, prototype)) {
                room += Math.max(0, stack.getMaxStackSize() - stack.getCount());
            }
        }
        return room;
    }

    /** Stores everything in the main inventory rows; the hotbar is left alone. */
    private void depositMainInventory(StorageNetwork network) {
        Inventory inventory = player.getInventory();
        boolean full = false;
        for (int i = 9; i < PLAYER_INVENTORY_SLOTS; i++) {
            ItemStack stack = inventory.items.get(i);
            if (!stack.isEmpty()) {
                ItemStack remainder = network.insert(stack.copy());
                inventory.items.set(i, remainder);
                full |= !remainder.isEmpty();
            }
        }
        if (full) {
            player.displayClientMessage(Component.translatable("lazystorage.message.deposit_full").withStyle(ChatFormatting.RED), true);
        }
    }

    /** "No room for Cobblestone" on the action bar when an insert left something behind (SPEC.md 5.2 step 4). */
    private void warnIfFull(ItemStack remainder) {
        if (!remainder.isEmpty()) {
            player.displayClientMessage(Component.translatable("lazystorage.message.no_room", remainder.getHoverName())
                    .withStyle(ChatFormatting.RED), true);
        }
    }

    // ---- vanilla menu plumbing ----------------------------------------------------------------------------------

    /** Shift-click in the player inventory stores the stack in the network. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (controller != null && slot.hasItem()) {
            ItemStack remainder = controller.network().insert(slot.getItem().copy());
            slot.setByPlayer(remainder);
            warnIfFull(remainder);
            lastSent = null;
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModRegistry.STORAGE_CONTROLLER);
    }
}
