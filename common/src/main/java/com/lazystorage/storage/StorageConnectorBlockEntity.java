package com.lazystorage.storage;

import com.lazystorage.LazyStorage;
import com.lazystorage.block.StorageConnectorBlock;
import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.platform.Services;
import com.lazystorage.registry.ModRegistry;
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
     * The faced inventory, or null when there is none (nothing there, no inventory, blacklisted, or a part of the
     * network itself). A Lazy Chest is used directly, which also avoids counting it twice if it's linked too.
     */
    @Nullable
    public NetworkStorage storage() {
        if (level == null || !level.isLoaded(targetPos())) {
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
        return storage == null || key.equals(storage.pos()) ? storage : new KeyedStorage(storage, key);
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

    /** A storage identified by a different position than the block it was found at (see {@link #inventoryKey}). */
    private record KeyedStorage(NetworkStorage inner, BlockPos pos) implements NetworkStorage {
        @Override
        public void forEachStack(Consumer<ItemStack> visitor) {
            inner.forEachStack(visitor);
        }

        @Override
        public ItemStack extract(ItemStack prototype, int amount) {
            return inner.extract(prototype, amount);
        }

        @Override
        public ItemStack insert(ItemStack stack) {
            return inner.insert(stack);
        }
    }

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

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        controllerPos = tag.contains("Controller", Tag.TAG_LONG) ? BlockPos.of(tag.getLong("Controller")) : null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (controllerPos != null) {
            tag.putLong("Controller", controllerPos.asLong());
        }
    }
}
