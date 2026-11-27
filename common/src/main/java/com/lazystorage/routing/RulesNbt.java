package com.lazystorage.routing;

import com.lazystorage.LazyStorage;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;

/** Saves {@link StorageRules} in block entity NBT under the key {@code Rules}. */
public final class RulesNbt {

    private static final String KEY = "Rules";

    private RulesNbt() {
    }

    public static StorageRules load(CompoundTag tag, HolderLookup.Provider registries) {
        if (!tag.contains(KEY)) {
            return StorageRules.DEFAULT;
        }
        return StorageRules.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag.get(KEY))
                .resultOrPartial(error -> LazyStorage.LOG.warn("Bad storage rules: {}", error))
                .orElse(StorageRules.DEFAULT);
    }

    public static void save(CompoundTag tag, HolderLookup.Provider registries, StorageRules rules) {
        if (!rules.isDefault()) {
            StorageRules.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), rules)
                    .resultOrPartial(error -> LazyStorage.LOG.warn("Couldn't save storage rules: {}", error))
                    .ifPresent(nbt -> tag.put(KEY, nbt));
        }
    }
}
