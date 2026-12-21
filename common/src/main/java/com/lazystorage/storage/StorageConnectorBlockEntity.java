package com.lazystorage.storage;

import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import com.lazystorage.LazyStorage;
import com.lazystorage.block.StorageConnectorBlock;
import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.platform.Services;
import com.lazystorage.registry.ModRegistry;
import com.lazystorage.routing.RulesNbt;
import com.lazystorage.routing.AutoName;
import com.lazystorage.routing.StorageRules;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Brings another block's inventory into a storage network (SPEC.md 7.1). The connector faces the inventory
 * ({@link StorageConnectorBlock#FACING}); it is linked to a controller like a Lazy Chest, and the network then
 * reads and writes the faced inventory through the loader's item API, so any mod's storage works without
 * per-mod code.
 */
public class StorageConnectorBlockEntity extends BlockEntity implements NetworkMember {

    /** Blocks connectors refuse to attach to (for modpack makers; empty by default). */
    public static final TagKey<Block> BLACKLIST = TagKey.create(Registries.BLOCK, LazyStorage.id("connector_blacklist"));

    @Nullable
    private BlockPos controllerPos;
    /** Who placed it (null for blocks placed before this was recorded). Wall-linking only spreads within one placer's storages. */
    @Nullable
    private java.util.UUID placerId;
    private StorageRules rules = StorageRules.DEFAULT;
    @Nullable
    private Component label;

    public StorageConnectorBlockEntity(BlockPos pos, BlockState state) {
        super(ModRegistry.STORAGE_CONNECTOR_BE, pos, state);
    }

    public Direction facing() {
        return getBlockState().getValue(StorageConnectorBlock.FACING);
    }

    public BlockPos targetPos() {
        return worldPosition.relative(facing());
    }

    /**
     * The faced furnace, blast furnace or smoker when this connector is a Smelter (decision 84, see {@link Smelters}),
     * else null. Anything built on vanilla's furnace block entity counts, modded furnaces included.
     */
    @Nullable
    public net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity furnace() {
        if (level == null || !level.isLoaded(targetPos()) || level.getBlockState(targetPos()).is(BLACKLIST)) {
            return null;
        }
        return level.getBlockEntity(targetPos()) instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity furnace
                ? furnace : null;
    }

    public boolean isSmelter() {
        return furnace() != null;
    }

    /**
     * The faced inventory, or null when there is none (nothing there, no inventory, blacklisted, or a part of the
     * network itself). A Lazy Chest is used directly, which also avoids counting it twice if it's linked too. A
     * furnace isn't a storage: the connector is then a Smelter, run by the controller.
     */
    @Nullable
    public NetworkStorage storage() {
        if (level == null || !level.isLoaded(targetPos()) || isSmelter()) {
            return null;
        }
        BlockPos target = targetPos();
        BlockState state = level.getBlockState(target);
        if (state.is(BLACKLIST) || state.is(ModRegistry.STORAGE_CONTROLLER) || state.is(ModRegistry.STORAGE_CONNECTOR)) {
            return null;
        }
        if (level.getBlockEntity(target) instanceof LazyChestBlockEntity chest) {
            return new LazyChestStorage(chest);
        }
        NetworkStorage storage = Services.PLATFORM.findItemStorage(level, target, facing().getOpposite());
        BlockPos key = inventoryKey(target, state);
        return storage == null ? null : new ConnectedStorage(storage, key, rules);
    }

    /**
     * The position that identifies the inventory at {@code target}, so two connectors on the same inventory count
     * it once. Both halves of a vanilla double chest expose the whole 54-slot inventory, so they share one key
     * (the lower of the two positions).
     */
    static BlockPos inventoryKey(BlockPos target, BlockState state) {
        if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE)
                && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            BlockPos other = target.relative(ChestBlock.getConnectedDirection(state));
            return other.compareTo(target) < 0 ? other.immutable() : target.immutable();
        }
        return target.immutable();
    }

    /**
     * The faced inventory as the network sees it: with this connector's rules, and identified by
     * {@link #inventoryKey} so the same inventory is never counted twice.
     */
    private record ConnectedStorage(NetworkStorage inner, BlockPos pos, StorageRules rules) implements NetworkStorage {
        @Override
        public void forEachStack(Consumer<ItemStack> visitor) {
            inner.forEachStack(visitor);
        }

        @Override
        public boolean contains(ItemStack prototype) {
            return inner.contains(prototype);
        }

        @Override
        public ItemStack extract(ItemStack prototype, int amount) {
            return inner.extract(prototype, amount);
        }

        @Override
        public ItemStack insert(ItemStack stack) {
            return inner.insert(stack);
        }

        @Override
        public int simulateInsert(ItemStack stack) {
            return inner.simulateInsert(stack);
        }
    }

    // ---- network member ---------------------------------------------------------------------------------------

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
        return label;
    }

    @Override
    public void setLabel(@Nullable Component label) {
        this.label = label;
        setChanged();
    }

    /** The auto name (decision 57) when it applies, else the label, else "Connector: Barrel" after the faced block. */
    @Override
    public Component displayLabel() {
        Component auto = AutoName.name(rules);
        if (auto != null) {
            return auto;
        }
        if (label != null) {
            return label;
        }
        return Component.translatable("lazystorage.connector.default_name", targetName());
    }

    private Component targetName() {
        // Never load the faced block's chunk for a name (the Chest Manager asks every few ticks).
        return level == null || !level.isLoaded(targetPos()) ? Component.literal("?") : level.getBlockState(targetPos()).getBlock().getName();
    }

    /** "Connected to Barrel", or a warning that there's no inventory. */
    public Component status() {
        if (isSmelter()) {
            return Component.translatable("lazystorage.connector.smelter", targetName()).withStyle(ChatFormatting.DARK_GREEN);
        }
        if (storage() == null) {
            return Component.translatable("lazystorage.connector.no_inventory", targetName()).withStyle(ChatFormatting.RED);
        }
        if (level != null && level.isLoaded(targetPos()) && level.getBlockEntity(targetPos()) instanceof LazyChestBlockEntity) {
            return Component.translatable("lazystorage.connector.lazy_chest_rules", targetName());
        }
        return Component.translatable("lazystorage.connector.connected", targetName());
    }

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

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        controllerPos = input.getLong("Controller").map(BlockPos::of).orElse(null);
        placerId = input.read("Placer", net.minecraft.core.UUIDUtil.CODEC).orElse(null);
        rules = RulesNbt.load(input);
        label = com.lazystorage.chest.SavedNames.read(input, "CustomName");
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        com.lazystorage.chest.OldSaves.writeVersion(output);
        if (controllerPos != null) {
            output.putLong("Controller", controllerPos.asLong());
        }
        output.storeNullable("Placer", net.minecraft.core.UUIDUtil.CODEC, placerId);
        RulesNbt.save(output, rules);
        output.storeNullable("CustomName", net.minecraft.network.chat.ComponentSerialization.CODEC, label);
    }

    // Rules and label stay on the dropped item (see the loot table's copy_components).

    @Override
    protected void applyImplicitComponents(DataComponentGetter input) {
        super.applyImplicitComponents(input);
        label = input.get(DataComponents.CUSTOM_NAME);
        rules = input.getOrDefault(ModRegistry.STORAGE_RULES, StorageRules.DEFAULT);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        builder.set(DataComponents.CUSTOM_NAME, label);
        StorageRules carried = rules.withPriority(0); // see LazyChestBlockEntity: the priority belongs to the network
        if (!carried.isDefault()) {
            builder.set(ModRegistry.STORAGE_RULES, carried);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void removeComponentsFromTag(ValueOutput output) {
        super.removeComponentsFromTag(output);
        output.discard("Rules");
        output.discard("CustomName");
    }
}
