package com.lazystorage.storage;

import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.registry.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The core of a storage network (SPEC.md 3.1). Holds the positions of the chests linked to it, in link order
 * (which is also the fill order until priorities arrive in M4).
 * <p>
 * Each chest also remembers its controller ({@link LazyChestBlockEntity#controllerPos()}); a link only counts when
 * both sides agree, so a chest re-linked to another controller drops out of this one automatically, even if this
 * controller was unloaded at the time.
 */
public class StorageControllerBlockEntity extends BlockEntity {

    /** Default link range in blocks (same dimension). Range Upgrades arrive in M2b. */
    public static final int BASE_RANGE = 64;

    public enum LinkResult { LINKED, OUT_OF_RANGE }

    private final Set<BlockPos> links = new LinkedHashSet<>();

    public StorageControllerBlockEntity(BlockPos pos, BlockState state) {
        super(ModRegistry.STORAGE_CONTROLLER_BE, pos, state);
    }

    public int range() {
        return BASE_RANGE;
    }

    public boolean inRange(BlockPos pos) {
        return pos.distSqr(worldPosition) <= (double) range() * range();
    }

    public int distanceTo(BlockPos pos) {
        return (int) Math.round(Math.sqrt(pos.distSqr(worldPosition)));
    }

    public boolean isLinked(BlockPos pos) {
        return links.contains(pos);
    }

    public int linkCount() {
        return links.size();
    }

    /** Links a chest, taking it away from any other controller it belonged to. */
    public LinkResult link(LazyChestBlockEntity chest) {
        BlockPos pos = chest.getBlockPos();
        if (!inRange(pos)) {
            return LinkResult.OUT_OF_RANGE;
        }
        BlockPos previous = chest.controllerPos();
        if (previous != null && !previous.equals(worldPosition) && level != null && level.isLoaded(previous)
                && level.getBlockEntity(previous) instanceof StorageControllerBlockEntity old) {
            old.links.remove(pos);
            old.setChanged();
        }
        links.add(pos.immutable());
        chest.setControllerPos(worldPosition);
        setChanged();
        return LinkResult.LINKED;
    }

    public void unlink(BlockPos pos) {
        if (links.remove(pos)) {
            setChanged();
        }
        if (level != null && level.isLoaded(pos) && level.getBlockEntity(pos) instanceof LazyChestBlockEntity chest
                && worldPosition.equals(chest.controllerPos())) {
            chest.setControllerPos(null);
        }
    }

    /**
     * The chests reachable right now. Links whose chunk is loaded but no longer hold a chest belonging to this
     * controller (broken, replaced, or re-linked elsewhere) are pruned. Links in unloaded chunks are kept but
     * skipped: the chest is simply offline until its chunk loads.
     */
    public StorageNetwork network() {
        List<LazyChestBlockEntity> chests = new ArrayList<>();
        List<BlockPos> stale = new ArrayList<>();
        if (level != null) {
            for (BlockPos pos : links) {
                if (!level.isLoaded(pos)) {
                    continue;
                }
                if (level.getBlockEntity(pos) instanceof LazyChestBlockEntity chest && worldPosition.equals(chest.controllerPos())) {
                    chests.add(chest);
                } else {
                    stale.add(pos);
                }
            }
        }
        if (!stale.isEmpty()) {
            stale.forEach(links::remove);
            setChanged();
        }
        return new StorageNetwork(chests);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        links.clear();
        for (long packed : tag.getLongArray("Links")) {
            links.add(BlockPos.of(packed));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLongArray("Links", links.stream().mapToLong(BlockPos::asLong).toArray());
    }
}
