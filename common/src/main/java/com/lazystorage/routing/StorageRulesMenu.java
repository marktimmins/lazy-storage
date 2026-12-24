package com.lazystorage.routing;

import com.lazystorage.chest.FrontIconClicks;
import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.chest.LazyChestMenu;
import com.lazystorage.network.RulesStatePayload;
import com.lazystorage.platform.Services;
import com.lazystorage.registry.ModRegistry;
import com.lazystorage.storage.ControllerMenu;
import com.lazystorage.storage.NetworkMember;
import com.lazystorage.storage.StorageConnectorBlockEntity;
import com.lazystorage.storage.StorageControllerBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Edits one storage's routing rules and label (SPEC.md 5.1). Opened from a Lazy Chest's screen, by right-clicking a
 * Storage Connector, or from the controller's Chest Manager.
 * <p>
 * The only real slots are the player's inventory, so the cursor can carry items onto the (virtual) filter grid.
 * The server sends the rules with {@link RulesStatePayload} whenever they change. The client sends edits as
 * {@link com.lazystorage.network.RulesActionPayload}, handled in {@link #handleAction}.
 */
public class StorageRulesMenu extends AbstractContainerMenu {

    // Where the menu was opened from; the Back button returns there.
    public static final int ORIGIN_NONE = 0;
    public static final int ORIGIN_CHEST = 1;
    public static final int ORIGIN_CONTROLLER = 2;

    // Actions
    public static final int CYCLE_ROLE = 0;
    public static final int TOGGLE_BLACKLIST = 1;
    // 2 was ADD_PRIORITY: priorities now come from the Chest Manager's order (decision 80)
    public static final int TOGGLE_ONLY_EXISTING = 3;
    public static final int ADD_CARRIED = 4;         // the item on the cursor
    public static final int CYCLE_ENTRY = 5;         // index = filter
    public static final int REMOVE_ENTRY = 6;        // index = filter
    public static final int ADD_TEXT = 7;            // text = #tag, @mod, %category or item id
    public static final int RENAME = 8;              // text = new label, empty clears it
    public static final int BACK = 9;
    public static final int TOGGLE_LOCKED = 10;
    public static final int TOGGLE_AUTO_SORT = 11;
    public static final int TOGGLE_AUTO_NAME = 12;
    public static final int SET_ENTRY = 13;          // index = filter, text = one of its options
    public static final int TOGGLE_KEEP_FUEL = 14;   // smelters only (decision 84)
    public static final int TOGGLE_COLLECT_OUTPUT = 15;
    public static final int TOGGLE_FULL_BATCHES = 16; // smelters only (decision 88)
    public static final int ICON_CLICK = 18;          // chest tab only: index = 0 left / 1 right, with the cursor item
    public static final int ICON_PICK = 19;           // chest tab only: index = item registry id from the picker
    public static final int STOCK_STEP = 17;          // smelters only: index = +1 / -1, one step of the stock limit

    public static final int MAX_NAME_LENGTH = 50;
    /** Top of the player inventory, in GUI coordinates. */
    public static final int INVENTORY_TOP = 174;
    public static final int IMAGE_HEIGHT = INVENTORY_TOP + 82;

    private final int origin;
    @Nullable
    private final NetworkMember member;
    @Nullable
    private final StorageControllerBlockEntity controller;
    private final Player player;

    @Nullable
    private RulesStatePayload lastSent;
    @Nullable
    private StorageRules optionsRules;
    private List<List<String>> options = List.of();
    private RulesStatePayload clientState;

    /** Client constructor. */
    public StorageRulesMenu(int containerId, Inventory inventory, int origin) {
        this(containerId, inventory, null, null, origin);
    }

    /** Server constructor. */
    public StorageRulesMenu(int containerId, Inventory inventory, @Nullable NetworkMember member,
                            @Nullable StorageControllerBlockEntity controller, int origin) {
        super(ModRegistry.STORAGE_RULES_MENU, containerId);
        this.member = member;
        this.controller = controller;
        this.origin = origin;
        this.player = inventory.player;
        this.clientState = new RulesStatePayload(containerId, Optional.empty(), Component.empty(), Component.empty(),
                StorageRules.DEFAULT, false, false, List.of(), List.of(), -1, ItemStack.EMPTY, 0);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, INVENTORY_TOP + row * 18, Slot.Section.INVENTORY));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, INVENTORY_TOP + 58, Slot.Section.HOTBAR));
        }
    }

    /**
     * Opens the editor for a storage. {@code controller} is set when it was opened from the Chest Manager: the
     * player then has to stay at the controller instead of at the storage.
     */
    public static void open(ServerPlayer player, NetworkMember member, @Nullable StorageControllerBlockEntity controller, int origin) {
        Component title = Component.translatable("lazystorage.gui.rules.title");
        Services.PLATFORM.openMenu(player, new SimpleMenuProvider(
                (id, inventory, p) -> new StorageRulesMenu(id, inventory, member, controller, origin), title), origin);
    }

    public int origin() {
        return origin;
    }

    // ---- client view ------------------------------------------------------------------------------------------

    public RulesStatePayload clientState() {
        return clientState;
    }

    public void setClientState(RulesStatePayload state) {
        this.clientState = state;
    }

    // ---- server sync ------------------------------------------------------------------------------------------

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (member != null && player instanceof ServerPlayer serverPlayer) {
            RulesStatePayload state = new RulesStatePayload(containerId, Optional.ofNullable(member.label()),
                    member.displayLabel(), status(), member.rules(), member instanceof LazyChestBlockEntity, isSmelter(), Categories.infos(),
                    options(member.rules()), iconChest() != null ? iconChest().frontIcon().mode().ordinal() : -1,
                    iconChest() != null ? iconChest().displayIcon() : ItemStack.EMPTY,
                    iconChest() != null ? com.lazystorage.chest.FrontIcon.look(iconChest()) : 0);
            if (lastSent == null || !state.sameAs(lastSent)) {
                lastSent = state;
                Services.PLATFORM.sendToPlayer(serverPlayer, state);
            }
        }
    }

    /** Client actions accepted per tick (like the terminal's, decision 65); real clicking never gets near it. */
    public static final int ACTIONS_PER_TICK = 8;
    private long budgetTick = -1;
    private int budgetSpent;

    /** Called by the payload handler: false once a client has sent {@link #ACTIONS_PER_TICK} actions this tick. */
    public boolean spendClientBudget() {
        long now = player.level().getGameTime();
        if (now != budgetTick) {
            budgetTick = now;
            budgetSpent = 0;
        }
        return budgetSpent++ < ACTIONS_PER_TICK;
    }

    /** The chest whose front icon slot this editor shows: only when opened as the Lazy Chest's tab (decision 96). */
    @Nullable
    private LazyChestBlockEntity iconChest() {
        return origin == ORIGIN_CHEST && member instanceof LazyChestBlockEntity chest ? chest : null;
    }

    private boolean isSmelter() {
        return member instanceof com.lazystorage.storage.StorageConnectorBlockEntity connector && connector.isSmelter();
    }

    /** Each filter's {@link FilterEntry#options()}, worked out again only when the rules change. */
    private List<List<String>> options(StorageRules rules) {
        if (!rules.equals(optionsRules)) {
            optionsRules = rules;
            options = rules.filters().stream().map(FilterEntry::options).toList();
        }
        return options;
    }

    private Component status() {
        if (member instanceof StorageConnectorBlockEntity connector) {
            return connector.status();
        }
        return member != null && member.controllerPos() != null
                ? Component.translatable("lazystorage.gui.rules.linked").withStyle(ChatFormatting.DARK_AQUA)
                : Component.translatable("lazystorage.gui.rules.unlinked").withStyle(ChatFormatting.DARK_GRAY);
    }

    // ---- actions (server) -------------------------------------------------------------------------------------

    public void handleAction(int action, int index, String text) {
        if (member == null) {
            return;
        }
        StorageRules rules = member.rules();
        StorageRules updated = switch (action) {
            case CYCLE_ROLE -> {
                StorageRole next = index < 0 ? rules.role().previous() : rules.role().next();
                if (isSmelter() && next == StorageRole.OVERFLOW) {
                    next = index < 0 ? next.previous() : next.next(); // a furnace has nothing to overflow into
                }
                yield rules.withRole(next);
            }
            case TOGGLE_BLACKLIST -> rules.withBlacklist(!rules.blacklist());
            case TOGGLE_ONLY_EXISTING -> rules.withOnlyExisting(!rules.onlyExisting());
            case TOGGLE_LOCKED -> rules.withLocked(!rules.locked());
            case TOGGLE_AUTO_SORT -> member instanceof LazyChestBlockEntity ? rules.withAutoSort(!rules.autoSort()) : rules;
            case TOGGLE_AUTO_NAME -> rules.withAutoName(!rules.autoName());
            case TOGGLE_KEEP_FUEL -> isSmelter() ? rules.withKeepFuel(!rules.keepFuel()) : rules;
            case TOGGLE_COLLECT_OUTPUT -> isSmelter() ? rules.withCollectOutput(!rules.collectOutput()) : rules;
            case TOGGLE_FULL_BATCHES -> isSmelter() ? rules.withFullBatches(!rules.fullBatches()) : rules;
            case STOCK_STEP -> isSmelter() ? rules.withStockStep(index) : rules;
            case RENAME -> text.isBlank() ? rules : rules.withAutoName(false); // a typed name wins over the auto name
            case ADD_CARRIED -> getCarried().isEmpty() ? rules : rules.withFilterAdded(FilterEntry.ofStack(getCarried(), player.registryAccess()));
            case CYCLE_ENTRY -> {
                FilterEntry next = index >= 0 && index < rules.filters().size() ? rules.filters().get(index).cycle() : null;
                yield next == null ? rules : rules.withFilterReplaced(index, next);
            }
            case SET_ENTRY -> {
                FilterEntry next = index >= 0 && index < rules.filters().size() ? rules.filters().get(index).withOption(text) : null;
                yield next == null ? rules : rules.withFilterReplaced(index, next);
            }
            case REMOVE_ENTRY -> rules.withFilterRemoved(index);
            case ADD_TEXT -> {
                FilterEntry entry = resolveCategory(FilterEntry.parse(text), text);
                yield entry == null ? rules : rules.withFilterAdded(entry);
            }
            default -> rules;
        };
        if (!updated.equals(rules)) {
            member.setRules(updated);
        }
        if (action == RENAME) {
            String name = text.strip();
            member.setLabel(name.isEmpty() ? null : Component.literal(name.substring(0, Math.min(name.length(), MAX_NAME_LENGTH))));
        } else if (action == BACK && player instanceof ServerPlayer serverPlayer) {
            goBack(serverPlayer);
        } else if (action == ICON_CLICK && iconChest() != null) {
            FrontIconClicks.click(iconChest(), index == 1, getCarried());
        } else if (action == ICON_PICK && iconChest() != null) {
            FrontIconClicks.pick(iconChest(), index);
        }
    }


    /**
     * Lets players type a category without its namespace ({@code %ores}), and checks that a category exists.
     * Other entries are returned unchanged.
     */
    @Nullable
    private static FilterEntry resolveCategory(@Nullable FilterEntry entry, String typed) {
        if (entry == null || entry.kind() != FilterEntry.Kind.CATEGORY) {
            return entry;
        }
        Identifier id = Identifier.tryParse(entry.value());
        if (id != null && Categories.get(id) != null) {
            return entry;
        }
        String path = typed.trim().substring(1).toLowerCase(java.util.Locale.ROOT);
        for (Category category : Categories.all()) {
            if (category.id().getPath().equals(path)) {
                return new FilterEntry("%" + category.id(), Optional.empty());
            }
        }
        return null;
    }

    private void goBack(ServerPlayer player) {
        if (origin == ORIGIN_CONTROLLER && controller != null && !controller.isRemoved()) {
            ControllerMenu.open(player, controller);
        } else if (origin == ORIGIN_CHEST && member instanceof LazyChestBlockEntity chest && !chest.isRemoved()) {
            Services.PLATFORM.openMenu(player, new SimpleMenuProvider(
                    (id, inventory, p) -> new LazyChestMenu(id, inventory, chest), chest.getDisplayName()),
                    LazyChestMenu.viewRowsFor(chest));
        } else {
            player.closeContainer();
        }
    }

    // ---- vanilla menu plumbing ----------------------------------------------------------------------------------

    /**
     * Shift-clicking an item in your inventory adds it as a filter (the item itself stays put). Only for Filtered
     * storages, the only role whose screen shows filters.
     */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (member != null && slot.hasItem() && member.rules().role() == StorageRole.FILTERED) {
            StorageRules rules = member.rules();
            StorageRules updated = rules.withFilterAdded(FilterEntry.ofStack(slot.getItem(), player.registryAccess()));
            if (!updated.equals(rules)) {
                member.setRules(updated);
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        if (member == null) {
            return true;
        }
        BlockEntity be = (BlockEntity) member;
        if (be.isRemoved() || be.getLevel() == null || be.getLevel().getBlockEntity(be.getBlockPos()) != be) {
            return false;
        }
        if (controller != null) {
            return !controller.isRemoved() && controller.isLinked(be.getBlockPos())
                    && Objects.equals(member.controllerPos(), controller.getBlockPos())
                    && player.isWithinBlockInteractionRange(controller.getBlockPos(), 4.0);
        }
        return player.isWithinBlockInteractionRange(be.getBlockPos(), 4.0);
    }
}
