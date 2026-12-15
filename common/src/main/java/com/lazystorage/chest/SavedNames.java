package com.lazystorage.chest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.world.level.storage.ValueInput;
import org.jetbrains.annotations.Nullable;

/**
 * Reads a text component saved by a block entity. Saves from Minecraft 1.21.1 (no {@code DataVersion}, see
 * {@link OldSaves}) hold the name as a JSON string; newer ones as a component, where a plain name like
 * {@code [Ores]} is a plain string and must not be read as JSON.
 */
public final class SavedNames {

    private SavedNames() {
    }

    @Nullable
    public static Component read(ValueInput input, String key) {
        String legacy = input.getStringOr(key, "");
        if (OldSaves.isLegacy(input) && (legacy.startsWith("{") || legacy.startsWith("\"") || legacy.startsWith("["))) {
            try {
                var parsed = ComponentSerialization.CODEC.parse(input.lookup().createSerializationContext(JsonOps.INSTANCE),
                        JsonParser.parseString(legacy)).result();
                if (parsed.isPresent()) {
                    return parsed.get();
                }
            } catch (RuntimeException ignored) {
                // not JSON after all: a name that happens to start with a bracket
            }
        }
        return input.read(key, ComponentSerialization.CODEC).orElse(null);
    }
}
