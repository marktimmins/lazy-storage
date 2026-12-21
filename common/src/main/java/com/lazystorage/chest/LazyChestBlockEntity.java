package com.lazystorage.chest;

import com.lazystorage.LazyStorage;
import com.lazystorage.config.ServerConfig;
import com.lazystorage.block.LazyChestBlock;
import com.lazystorage.registry.ModRegistry;
import com.lazystorage.routing.AutoName;
import com.lazystorage.routing.RulesNbt;
import com.lazystorage.routing.StorageRules;
import com.lazystorage.storage.NetworkMember;
import com.lazystorage.storage.StorageControllerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import net.minecraft.world.level.block.state.BlockState;
import it.unimi.dsi.fastutil.Hash;
import it.unimi.dsi.fastutil.objects.Object2IntOpenCustomHashMap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Storage for a Lazy Chest.
 * <p>
 * <b>Virtual stacks (SPEC.md 3.4):</b> the chest has {@code visibleSlots} slots the player sees, each backed by
 * {@code multiplier} ordinary, vanilla-sized real slots. The {@link net.minecraft.world.Container} view exposed to
 * hoppers, pipes and other mods is the <i>real</i> slot list, so all interop and saving stays vanilla. Every real
 * slot in a group must hold the same item, which {@link #canPlaceItem} enforces. Visible slot {@code g} is backed by
 * real slots {@code [g * multiplier, (g + 1) * multiplier)}.
 * <p>
 * <b>Counted stacks:</b> items that don't stack (max stack size 1: tools, armour, potions) are an exception. If
 * they are undamaged, one real slot holds up to {@link #countedStack()} identical copies as a single stack with a
 * count ({@link #getMaxStackSize(ItemStack)}). Anything that takes them out gets one at a time
 * ({@link #removeItem}), and breaking the chest drops them singly ({@link #spillContents}).
 */
public class LazyChestBlockEntity extends BaseContainerBlockEntity implements NetworkMember {

    private static final String ITEMS_TAG = "Items";
    private static final String BIG_COUNT_TAG = "LazyCount";
    /** The stack multiplier and unstackables-per-slot the items were saved under (decision 59). */
    private static final String LAYOUT_TAG = "Layout";
    /** Items that didn't fit after a config change, waiting to be dropped beside the chest (decision 67). */
    private static final String SPILL_TAG = "Spill";
    private static final String FRONT_ICON_TAG = "FrontIcon";
    /** Update tag only: the icon the front shows. */
    private static final String DISPLAY_ICON_TAG = "DisplayIcon";
    /** Update tag only: the auto name (decision 57). */
    private static final String AUTO_NAME_TAG = "AutoName";
    /** Groups stacks by item and components (like vanilla's private ItemStackLinkedSet.TYPE_AND_TAG). */
    private static final Hash.Strategy<ItemStack> SAME_ITEM = new Hash.Strategy<>() {
        @Override
        public int hashCode(ItemStack stack) {
            return ItemStack.hashItemAndComponents(stack);
        }

        @Override
        public boolean equals(ItemStack a, ItemStack b) {
            return a == b || (a != null && b != null && ItemStack.isSameItemSameComponents(a, b));
        }
    };
    /** Vanilla's item codec only saves counts of 1-99; bigger stacks store their count in {@link #BIG_COUNT_TAG}. */
    private static final int MAX_CODEC_COUNT = 99;

    private NonNullList<ItemStack> items;
    /**
     * Items that didn't fit even at the hard maximum size after a config change. They can't be dropped while the
     * chest loads (the world isn't ready), so they're kept, saved, and dropped beside the chest once it's in the
     * world ({@link #setLevel}). Never deleted.
     */
    private final List<ItemStack> pendingSpill = new ArrayList<>();
    private int pearls;
    private int stackTier;
    private SortRule sortRule = SortRule.NAME;
    /**
     * Tracked here because vanilla's container name field is private with no setter; this copy is the
     * source of truth and overrides what the superclass reads/writes.
     */
    @Nullable
    private Component customName;
    /** The controller this chest is linked to (see StorageControllerBlockEntity). Not carried on the item. */
    @Nullable
    private BlockPos controllerPos;
    /** Who placed it (null for blocks placed before this was recorded). Wall-linking only spreads within one placer's storages. */
    @Nullable
    private java.util.UUID placerId;
    private StorageRules rules = StorageRules.DEFAULT;
    /** True while {@link #sortChests} writes the sorted contents. */
    private boolean sorting;
    private FrontIcon frontIcon = FrontIcon.DEFAULT;
    /** What the front shows now. Computed on the server, synced to clients in the update tag. */
    private ItemStack displayIcon = ItemStack.EMPTY;
    private boolean iconDirty;
    /** Client copy of the auto name (from the update tag). */
    @Nullable
    private Component syncedAutoLabel;

    /** Counts players with the chest open, for the open and close sounds (like a barrel). */
    private final ContainerOpenersCounter openers = new ContainerOpenersCounter() {
        @Override
        protected void onOpen(Level level, BlockPos pos, BlockState state) {
            playSound(SoundEvents.BARREL_OPEN, 1.1f);
        }

        @Override
        protected void onClose(Level level, BlockPos pos, BlockState state) {
            playSound(SoundEvents.BARREL_CLOSE, 1.1f);
        }

        @Override
        protected void openerCountChanged(Level level, BlockPos pos, BlockState state, int count, int openCount) {
        }

        @Override
        public boolean isOwnContainer(Player player) {
            return player.containerMenu instanceof LazyChestMenu menu && menu.isFor(LazyChestBlockEntity.this);
        }
    };

    public LazyChestBlockEntity(BlockPos pos, BlockState state) {
        super(ModRegistry.LAZY_CHEST_BE, pos, state);
        this.items = NonNullList.withSize(realSlots(), ItemStack.EMPTY);
    }

    // ---- capacity ---------------------------------------------------------------------------------------------

    public int visibleSlots() {
        return ChestUpgrades.visibleSlots(pearls);
    }

    public int multiplier() {
        return ServerConfig.multiplier(stackTier);
    }

    /** How many undamaged unstackable items share one real slot (server config, 16 by default). */
    public static int countedStack() {
        return ServerConfig.unstackablesPerSlot();
    }

    private int realSlots() {
        return visibleSlots() * multiplier();
    }

    public int pearls() {
        return pearls;
    }

    public boolean canAddPearl() {
        return pearls < ServerConfig.maxPearls();
    }

    /** Applies one ender pearl. Returns false when already at max capacity. */
    public boolean addPearl() {
        if (!canAddPearl()) {
            return false;
        }
        pearls++;
        resize();
        markUpdated();
        return true;
    }

    public int stackTier() {
        return stackTier;
    }

    /**
     * Applies a stack upgrade tier. Only an upgrade to a higher tier works. The contents are moved so every
     * visible slot keeps its items: visible slot g's real slots move from {@code g * old} to {@code g * new}.
     */
    public boolean applyStackTier(int tier) {
        if (tier <= stackTier || tier >= ServerConfig.STACK_TIERS) {
            return false;
        }
        int oldMultiplier = multiplier();
        if (ServerConfig.multiplier(tier) < oldMultiplier) {
            return false; // the config keeps multipliers rising, but never shrink slots (items would be lost)
        }
        stackTier = tier;
        int newMultiplier = multiplier();
        NonNullList<ItemStack> relaid = NonNullList.withSize(realSlots(), ItemStack.EMPTY);
        for (int g = 0; g < visibleSlots(); g++) {
            for (int k = 0; k < oldMultiplier; k++) {
                int from = g * oldMultiplier + k;
                if (from < items.size()) {
                    relaid.set(g * newMultiplier + k, items.get(from));
                }
            }
        }
        items = relaid;
        markUpdated();
        syncTierState();
        return true;
    }

    /** Keeps the block state's {@code tier} (used to tint the corners) in step with the stack upgrade. */
    public void syncTierState() {
        if (level != null && !level.isClientSide()) {
            BlockState state = level.getBlockState(worldPosition);
            if (state.hasProperty(LazyChestBlock.TIER) && state.getValue(LazyChestBlock.TIER) != stackTier) {
                level.setBlock(worldPosition, state.setValue(LazyChestBlock.TIER, stackTier), Block.UPDATE_ALL);
            }
        }
    }

    /** Grows the real slot list to match the current upgrades, keeping existing contents in place. */
    private void resize() {
        int size = realSlots();
        if (items.size() == size) {
            return;
        }
        NonNullList<ItemStack> resized = NonNullList.withSize(size, ItemStack.EMPTY);
        for (int i = 0; i < Math.min(size, items.size()); i++) {
            resized.set(i, items.get(i));
        }
        items = resized;
    }

    // ---- settings ---------------------------------------------------------------------------------------------

    public SortRule sortRule() {
        return sortRule;
    }

    public void cycleSortRule() {
        setSortRule(sortRule.next());
    }

    public void setSortRule(SortRule rule) {
        sortRule = rule;
        setChanged();
    }

    public ChestUpgrades upgrades() {
        return new ChestUpgrades(pearls, stackTier, sortRule.ordinal());
    }

    // ---- visible slots (slot groups) ---------------------------------------------------------------------------

    /** True for items that get {@link #countedStack()} per real slot: unstackable and undamaged. */
    public static boolean isCounted(ItemStack stack) {
        return !stack.isEmpty() && stack.getMaxStackSize() == 1 && !stack.isDamaged();
    }

    /** How many of this item one real slot holds. */
    @Override
    public int getMaxStackSize(ItemStack stack) {
        return isCounted(stack) ? countedStack() : Math.min(getMaxStackSize(), stack.getMaxStackSize());
    }

    /** How many of this item one visible slot holds. */
    public int groupCapacity(ItemStack stack) {
        return multiplier() * getMaxStackSize(stack);
    }

    /** The visible slot's contents as one stack (the count may exceed the item's max stack size), or empty. */
    public ItemStack groupDisplay(int group) {
        int m = multiplier();
        ItemStack first = ItemStack.EMPTY;
        long total = 0;
        for (int i = group * m; i < (group + 1) * m && i < items.size(); i++) {
            ItemStack stack = items.get(i);
            if (!stack.isEmpty()) {
                if (first.isEmpty()) {
                    first = stack;
                }
                total += stack.getCount();
            }
        }
        return first.isEmpty() ? ItemStack.EMPTY : first.copyWithCount((int) Math.min(total, Integer.MAX_VALUE));
    }

    /** How many of {@code stack} fit into a visible slot (0 if it holds something else). */
    public int groupRoom(int group, ItemStack stack) {
        int m = multiplier();
        int cap = getMaxStackSize(stack);
        int room = 0;
        for (int i = group * m; i < (group + 1) * m && i < items.size(); i++) {
            ItemStack existing = items.get(i);
            if (existing.isEmpty()) {
                room += cap;
            } else if (ItemStack.isSameItemSameComponents(existing, stack)) {
                room += Math.max(0, cap - existing.getCount());
            } else {
                return 0;
            }
        }
        return room;
    }

    /** Puts as much of {@code stack} as fits into a visible slot and returns the rest. {@code stack} is consumed. */
    public ItemStack insertIntoGroup(int group, ItemStack stack) {
        if (stack.isEmpty() || groupRoom(group, stack) <= 0) {
            return stack;
        }
        int m = multiplier();
        int cap = getMaxStackSize(stack);
        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
            for (int i = group * m; i < (group + 1) * m && i < items.size() && !stack.isEmpty(); i++) {
                ItemStack existing = items.get(i);
                if (pass == 0 && !existing.isEmpty() && existing.getCount() < cap) {
                    int moved = Math.min(stack.getCount(), cap - existing.getCount());
                    existing.grow(moved);
                    stack.shrink(moved);
                } else if (pass == 1 && existing.isEmpty()) {
                    items.set(i, stack.split(Math.min(stack.getCount(), cap)));
                }
            }
        }
        setChanged();
        return stack;
    }

    /** Takes up to {@code amount} out of a visible slot, from its last real slot backwards. */
    public ItemStack removeFromGroup(int group, int amount) {
        int m = multiplier();
        ItemStack result = ItemStack.EMPTY;
        for (int i = Math.min((group + 1) * m, items.size()) - 1; i >= group * m && amount > 0; i--) {
            ItemStack stack = items.get(i);
            if (stack.isEmpty()) {
                continue;
            }
            ItemStack taken = stack.split(Math.min(amount, stack.getCount()));
            amount -= taken.getCount();
            if (result.isEmpty()) {
                result = taken;
            } else {
                result.grow(taken.getCount());
            }
        }
        if (!result.isEmpty()) {
            setChanged();
        }
        return result;
    }

    /** Replaces a visible slot's contents (used by vanilla's drag-to-distribute). */
    public void setGroup(int group, ItemStack stack) {
        int m = multiplier();
        for (int i = group * m; i < (group + 1) * m && i < items.size(); i++) {
            items.set(i, ItemStack.EMPTY);
        }
        insertIntoGroup(group, stack.copy());
    }

    /** Whether real slot {@code slot}'s group already holds this item (inserts prefer those groups). */
    public boolean groupHolds(int slot, ItemStack stack) {
        int m = multiplier();
        int start = (slot / m) * m;
        for (int i = start; i < start + m && i < items.size(); i++) {
            if (ItemStack.isSameItemSameComponents(items.get(i), stack)) {
                return true;
            }
        }
        return false;
    }

    /** Visible slots holding anything. */
    public int usedGroups() {
        int used = 0;
        for (int g = 0; g < visibleSlots(); g++) {
            if (!groupDisplay(g).isEmpty()) {
                used++;
            }
        }
        return used;
    }

    /**
     * Breaking the chest: drops every stack in pieces no bigger than the item's normal stack size, so counted
     * stacks of swords come out as single swords. Empties the chest.
     */
    /** Breaking the chest spills its contents (counted stacks as single items), instead of vanilla's whole stacks. */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        spillContents();
    }

    public void spillContents() {
        if (level == null) {
            return;
        }
        for (int i = 0; i < items.size(); i++) {
            ItemStack stack = items.get(i);
            while (!stack.isEmpty()) {
                net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(),
                        stack.split(Math.min(stack.getCount(), stack.getMaxStackSize())));
            }
            items.set(i, ItemStack.EMPTY);
        }
    }

    /** Counted stacks hand out one item at a time, whatever amount is asked for. */
    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack stack = slot >= 0 && slot < items.size() ? items.get(slot) : ItemStack.EMPTY;
        if (stack.getCount() > stack.getMaxStackSize()) {
            amount = Math.min(amount, stack.getMaxStackSize());
        }
        return super.removeItem(slot, amount);
    }

    private void applyUpgrades(ChestUpgrades upgrades) {
        // Pearls above the configured max are kept: they were paid for, and the max only stops adding more.
        pearls = Math.min(upgrades.pearls(), ChestUpgrades.HARD_MAX_PEARLS);
        stackTier = Math.min(upgrades.stackTier(), ServerConfig.STACK_TIERS - 1);
        sortRule = SortRule.byId(upgrades.sortRule());
        resize();
    }

    // ---- front icon (SPEC.md 3.3) ----------------------------------------------------------------------------

    public FrontIcon frontIcon() {
        return frontIcon;
    }

    public void setFrontIcon(FrontIcon icon) {
        frontIcon = icon;
        setChanged();
        refreshIcon();
    }

    /** What the front shows: the pinned item, the most common item inside (auto), or nothing. */
    public ItemStack displayIcon() {
        return displayIcon;
    }

    /** Server: recomputes the shown icon and tells clients if it changed. */
    public void refreshIcon() {
        iconDirty = false;
        ItemStack icon = computeIcon();
        if (!ItemStack.matches(icon, displayIcon)) {
            displayIcon = icon;
            if (level != null && !level.isClientSide()) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    /** Always a display-only copy (decision 65): it is sent in the update tag of every chunk packet. */
    private ItemStack computeIcon() {
        return IconStacks.forDisplay(switch (frontIcon.mode()) {
            case PINNED -> frontIcon.pinned();
            case OFF -> ItemStack.EMPTY;
            case AUTO -> {
                ItemStack fromFilter = AutoName.icon(rules);
                yield fromFilter.isEmpty() ? mostCommonItem() : fromFilter;
            }
        });
    }

    /** The item type with the most items in the chest (first in slot order on a tie), count 1. */
    public ItemStack mostCommonItem() {
        Object2IntOpenCustomHashMap<ItemStack> totals = new Object2IntOpenCustomHashMap<>(SAME_ITEM);
        ItemStack best = ItemStack.EMPTY;
        int bestCount = 0;
        for (ItemStack stack : items) {
            if (stack.isEmpty()) {
                continue;
            }
            int total = totals.mergeInt(stack, stack.getCount(), Integer::sum);
            if (total > bestCount) {
                // A strictly larger total only: on a tie the item seen first keeps the spot.
                bestCount = total;
                best = stack;
            }
        }
        return best.isEmpty() ? ItemStack.EMPTY : best.copyWithCount(1);
    }

    public void rename(@Nullable Component name) {
        customName = name;
        markUpdated();
    }

    @Override
    public StorageRules rules() {
        return rules;
    }

    @Override
    public void setRules(StorageRules rules) {
        this.rules = rules;
        refreshIcon();  // the auto icon can follow the first filter
        markUpdated();  // and the auto name shows on the front
    }

    @Nullable
    @Override
    public Component label() {
        return customName;
    }

    @Override
    public void setLabel(@Nullable Component label) {
        rename(label);
    }

    @Override
    public Component displayLabel() {
        return getName();
    }

    /**
     * The name shown on the front, in menus and in the Chest Manager: the auto name (decision 57) when it applies,
     * else the label. Null if neither.
     */
    @Nullable
    public Component shownLabel() {
        Component auto = autoLabel();
        return auto != null ? auto : customName;
    }

    /** Worked out on the server; clients get it in the update tag. */
    @Nullable
    private Component autoLabel() {
        return level != null && level.isClientSide() ? syncedAutoLabel : AutoName.name(rules);
    }

    @Nullable
    @Override
    public Component getCustomName() {
        return customName;
    }

    @Override
    public Component getName() {
        Component shown = shownLabel();
        return shown != null ? shown : getDefaultName();
    }

    @Override
    public Component getDisplayName() {
        return getName();
    }

    // ---- network link -----------------------------------------------------------------------------------------

    @Override
    public BlockPos memberPos() {
        return getBlockPos();
    }

    @Nullable
    @Override
    public BlockPos controllerPos() {
        return controllerPos;
    }

    @Nullable
    @Override
    public java.util.UUID placerId() {
        return placerId;
    }

    @Override
    public void setPlacerId(@Nullable java.util.UUID placerId) {
        this.placerId = placerId;
        setChanged();
    }

    @Override
    public void setControllerPos(@Nullable BlockPos pos) {
        controllerPos = pos == null ? null : pos.immutable();
        setChanged();
    }

    // ---- sorting ----------------------------------------------------------------------------------------------

    /** Sorts this chest (see {@link #sortChests}). Returns whether anything changed. */
    public boolean sortContents() {
        return sortChests(List.of(this));
    }

    /** A sort the player asked for (Sort button, middle-click, Chest Manager): sorts and plays the sort sound. */
    public boolean sortByPlayer() {
        boolean changed = sortContents();
        playSound(SoundEvents.BUNDLE_INSERT, changed ? 0.9f : 1.3f);
        return changed;
    }

    // ---- open / close sounds ----------------------------------------------------------------------------------

    @Override
    public void startOpen(net.minecraft.world.entity.ContainerUser user) {
        if (!remove && !user.getLivingEntity().isSpectator() && level != null) {
            openers.incrementOpeners(user.getLivingEntity(), level, worldPosition, getBlockState(), user.getContainerInteractionRange());
        }
    }

    @Override
    public void stopOpen(net.minecraft.world.entity.ContainerUser user) {
        if (!remove && !user.getLivingEntity().isSpectator() && level != null) {
            openers.decrementOpeners(user.getLivingEntity(), level, worldPosition, getBlockState());
        }
    }

    @Override
    public List<net.minecraft.world.entity.ContainerUser> getEntitiesWithContainerOpen() {
        return level == null ? List.of() : openers.getEntitiesWithContainerOpen(level, worldPosition);
    }

    /** Called from the block's scheduled tick: notices players who left without closing the chest. */
    public void recheckOpen() {
        if (!remove && level != null) {
            openers.recheckOpeners(level, worldPosition, getBlockState());
        }
    }

    void playSound(SoundEvent sound, float pitch) {
        if (level != null && !level.isClientSide()) {
            level.playSound(null, worldPosition, sound, SoundSource.BLOCKS, 0.5f, pitch * (0.95f + level.getRandom().nextFloat() * 0.1f));
        }
    }

    /**
     * Auto-sort (rules checkbox): any change to the contents schedules a block tick, which sorts the chest. So a
     * hopper filling it, a player clicking in it or the network storing items all end up sorted by the next tick,
     * and many changes in one tick cost one sort.
     */
    @Override
    public void setChanged() {
        super.setChanged();
        if (level == null || level.isClientSide()) {
            return;
        }
        if (controllerPos != null && level.isLoaded(controllerPos)
                && level.getBlockEntity(controllerPos) instanceof StorageControllerBlockEntity controller) {
            controller.contentsChanged(); // open terminals show the change quickly
        }
        boolean sortWanted = rules.autoSort() && !sorting;
        if (frontIcon.mode() == FrontIcon.Mode.AUTO) {
            iconDirty = true; // worked out once per tick, however many changes there are
        }
        if (sortWanted || iconDirty) {
            level.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
        }
    }

    /** Vanilla's clear doesn't mark the chest changed; do, so e.g. the auto front icon follows. */
    @Override
    public void clearContent() {
        super.clearContent();
        setChanged();
    }

    /** Called from the block's scheduled tick. */
    public void autoSortTick() {
        if (rules.autoSort()) {
            sortContents();
        }
        if (iconDirty) {
            refreshIcon();
        }
    }

    /**
     * Compacts partial stacks and orders contents by the first chest's {@link SortRule}, filling the chests in
     * order, as if they were one inventory (the storage network's Sort All will build on this). Items never leave the chests: compaction can only
     * shrink the number of slots and slot groups each item needs. As a safety net, if anything would not fit
     * the sort is abandoned and nothing changes.
     */
    public static boolean sortChests(List<LazyChestBlockEntity> chests) {
        List<ItemStack> merged = new ArrayList<>();
        for (LazyChestBlockEntity chest : chests) {
            for (ItemStack stack : chest.items) {
                if (stack.isEmpty()) {
                    continue;
                }
                ItemStack target = null;
                for (ItemStack m : merged) {
                    if (ItemStack.isSameItemSameComponents(m, stack)) {
                        target = m;
                        break;
                    }
                }
                if (target != null) {
                    target.grow(stack.getCount());
                } else {
                    merged.add(stack.copy());
                }
            }
        }
        merged.sort(chests.get(0).sortRule.comparator());

        List<NonNullList<ItemStack>> sorted = new ArrayList<>();
        for (LazyChestBlockEntity chest : chests) {
            sorted.add(NonNullList.withSize(chest.items.size(), ItemStack.EMPTY));
        }
        int chestIndex = 0;
        int index = 0;
        for (ItemStack stack : merged) {
            int remaining = stack.getCount();
            while (remaining > 0) {
                if (index >= sorted.get(chestIndex).size()) {
                    chestIndex++;
                    index = 0;
                    if (chestIndex >= sorted.size()) {
                        return false; // would not fit: leave everything untouched
                    }
                }
                int amount = Math.min(remaining, chests.get(chestIndex).getMaxStackSize(stack));
                sorted.get(chestIndex).set(index++, stack.copyWithCount(amount));
                remaining -= amount;
            }
            // Next item type starts at a fresh visible slot (slot group).
            int group = chests.get(chestIndex).multiplier();
            index = ((index + group - 1) / group) * group;
        }
        boolean changed = false;
        for (int i = 0; i < chests.size() && !changed; i++) {
            NonNullList<ItemStack> before = chests.get(i).items;
            for (int slot = 0; slot < before.size(); slot++) {
                if (!ItemStack.matches(before.get(slot), sorted.get(i).get(slot))) {
                    changed = true;
                    break;
                }
            }
        }
        if (!changed) {
            return false;
        }
        for (int i = 0; i < chests.size(); i++) {
            LazyChestBlockEntity chest = chests.get(i);
            chest.items = sorted.get(i);
            chest.sorting = true; // our own change: don't schedule another auto-sort
            chest.setChanged();
            chest.sorting = false;
        }
        return true;
    }

    // ---- Container --------------------------------------------------------------------------------------------

    @Override
    public int getContainerSize() {
        return items.size();
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> newItems) {
        for (int i = 0; i < items.size(); i++) {
            items.set(i, i < newItems.size() ? newItems.get(i) : ItemStack.EMPTY);
        }
    }

    /** Enforces one item type per visible slot group. */
    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        int group = multiplier();
        if (group == 1) {
            return true;
        }
        int start = (slot / group) * group;
        for (int i = start; i < start + group && i < items.size(); i++) {
            ItemStack existing = items.get(i);
            if (i != slot && !existing.isEmpty() && !ItemStack.isSameItemSameComponents(existing, stack)) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.lazystorage.lazy_chest");
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return new LazyChestMenu(containerId, inventory, this);
    }

    // ---- persistence ------------------------------------------------------------------------------------------

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        pearls = input.getIntOr("Pearls", 0);
        stackTier = input.getIntOr("StackTier", 0);
        sortRule = SortRule.byId(input.getIntOr("SortRule", 0));
        customName = SavedNames.read(input, "CustomName");
        controllerPos = input.getLong("Controller").map(BlockPos::of).orElse(null);
        placerId = input.read("Placer", net.minecraft.core.UUIDUtil.CODEC).orElse(null);
        rules = RulesNbt.load(input);
        frontIcon = input.read(FRONT_ICON_TAG, FrontIcon.CODEC).orElse(FrontIcon.DEFAULT);
        loadItems(input);
        // The client gets the shown icon in the update tag (it never has the contents); the server works it out.
        syncedAutoLabel = SavedNames.read(input, AUTO_NAME_TAG);
        displayIcon = input.read(DISPLAY_ICON_TAG, ItemStack.OPTIONAL_CODEC).orElseGet(this::computeIcon);
    }

    /**
     * Items are saved with an int slot index. Vanilla's {@code ContainerHelper} stores slots as a byte, which would
     * silently drop everything past slot 255 (and virtual stacks push real slot counts far beyond that).
     * <p>
     * A balance change can never delete items (decision 59):
     * <ul>
     *     <li>If the chest was saved under another stack multiplier or unstackables-per-slot setting (its
     *     {@code Layout}), the contents are repacked into the new layout, in their old order.</li>
     *     <li>If items don't fit (e.g. fewer slots per pearl now), pearls are added until they do, past the configured
     *     max if need be.</li>
     * </ul>
     */
    private void loadItems(ValueInput input) {
        var list = input.childrenList(ITEMS_TAG);
        if (list.isEmpty()) {
            // Update tags carry no contents (clients never have them): just match the size, don't rebuild.
            resize();
            return;
        }
        // Read the raw tags, so stacks from an older Minecraft can be upgraded first (decision 94).
        int from = OldSaves.version(input);
        var ops = input.lookup().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        var rawList = CompoundTag.CODEC.listOf();
        pendingSpill.clear();
        for (CompoundTag raw : input.read(SPILL_TAG, rawList).orElse(List.of())) {
            readStack(ops, raw, from).ifPresent(pendingSpill::add);
        }
        java.util.TreeMap<Integer, ItemStack> saved = new java.util.TreeMap<>();
        for (CompoundTag raw : input.read(ITEMS_TAG, rawList).orElse(List.of())) {
            int slot = slotOf(raw);
            ItemStack stack = readStack(ops, raw, from).orElse(ItemStack.EMPTY);
            if (slot >= 0 && !stack.isEmpty()) {
                raw.getInt(BIG_COUNT_TAG).ifPresent(stack::setCount);
                saved.put(slot, stack);
            }
        }
        // Saves from before the layout was recorded used the default settings.
        int[] layout = input.getIntArray(LAYOUT_TAG).orElse(new int[0]);
        int savedMultiplier = layout.length > 0 ? layout[0] : defaultMultiplier(stackTier);
        int savedCounted = layout.length > 1 ? layout[1] : new ServerConfig.Values().unstackablesPerSlot;
        if (!saved.isEmpty() && (savedMultiplier != multiplier() || savedCounted != countedStack())) {
            repack(saved.values());
            return;
        }
        int highestSlot = saved.isEmpty() ? -1 : saved.lastKey();
        while (highestSlot >= realSlots() && pearls < ChestUpgrades.HARD_MAX_PEARLS) {
            pearls++;
        }
        items = NonNullList.withSize(realSlots(), ItemStack.EMPTY);
        saved.forEach((slot, stack) -> {
            if (slot < items.size()) {
                items.set(slot, stack);
            } else {
                keepForSpill(stack); // beyond even the hard maximum size: drop it rather than lose it
            }
        });
    }

    private static int defaultMultiplier(int tier) {
        return tier == 0 ? 1 : new ServerConfig.Values().stackMultipliers[Math.min(tier, ServerConfig.STACK_TIERS - 1) - 1];
    }

    /**
     * Lays the given stacks (in their old slot order) out again under the current settings: each goes into the next
     * visible slot that takes it, and pearls are added as needed.
     */
    private void repack(java.util.Collection<ItemStack> stacks) {
        items = NonNullList.withSize(realSlots(), ItemStack.EMPTY);
        int group = 0;
        int lost = 0;
        for (ItemStack stack : stacks) {
            ItemStack rest = stack.copy();
            while (!rest.isEmpty()) {
                if (group >= visibleSlots()) {
                    if (pearls >= ChestUpgrades.HARD_MAX_PEARLS) {
                        break;
                    }
                    pearls++;
                    resize();
                }
                rest = insertIntoGroup(group, rest);
                if (!rest.isEmpty()) {
                    group++;
                }
            }
            lost += rest.getCount();
            keepForSpill(rest);
        }
        if (lost > 0) {
            LazyStorage.LOG.warn("Lazy Chest at {}: {} items didn't fit after a config change; they'll be dropped beside it",
                    worldPosition, lost);
        }
        LazyStorage.LOG.info("Lazy Chest at {} repacked for new stack settings", worldPosition);
    }

    /** Keeps items to drop once the chest is in the world, in normal-sized stacks (saveable by vanilla's codec). */
    private void keepForSpill(ItemStack stack) {
        ItemStack rest = stack.copy();
        while (!rest.isEmpty()) {
            pendingSpill.add(rest.split(Math.max(1, rest.getMaxStackSize())));
        }
    }

    /** Drops {@link #pendingSpill} once the chest is in a server world. */
    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        if (!pendingSpill.isEmpty() && level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            serverLevel.getServer().execute(this::spillPending); // after the chunk has finished loading
        }
    }

    /** Drops items that didn't fit beside the chest. Public for GameTests. */
    public void spillPending() {
        if (level == null || level.isClientSide() || isRemoved() || pendingSpill.isEmpty()) {
            return;
        }
        for (ItemStack stack : pendingSpill) {
            net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1,
                    worldPosition.getZ() + 0.5, stack);
        }
        LazyStorage.LOG.warn("Lazy Chest at {}: dropped {} stacks that didn't fit after a config change",
                worldPosition, pendingSpill.size());
        pendingSpill.clear();
        setChanged();
    }

    /** Stacks waiting to be dropped (GameTests). */
    public List<ItemStack> pendingSpill() {
        return List.copyOf(pendingSpill);
    }

    /** Saves from early development builds (before int slots) used vanilla's unsigned-byte slot index. */
    private static int slotOf(CompoundTag entry) {
        net.minecraft.nbt.Tag slot = entry.get("Slot");
        if (slot instanceof net.minecraft.nbt.ByteTag b) {
            return b.value() & 255; // slots 128-255 of an old byte-slot save are negative bytes
        }
        return entry.getIntOr("Slot", -1);
    }

    /** A saved stack, upgraded from the Minecraft version that saved it; empty if it can't be read. */
    private java.util.Optional<ItemStack> readStack(net.minecraft.resources.RegistryOps<net.minecraft.nbt.Tag> ops,
                                                    CompoundTag raw, int from) {
        var result = ItemStack.CODEC.parse(ops, OldSaves.fixItem(raw, from));
        if (result.isError()) {
            LazyStorage.LOG.warn("Lazy Chest at {}: couldn't read a saved item {}: {}", worldPosition, raw,
                    result.error().map(Object::toString).orElse(""));
        }
        return result.result();
    }

    private void saveItems(ValueOutput output) {
        output.putIntArray(LAYOUT_TAG, new int[]{multiplier(), countedStack()});
        ValueOutput.ValueOutputList list = output.childrenList(ITEMS_TAG);
        for (int slot = 0; slot < items.size(); slot++) {
            ItemStack stack = items.get(slot);
            if (!stack.isEmpty()) {
                ValueOutput entry = list.addChild();
                entry.putInt("Slot", slot);
                if (stack.getCount() > MAX_CODEC_COUNT) {
                    // Vanilla's item codec only allows 1-99 (mods can raise stack sizes beyond that).
                    entry.putInt(BIG_COUNT_TAG, stack.getCount());
                    stack = stack.copyWithCount(MAX_CODEC_COUNT);
                }
                entry.store(ItemStack.MAP_CODEC, stack);
            }
        }
        if (!pendingSpill.isEmpty()) {
            ValueOutput.TypedOutputList<ItemStack> spill = output.list(SPILL_TAG, ItemStack.CODEC);
            pendingSpill.forEach(spill::add);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        OldSaves.writeVersion(output);
        writeSettings(output);
        output.discard("CustomName");
        output.storeNullable("CustomName", ComponentSerialization.CODEC, customName);
        saveItems(output);
        if (!frontIcon.isDefault()) {
            output.store(FRONT_ICON_TAG, FrontIcon.CODEC, frontIcon);
        }
        RulesNbt.save(output, rules);
        if (controllerPos != null) {
            output.putLong("Controller", controllerPos.asLong());
        }
        output.storeNullable("Placer", net.minecraft.core.UUIDUtil.CODEC, placerId);
    }

    private void writeSettings(ValueOutput output) {
        output.putInt("Pearls", pearls);
        output.putInt("StackTier", stackTier);
        output.putInt("SortRule", sortRule.ordinal());
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter input) {
        // Resize first: super copies the CONTAINER component into getItems().
        applyUpgrades(input.getOrDefault(ModRegistry.CHEST_UPGRADES, ChestUpgrades.DEFAULT));
        super.applyImplicitComponents(input);
        customName = input.get(DataComponents.CUSTOM_NAME);
        rules = input.getOrDefault(ModRegistry.STORAGE_RULES, StorageRules.DEFAULT);
        if (customName != null && input.get(ModRegistry.STORAGE_RULES) == null) {
            rules = rules.withAutoName(false); // a chest named in an anvil keeps its name
        }
        frontIcon = input.getOrDefault(ModRegistry.FRONT_ICON, FrontIcon.DEFAULT);
        iconDirty = true;
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        builder.set(DataComponents.CUSTOM_NAME, customName);
        // Contents never travel on the item (they spill on break), and vanilla's container component is capped at
        // 256 slots, so don't let creative pick-block copy them either.
        builder.set(DataComponents.CONTAINER, null);
        ChestUpgrades upgrades = upgrades();
        if (!upgrades.isDefault()) {
            builder.set(ModRegistry.CHEST_UPGRADES, upgrades);
        }
        // Not the priority: it's the Chest Manager order of the network it was in (decision 80). Without it, broken
        // chests stack again and join the bottom of their role wherever they're placed next.
        StorageRules carried = rules.withPriority(0);
        if (!carried.isDefault()) {
            builder.set(ModRegistry.STORAGE_RULES, carried);
        }
        if (!frontIcon.isDefault()) {
            builder.set(ModRegistry.FRONT_ICON, frontIcon);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void removeComponentsFromTag(ValueOutput output) {
        super.removeComponentsFromTag(output);
        output.discard("Pearls");
        output.discard("StackTier");
        output.discard("SortRule");
        output.discard("Rules");
        output.discard(FRONT_ICON_TAG);
    }

    // ---- client sync (label renderer only needs name + settings, never the contents) ------------------------------

    private void markUpdated() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        OldSaves.writeVersion(output); // so names aren't read as 1.21.1's JSON
        writeSettings(output);
        output.storeNullable("CustomName", ComponentSerialization.CODEC, customName);
        output.store(DISPLAY_ICON_TAG, ItemStack.OPTIONAL_CODEC, displayIcon);
        output.storeNullable(AUTO_NAME_TAG, ComponentSerialization.CODEC, AutoName.name(rules));
        return output.buildResult();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
