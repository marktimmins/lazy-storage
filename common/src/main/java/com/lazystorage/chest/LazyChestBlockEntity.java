package com.lazystorage.chest;

import com.lazystorage.registry.ModRegistry;
import com.lazystorage.routing.RulesNbt;
import com.lazystorage.routing.StorageRules;
import com.lazystorage.storage.NetworkMember;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Storage for a Lazy Chest.
 * <p>
 * <b>Virtual stacks (SPEC.md 3.4):</b> the chest has {@code visibleSlots} slots the player sees, each backed by
 * {@code multiplier} ordinary, vanilla-sized real slots. The {@link net.minecraft.world.Container} view exposed to
 * hoppers, pipes and other mods is the <i>real</i> slot list, so all interop and saving stays vanilla. Every real
 * slot in a group must hold the same item, which {@link #canPlaceItem} enforces. Until stack upgrades land (M7)
 * the multiplier is always 1, so real and visible slots coincide.
 */
public class LazyChestBlockEntity extends BaseContainerBlockEntity implements NetworkMember {

    private static final String ITEMS_TAG = "Items";

    private NonNullList<ItemStack> items;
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
    private StorageRules rules = StorageRules.DEFAULT;
    /** True while {@link #sortChests} writes the sorted contents. */
    private boolean sorting;

    public LazyChestBlockEntity(BlockPos pos, BlockState state) {
        super(ModRegistry.LAZY_CHEST_BE, pos, state);
        this.items = NonNullList.withSize(realSlots(), ItemStack.EMPTY);
    }

    // ---- capacity ---------------------------------------------------------------------------------------------

    public int visibleSlots() {
        return ChestUpgrades.visibleSlots(pearls);
    }

    public int multiplier() {
        return ChestUpgrades.STACK_MULTIPLIERS[stackTier];
    }

    private int realSlots() {
        return visibleSlots() * multiplier();
    }

    public int pearls() {
        return pearls;
    }

    public boolean canAddPearl() {
        return pearls < ChestUpgrades.MAX_PEARLS;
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

    /** Adds pearls until at least {@code slots} visible slots exist (or the cap is hit). */
    public void ensureVisibleSlots(int slots) {
        while (visibleSlots() < slots && canAddPearl()) {
            pearls++;
        }
        resize();
        markUpdated();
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

    private void applyUpgrades(ChestUpgrades upgrades) {
        pearls = Math.min(upgrades.pearls(), ChestUpgrades.MAX_PEARLS);
        stackTier = Math.min(upgrades.stackTier(), ChestUpgrades.STACK_MULTIPLIERS.length - 1);
        sortRule = SortRule.byId(upgrades.sortRule());
        resize();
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
        setChanged();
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

    @Nullable
    @Override
    public Component getCustomName() {
        return customName;
    }

    @Override
    public Component getName() {
        return customName != null ? customName : getDefaultName();
    }

    @Override
    public Component getDisplayName() {
        return getName();
    }

    // ---- network link -----------------------------------------------------------------------------------------

    @Nullable
    @Override
    public BlockPos controllerPos() {
        return controllerPos;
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

    /**
     * Auto-sort (rules checkbox): any change to the contents schedules a block tick, which sorts the chest. So a
     * hopper filling it, a player clicking in it or the network storing items all end up sorted by the next tick,
     * and many changes in one tick cost one sort.
     */
    @Override
    public void setChanged() {
        super.setChanged();
        if (rules.autoSort() && !sorting && level != null && !level.isClientSide()) {
            level.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
        }
    }

    /** Called from the block's scheduled tick. */
    public void autoSortTick() {
        if (rules.autoSort()) {
            sortContents();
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
                int amount = Math.min(remaining, stack.getMaxStackSize());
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
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        pearls = tag.getInt("Pearls");
        stackTier = tag.getInt("StackTier");
        sortRule = SortRule.byId(tag.getInt("SortRule"));
        customName = tag.contains("CustomName", 8) ? parseCustomNameSafe(tag.getString("CustomName"), registries) : null;
        controllerPos = tag.contains("Controller", Tag.TAG_LONG) ? BlockPos.of(tag.getLong("Controller")) : null;
        rules = RulesNbt.load(tag, registries);
        loadItems(tag, registries);
    }

    /**
     * Items are saved with an int slot index. Vanilla's {@code ContainerHelper} stores slots as a byte, which would
     * silently drop everything past slot 255 (and virtual stacks push real slot counts far beyond that).
     * <p>
     * If saved items sit beyond the current capacity (e.g. the per-pearl slot count changed), pearls are added
     * until they fit, so a balance change can never delete items.
     */
    private void loadItems(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = tag.getList(ITEMS_TAG, Tag.TAG_COMPOUND);
        int highestSlot = -1;
        for (int i = 0; i < list.size(); i++) {
            highestSlot = Math.max(highestSlot, slotOf(list.getCompound(i)));
        }
        while (highestSlot >= realSlots() && pearls < ChestUpgrades.MAX_PEARLS) {
            pearls++;
        }
        items = NonNullList.withSize(realSlots(), ItemStack.EMPTY);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            int slot = slotOf(entry);
            if (slot >= 0 && slot < items.size()) {
                items.set(slot, ItemStack.parse(registries, entry).orElse(ItemStack.EMPTY));
            }
        }
    }

    /** Saves from builds before 0.1.0's int slots used vanilla's unsigned-byte slot index. */
    private static int slotOf(CompoundTag entry) {
        return entry.getTagType("Slot") == Tag.TAG_BYTE ? entry.getByte("Slot") & 255 : entry.getInt("Slot");
    }

    private void saveItems(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (int slot = 0; slot < items.size(); slot++) {
            ItemStack stack = items.get(slot);
            if (!stack.isEmpty()) {
                CompoundTag entry = new CompoundTag();
                entry.putInt("Slot", slot);
                list.add(stack.save(registries, entry));
            }
        }
        tag.put(ITEMS_TAG, list);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writeSettings(tag);
        tag.remove("CustomName");
        if (customName != null) {
            tag.putString("CustomName", Component.Serializer.toJson(customName, registries));
        }
        saveItems(tag, registries);
        RulesNbt.save(tag, registries, rules);
        if (controllerPos != null) {
            tag.putLong("Controller", controllerPos.asLong());
        }
    }

    private void writeSettings(CompoundTag tag) {
        tag.putInt("Pearls", pearls);
        tag.putInt("StackTier", stackTier);
        tag.putInt("SortRule", sortRule.ordinal());
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        // Resize first: super copies the CONTAINER component into getItems().
        applyUpgrades(input.getOrDefault(ModRegistry.CHEST_UPGRADES, ChestUpgrades.DEFAULT));
        super.applyImplicitComponents(input);
        customName = input.get(DataComponents.CUSTOM_NAME);
        rules = input.getOrDefault(ModRegistry.STORAGE_RULES, StorageRules.DEFAULT);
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
        if (!rules.isDefault()) {
            builder.set(ModRegistry.STORAGE_RULES, rules);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("Pearls");
        tag.remove("StackTier");
        tag.remove("SortRule");
        tag.remove("Rules");
    }

    // ---- client sync (label renderer only needs name + settings, never the contents) ------------------------------

    private void markUpdated() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        writeSettings(tag);
        if (customName != null) {
            tag.putString("CustomName", Component.Serializer.toJson(customName, registries));
        }
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
