package com.lazystorage.routing;

import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Saves {@link StorageRules} in block entity data under the key {@code Rules}. */
public final class RulesNbt {

    private static final String KEY = "Rules";

    private RulesNbt() {
    }

    public static StorageRules load(ValueInput input) {
        return input.read(KEY, StorageRules.CODEC).orElse(StorageRules.DEFAULT);
    }

    public static void save(ValueOutput output, StorageRules rules) {
        if (!rules.isDefault()) {
            output.store(KEY, StorageRules.CODEC, rules);
        }
    }
}
