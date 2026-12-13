package com.lazystorage.storage;

import com.lazystorage.network.NetworkContentsPayload;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenCustomHashMap;
import com.lazystorage.network.NetworkGroupsPayload;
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
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundPlaceGhostRecipePacket;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.inventory.RecipeBookType;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The controller terminal (SPEC.md 4). Holds only the player's inventory as real slots; the network's merged
 * item grid is virtual:
 * <ul>
 *     <li>the server sends the merged contents with {@link NetworkContentsPayload} (on open, then whenever they
 *     change: at once after this terminal's own actions, within {@link #QUICK_REFRESH_TICKS} ticks after a linked
 *     Lazy Chest changes, otherwise checked every {@link #REFRESH_TICKS} ticks)</li>
 *     <li>the client sends grid clicks as {@link com.lazystorage.network.ControllerActionPayload}, handled in
 *     {@link #handleAction}</li>
 * </ul>
 * The cursor and inventory changes the actions make are synced back by vanilla menu syncing.
 * <p>
 * The crafting grid (SPEC.md 4.5) is made of real slots, laid out like vanilla's crafting table menu (result
 * slot 0, grid 1-9, then the inventory) so the vanilla recipe book and recipe viewers can fill it. It isn't
 * saved: closing the terminal puts its contents back into the network.
 */
public class ControllerMenu extends RecipeBookMenu<CraftingInput, CraftingRecipe> {

    public static final int GRID_COLUMNS = 9;
    /** Rows the menu lays its inventory slots out for; the screen shows more when the window is tall (decision 81). */
    public static final int GRID_ROWS = 6;
    /** First player inventory slot (after the crafting result and grid); 27 inventory then 9 hotbar slots follow. */
    public static final int INVENTORY_START = 10;
    public static final int REFRESH_TICKS = 10;
    /** Soonest refresh after a linked Lazy Chest reports a change (so a hopper doesn't force a rebuild every tick). */
    public static final int QUICK_REFRESH_TICKS = 2;
    /** Client actions a terminal accepts per tick; heavy ones (sorts, deposits, reorders) cost {@link #HEAVY_COST}. */
    public static final int ACTIONS_PER_TICK = 8;
    public static final int HEAVY_COST = 4;

    // Grid actions (SPEC.md 4.2 / 4.3), chest-like since decision 95
    public static final int TAKE_TO_CURSOR = 0;      // left-click, empty cursor: up to a full stack onto the cursor
    public static final int TAKE_HALF = 1;           // right-click, empty cursor: half a stack onto the cursor
    public static final int TAKE_STACK = 2;          // shift-click: one full stack into the inventory
    public static final int TAKE_ALL = 3;            // ctrl + shift-click: as many as fit into the inventory
    public static final int INSERT_CARRIED = 4;      // left-click holding a different item / empty cell: store it all
    public static final int INSERT_ONE_CARRIED = 5;  // right-click holding an item: store one
    public static final int DEPOSIT_INVENTORY = 6;   // "Deposit" button: store the main inventory (not the hotbar)
    public static final int SHOW_MEMBERS = 7;        // Chest Manager tab opened: start sending the member list
    public static final int HIDE_MEMBERS = 8;        // back to the item grid: stop sending it
    public static final int SORT_ALL = 9;            // "Sort All" button (SPEC.md 6.3)
    public static final int CLEAR_GRID = 10;         // crafting grid "Clear" button: everything back into the network
    public static final int SHOW_CATEGORIES = 11;    // By Category tab opened: start sending its sections
    public static final int SHOW_CHESTS = 12;        // By Chest tab opened: start sending its sections
    public static final int DEPOSIT_STORED = 13;     // "Deposit" with "Only stored" on: only item types already stored
    public static final int SHOW_SMELTERS = 14;      // Smelters tab opened: the member list, with furnace status (decision 86)
    public static final int TAKE_ONE = 15;           // ctrl-click: one item into the inventory

    // Slot layout (same as vanilla's crafting table)
    public static final int RESULT_SLOT = 0;
    public static final int CRAFT_SLOT_START = 1;
    public static final int CRAFT_SLOT_END = 10;
    public static final int INV_SLOT_START = 10;
    public static final int INV_SLOT_END = 46;

    // Crafting panel, right of the terminal (GUI coordinates)
    public static final int PANEL_LEFT = 190;
    public static final int PANEL_WIDTH = 72;
    public static final int CRAFT_GRID_X = PANEL_LEFT + 9;
    public static final int CRAFT_GRID_Y = 18;
    public static final int RESULT_X = PANEL_LEFT + 28;
    public static final int RESULT_Y = 97;

    private static final int PLAYER_INVENTORY_SLOTS = 36;

    @Nullable
    private final StorageControllerBlockEntity controller;
    private final ContainerLevelAccess access;
    private final Player player;
    private int ticks;
    /** Rate limit for client actions (decision 65): game tick of the current budget, and what's been spent. */
    private long budgetTick = Long.MIN_VALUE;
    private int budgetSpent;
    @Nullable
    private List<NetworkEntry> lastSent;
    private boolean membersWanted;
    /** The Smelters tab is open: members carry their furnace status. */
    private boolean smelterStatusWanted;
    /** Which sections the open tab needs: 0 none, {@link #SHOW_CATEGORIES} or {@link #SHOW_CHESTS}. */
    private int groupsWanted;
    @Nullable
    private List<NetworkGroup> lastGroupsSent;
    /** Item type → position in {@link #lastSent}, for the sections ({@link NetworkGroupsPayload}). */
    @Nullable
    private Map<ItemStack, Integer> lastSentIndex;
    /** Client: contents parts received so far (see {@link NetworkContentsPayload}). */
    private List<NetworkEntry> incomingContents = new ArrayList<>();
    @Nullable
    private List<MemberInfo> lastMembersSent;

    // Client-side view of the network
    private List<NetworkEntry> clientContents = List.of();
    private int clientChestCount;
    private List<MemberInfo> clientMembers = List.of();
    private List<NetworkGroup> clientGroups = List.of();
    /** Sort All progress, synced by vanilla data slots: 0-100, or -1 when not sorting. */
    private final DataSlot sortProgress;

    private final CraftingContainer craftSlots = new TransientCraftingContainer(this, 3, 3);
    private final ResultContainer resultSlots = new ResultContainer();
    private boolean placingRecipe;
    /** The grid as it was when a shift-click on the result started; null otherwise. */
    @Nullable
    private ItemStack[] shiftCraftStart;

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

        addSlot(new TerminalResultSlot(RESULT_X, RESULT_Y));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                addSlot(new Slot(craftSlots, col + row * 3, CRAFT_GRID_X + col * 18, CRAFT_GRID_Y + row * 18));
            }
        }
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

    public List<NetworkGroup> clientGroups() {
        return clientGroups;
    }

    public void setClientGroups(List<NetworkGroup> groups) {
        this.clientGroups = groups;
    }

    public void setClientMembers(List<MemberInfo> members) {
        this.clientMembers = members;
    }

    /** Client: one part of the contents; the view updates once the last part is in. */
    public void receiveContentsPart(NetworkContentsPayload part) {
        if (part.first()) {
            incomingContents = new ArrayList<>(part.entries().size());
        }
        incomingContents.addAll(part.entries());
        if (part.last()) {
            setClientContents(List.copyOf(incomingContents), part.chestCount());
            incomingContents = new ArrayList<>();
        }
    }

    public void setClientContents(List<NetworkEntry> contents, int chestCount) {
        this.clientContents = contents;
        this.clientChestCount = chestCount;
    }

    // ---- server sync ------------------------------------------------------------------------------------------

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (controller != null && player instanceof ServerPlayer serverPlayer) {
            boolean regular = ticks++ % REFRESH_TICKS == 0;
            // A linked chest changing only speeds up the item contents. The Chest Manager / Smelters list and the
            // sections rebuild the network, so they stay on the regular refresh (hoppers and Smelters change chests
            // all the time).
            if (regular || controller.contentsPending()) {
                sendContentsIfChanged(serverPlayer);
            }
            if (regular && membersWanted) {
                sendMembersIfChanged(serverPlayer);
            }
            if (regular && groupsWanted != 0) {
                sendGroupsIfChanged(serverPlayer);
            }
        }
    }

    private void sendMembersIfChanged(ServerPlayer serverPlayer) {
        controller.network(); // prunes links to storages that are gone
        controller.normalizePriorities(); // one priority each, in the order shown (decision 80)
        List<MemberInfo> members = new ArrayList<>();
        for (BlockPos pos : controller.linkedPositions()) {
            members.add(MemberInfo.of(controller.getLevel(), pos, smelterStatusWanted));
        }
        if (lastMembersSent == null || !MemberInfo.same(members, lastMembersSent)) {
            lastMembersSent = members;
            Services.PLATFORM.sendToPlayer(serverPlayer, new NetworkMembersPayload(containerId, members));
        }
    }

    /** Sends the sections as positions in the contents last sent (always sent before this, on the same tick). */
    private void sendGroupsIfChanged(ServerPlayer serverPlayer) {
        List<NetworkGroup> groups = groups();
        if (lastSentIndex != null && (lastGroupsSent == null || !NetworkGroup.same(groups, lastGroupsSent))) {
            lastGroupsSent = groups;
            List<NetworkGroupsPayload.Section> sections = new ArrayList<>(groups.size());
            for (NetworkGroup group : groups) {
                sections.add(NetworkGroupsPayload.Section.of(group, lastSentIndex));
            }
            Services.PLATFORM.sendToPlayer(serverPlayer, new NetworkGroupsPayload(containerId, sections));
        }
    }

    /** Something changed through this terminal: show it on the next refresh, without waiting for the cache. */
    private void markDirty() {
        ticks = 0; // send on the next tick
        lastSent = null;
        lastGroupsSent = null;
        if (controller != null) {
            controller.invalidateContents();
        }
    }

    /** The sections of the open By Category / By Chest tab (server only; empty when neither is open). */
    public List<NetworkGroup> groups() {
        if (controller == null || controller.getLevel() == null) {
            return List.of();
        }
        return switch (groupsWanted) {
            case SHOW_CATEGORIES -> TerminalGroups.byCategory(controller.cachedContents());
            case SHOW_CHESTS -> TerminalGroups.byChest(controller.getLevel(), controller.network());
            default -> List.of();
        };
    }

    /** Budget cost of a terminal action sent by a client: heavy ones (deposits, Sort All) cost more. */
    public static int actionCost(int action) {
        return action == DEPOSIT_INVENTORY || action == DEPOSIT_STORED || action == SORT_ALL ? HEAVY_COST : 1;
    }

    /**
     * Spends from this tick's budget for client packets; false when it's used up (decision 65). Each action rescans
     * the network, so a modified client sending hundreds a second could otherwise stall the server. Real clicking
     * never gets near it. Called by the payload handlers, not by the actions themselves (GameTests call those).
     */
    public boolean spendClientBudget(int cost) {
        if (controller == null || controller.getLevel() == null) {
            return true;
        }
        long now = controller.getLevel().getGameTime();
        if (now != budgetTick) {
            budgetTick = now;
            budgetSpent = 0;
        }
        if (budgetSpent + cost > ACTIONS_PER_TICK) {
            return false;
        }
        budgetSpent += cost;
        return true;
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

    /** Smelters tab power button: Manual (off) ↔ Filtered, or General when it has no filters. */
    public void toggleSmelter(BlockPos pos) {
        if (controller == null || controller.getLevel() == null || !controller.isLinked(pos) || !controller.getLevel().isLoaded(pos)) {
            return;
        }
        if (controller.getLevel().getBlockEntity(pos) instanceof StorageConnectorBlockEntity connector
                && controller.getBlockPos().equals(connector.controllerPos()) && connector.isSmelter()) {
            com.lazystorage.routing.StorageRules rules = connector.rules();
            com.lazystorage.routing.StorageRole on = rules.filters().isEmpty()
                    ? com.lazystorage.routing.StorageRole.GENERAL : com.lazystorage.routing.StorageRole.FILTERED;
            connector.setRules(rules.withRole(rules.role() == com.lazystorage.routing.StorageRole.MANUAL ? on
                    : com.lazystorage.routing.StorageRole.MANUAL));
            lastMembersSent = null; // show it straight away
            ticks = 0;
        }
    }

    /**
     * Chest Manager drag (decision 62): {@code order} is the new order, top first, of storages that share a role.
     * Their priorities are renumbered to match: the top one gets the highest. Ignored unless every position is a
     * loaded storage linked to this controller, and all have the same role.
     */
    public void reorderMembers(List<BlockPos> order) {
        if (controller == null || controller.getLevel() == null || order.size() < 2) {
            return;
        }
        List<NetworkMember> members = new ArrayList<>();
        for (BlockPos pos : order) {
            if (!controller.isLinked(pos) || !controller.getLevel().isLoaded(pos)
                    || !(controller.getLevel().getBlockEntity(pos) instanceof NetworkMember member)
                    || !controller.getBlockPos().equals(member.controllerPos())
                    || members.contains(member)
                    || (!members.isEmpty() && members.get(0).rules().role() != member.rules().role())) {
                return;
            }
            members.add(member);
        }
        for (int i = 0; i < members.size(); i++) {
            NetworkMember member = members.get(i);
            int priority = members.size() - 1 - i;
            if (member.rules().priority() != priority) {
                member.setRules(member.rules().withPriority(priority));
            }
        }
        controller.normalizePriorities();
        lastMembersSent = null; // show the new order straight away
        ticks = 0;
    }

    /** Chest Manager "Sort": the chest's own local sort (SPEC.md 6.2). Its contents stay in that chest. */
    public void sortMember(ServerPlayer player, BlockPos pos) {
        if (controller == null || controller.getLevel() == null || !controller.isLinked(pos) || !controller.getLevel().isLoaded(pos)) {
            return;
        }
        if (controller.getLevel().getBlockEntity(pos) instanceof com.lazystorage.chest.LazyChestBlockEntity chest
                && controller.getBlockPos().equals(chest.controllerPos())) {
            boolean changed = chest.sortByPlayer();
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(changed
                    ? "lazystorage.message.sorted_chest" : "lazystorage.message.already_sorted", chest.displayLabel()), true);
        }
    }

    private void sendContentsIfChanged(ServerPlayer serverPlayer) {
        List<NetworkEntry> contents = controller.cachedContents();
        if (lastSent == null || !NetworkEntry.sameContents(contents, lastSent)) {
            lastSent = contents;
            lastSentIndex = new Object2ObjectOpenCustomHashMap<>(contents.size(), NetworkEntry.ITEM_TYPE);
            for (int i = 0; i < contents.size(); i++) {
                lastSentIndex.put(contents.get(i).prototype(), i);
            }
            lastGroupsSent = null; // sections refer to positions in the contents, so they follow
            for (NetworkContentsPayload part : NetworkContentsPayload.parts(containerId, controller.cachedStorageCount(),
                    contents, serverPlayer.registryAccess())) {
                Services.PLATFORM.sendToPlayer(serverPlayer, part);
            }
        }
    }

    // ---- actions (server) -------------------------------------------------------------------------------------

    /** Runs a grid action for this menu's player. {@code prototype} is the clicked item type (may be empty). */
    public void handleAction(int action, ItemStack prototype) {
        handleAction(action, prototype, null);
    }

    /**
     * Runs a grid action. With a {@code source} (a click in the By Chest view), taking uses only that storage, and
     * storing puts the items straight into it, whatever its filters (like putting them in by hand; decision 58).
     */
    public void handleAction(int action, ItemStack prototype, @Nullable BlockPos source) {
        if (controller == null) {
            return;
        }
        StorageNetwork network = controller.network();
        NetworkStorage target = null;
        if (source != null) {
            target = network.find(source);
            if (target == null) {
                return; // gone since the click
            }
            network = StorageNetwork.of(target);
        }
        ItemStack carried = getCarried();
        switch (action) {
            case TAKE_TO_CURSOR -> {
                if (carried.isEmpty()) {
                    takeToCursor(network, prototype, prototype.getMaxStackSize());
                }
            }
            case TAKE_ONE -> takeToInventory(network, prototype, 1);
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
                    ItemStack remainder = target != null ? target.insert(carried.copy()) : network.insert(carried.copy());
                    setCarried(remainder);
                    warnIfFull(remainder);
                }
            }
            case INSERT_ONE_CARRIED -> {
                if (!carried.isEmpty()) {
                    ItemStack one = carried.copyWithCount(1);
                    if ((target != null ? target.insert(one) : network.insert(one)).isEmpty()) {
                        carried.shrink(1);
                        setCarried(carried);
                    } else {
                        warnIfFull(carried);
                    }
                }
            }
            case DEPOSIT_INVENTORY -> depositMainInventory(network, false);
            case DEPOSIT_STORED -> depositMainInventory(network, true);
            case SHOW_MEMBERS, SHOW_SMELTERS -> {
                membersWanted = true;
                smelterStatusWanted = action == SHOW_SMELTERS;
                groupsWanted = 0;
                lastMembersSent = null;
                ticks = 0; // send on the next tick
                return;
            }
            case HIDE_MEMBERS -> {
                membersWanted = false;
                groupsWanted = 0;
                return;
            }
            case SHOW_CATEGORIES, SHOW_CHESTS -> {
                membersWanted = false;
                groupsWanted = action;
                lastGroupsSent = null;
                ticks = 0;
                return;
            }
            case CLEAR_GRID -> {
                if (!TerminalCrafting.returnGrid(craftSlots, network, player.getInventory())) {
                    player.displayClientMessage(Component.translatable("lazystorage.message.grid_full").withStyle(ChatFormatting.RED), true);
                }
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
        markDirty(); // fresh contents (and sections) on the next refresh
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
                putBack(network, taken); // couldn't fit after all
                return;
            }
        }
    }

    /**
     * Returns items that were just taken: straight back into the storages they came from (routing could refuse, e.g.
     * a Manual chest in the By Chest view), and onto the ground if even that fails. Never deletes them.
     */
    private void putBack(StorageNetwork network, ItemStack stack) {
        ItemStack rest = stack;
        for (NetworkStorage storage : network.storages()) {
            if (rest.isEmpty()) {
                return;
            }
            rest = storage.insert(rest);
        }
        if (!rest.isEmpty()) {
            player.drop(rest, false);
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

    /**
     * Stores everything in the main inventory rows; the hotbar is left alone. With {@code onlyStored}, only item types
     * (item and components) the network already holds are stored.
     */
    private void depositMainInventory(StorageNetwork network, boolean onlyStored) {
        Inventory inventory = player.getInventory();
        boolean full = false;
        for (int i = 9; i < PLAYER_INVENTORY_SLOTS; i++) {
            ItemStack stack = inventory.items.get(i);
            if (!stack.isEmpty() && (!onlyStored || network.count(stack) > 0)) {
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

    // ---- crafting (SPEC.md 4.5) ---------------------------------------------------------------------------------

    public CraftingContainer craftSlots() {
        return craftSlots;
    }

    @Override
    public void slotsChanged(Container container) {
        if (container == craftSlots && !placingRecipe) {
            updateResult(null);
        }
    }

    /** Works out the result slot, like vanilla's crafting table. */
    private void updateResult(@Nullable RecipeHolder<CraftingRecipe> hint) {
        Level level = player.level();
        if (level.isClientSide() || level.getServer() == null) {
            return;
        }
        CraftingInput input = craftSlots.asCraftInput();
        ItemStack result = ItemStack.EMPTY;
        Optional<RecipeHolder<CraftingRecipe>> recipe = level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level, hint);
        if (recipe.isPresent() && (!(player instanceof ServerPlayer serverPlayer) || resultSlots.setRecipeUsed(level, serverPlayer, recipe.get()))) {
            ItemStack assembled = recipe.get().value().assemble(input, level.registryAccess());
            if (assembled.isItemEnabled(level.enabledFeatures())) {
                result = assembled;
            }
        }
        resultSlots.setItem(0, result);
        if (player instanceof ServerPlayer serverPlayer) {
            setRemoteSlot(RESULT_SLOT, result);
            serverPlayer.connection.send(new ClientboundContainerSetSlotPacket(containerId, incrementStateId(), RESULT_SLOT, result));
        }
    }

    /**
     * Recipe book click (and JEI/EMI/REI "+", which send the same packet): fill the grid from the network and the
     * inventory. Shows the recipe as a ghost when nothing can be placed, like vanilla.
     */
    @Override
    public void handlePlacement(boolean placeAll, RecipeHolder<?> recipe, ServerPlayer player) {
        if (!(recipe.value() instanceof CraftingRecipe)) {
            return;
        }
        @SuppressWarnings("unchecked")
        RecipeHolder<CraftingRecipe> crafting = (RecipeHolder<CraftingRecipe>) recipe;
        if (!fillRecipe(crafting, placeAll)) {
            player.connection.send(new ClientboundPlaceGhostRecipePacket(containerId, recipe));
        }
    }

    /** Fills the grid with {@code recipe} (see {@link TerminalCrafting#fill}). Returns false if nothing was placed. */
    public boolean fillRecipe(RecipeHolder<CraftingRecipe> recipe, boolean max) {
        if (controller == null) {
            return false;
        }
        placingRecipe = true;
        boolean placed;
        try {
            placed = TerminalCrafting.fill(craftSlots, controller.network(), player.getInventory(), recipe, max);
        } finally {
            placingRecipe = false;
        }
        updateResult(recipe);
        markDirty();
        return placed;
    }

    /** The recipe book counts what the network holds as well as the inventory and the grid. */
    @Override
    public void fillCraftSlotsStackedContents(StackedContents contents) {
        craftSlots.fillStackedContents(contents);
        List<NetworkEntry> network = controller != null ? controller.network().contents() : clientContents;
        for (NetworkEntry entry : network) {
            ItemStack stack = entry.prototype();
            if (!stack.isDamaged() && !stack.isEnchanted() && !stack.has(DataComponents.CUSTOM_NAME)) {
                int amount = (int) Math.min(entry.count(), 100_000);
                contents.accountStack(stack.copyWithCount(amount), amount);
            }
        }
    }

    @Override
    public void clearCraftingContent() {
        craftSlots.clearContent();
        resultSlots.clearContent();
    }

    @Override
    public boolean recipeMatches(RecipeHolder<CraftingRecipe> recipe) {
        return recipe.value().matches(craftSlots.asCraftInput(), player.level());
    }

    @Override
    public int getResultSlotIndex() {
        return RESULT_SLOT;
    }

    @Override
    public int getGridWidth() {
        return craftSlots.getWidth();
    }

    @Override
    public int getGridHeight() {
        return craftSlots.getHeight();
    }

    @Override
    public int getSize() {
        return CRAFT_SLOT_END;
    }

    @Override
    public RecipeBookType getRecipeBookType() {
        return RecipeBookType.CRAFTING;
    }

    @Override
    public boolean shouldMoveToInventory(int slotIndex) {
        return slotIndex != RESULT_SLOT;
    }

    /**
     * The crafting result. After a click, a grid slot that ran out is refilled with one more of the same item from
     * the network, so you can keep crafting, and leftovers such as empty buckets go into the network. During a
     * shift-click nothing is refilled until it's done (see {@link #clicked}).
     */
    private class TerminalResultSlot extends ResultSlot {

        TerminalResultSlot(int x, int y) {
            super(ControllerMenu.this.player, craftSlots, resultSlots, 0, x, y);
        }

        @Override
        public void onTake(Player taker, ItemStack stack) {
            ItemStack[] before = new ItemStack[craftSlots.getContainerSize()];
            for (int i = 0; i < before.length; i++) {
                before[i] = craftSlots.getItem(i).copy();
            }
            super.onTake(taker, stack);
            if (controller == null) {
                return;
            }
            StorageNetwork network = controller.network();
            for (int i = 0; i < before.length; i++) {
                if (before[i].isEmpty()) {
                    continue;
                }
                ItemStack now = craftSlots.getItem(i);
                if (!now.isEmpty() && !ItemStack.isSameItemSameComponents(now, before[i])) {
                    now = network.insert(now.copy()); // a leftover took the ingredient's place
                    craftSlots.setItem(i, now);
                }
                if (now.isEmpty() && shiftCraftStart == null) {
                    ItemStack refill = network.extract(before[i], 1);
                    if (!refill.isEmpty()) {
                        craftSlots.setItem(i, refill);
                    }
                }
            }
            markDirty();
        }
    }

    // ---- vanilla menu plumbing ----------------------------------------------------------------------------------

    /**
     * Shift-click: in the inventory, stores the stack in the network. On a grid slot, puts it back into the network
     * (or the inventory). On the result, crafts as many as possible (see {@link #quickCraft}).
     */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        if (index == RESULT_SLOT) {
            return quickCraft(player, slot);
        }
        if (controller == null) {
            return ItemStack.EMPTY;
        }
        ItemStack remainder = controller.network().insert(slot.getItem().copy());
        if (index < CRAFT_SLOT_END && !remainder.isEmpty()) {
            moveItemStackTo(remainder, INV_SLOT_START, INV_SLOT_END, false);
        }
        slot.setByPlayer(remainder);
        warnIfFull(remainder);
        markDirty();
        return ItemStack.EMPTY;
    }

    /**
     * One craft into the inventory, or into the network when the inventory is full. Vanilla calls this again for
     * as long as it returns the same item, so a shift-click crafts everything the grid holds (the grid isn't
     * refilled until the click is over).
     */
    private ItemStack quickCraft(Player player, Slot slot) {
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        access.execute((level, pos) -> stack.getItem().onCraftedBy(stack, level, player));
        moveItemStackTo(stack, INV_SLOT_START, INV_SLOT_END, true);
        if (!stack.isEmpty() && controller != null) {
            stack.setCount(controller.network().insert(stack.copy()).getCount());
            markDirty();
        }
        if (stack.getCount() == copy.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onQuickCraft(stack, copy);
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, stack);
        if (!stack.isEmpty()) {
            player.drop(stack, false);
        }
        return copy;
    }

    /**
     * A shift-click on the result crafts only what's in the grid. Afterwards the grid is topped back up from the
     * network to what it held before, so the next shift-click makes another batch.
     */
    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId != RESULT_SLOT || clickType != ClickType.QUICK_MOVE || controller == null) {
            super.clicked(slotId, button, clickType, player);
            return;
        }
        ItemStack[] start = new ItemStack[craftSlots.getContainerSize()];
        for (int i = 0; i < start.length; i++) {
            start[i] = craftSlots.getItem(i).copy();
        }
        shiftCraftStart = start;
        try {
            super.clicked(slotId, button, clickType, player);
        } finally {
            shiftCraftStart = null;
        }
        StorageNetwork network = controller.network();
        for (int i = 0; i < start.length; i++) {
            ItemStack now = craftSlots.getItem(i);
            if (start[i].isEmpty() || (!now.isEmpty() && !ItemStack.isSameItemSameComponents(now, start[i]))) {
                continue;
            }
            int wanted = start[i].getCount() - now.getCount();
            if (wanted > 0) {
                ItemStack refill = network.extract(start[i], wanted);
                if (!refill.isEmpty()) {
                    craftSlots.setItem(i, start[i].copyWithCount(now.getCount() + refill.getCount()));
                }
            }
        }
        markDirty();
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.container != resultSlots && super.canTakeItemForPickAll(stack, slot);
    }

    /** The grid isn't saved: its contents go back into the network, or to the player if the network is full. */
    @Override
    public void removed(Player player) {
        super.removed(player);
        if (controller != null) {
            placingRecipe = true; // no result updates for a closed menu
            for (int i = 0; i < craftSlots.getContainerSize(); i++) {
                ItemStack stack = craftSlots.getItem(i);
                if (!stack.isEmpty()) {
                    craftSlots.setItem(i, controller.network().insert(stack.copy()));
                }
            }
            clearContainer(player, craftSlots);
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModRegistry.STORAGE_CONTROLLER);
    }
}
