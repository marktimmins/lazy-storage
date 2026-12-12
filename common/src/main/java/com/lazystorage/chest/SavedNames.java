package com.lazystorage.chest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.world.level.storage.ValueInput;
import org.jetbrains.annotations.Nullable;

/**
 * Reads a text component saved by a block entity. Saves from Minecraft 1.21.1 hold the name as a JSON string; newer
 * ones as a component. A string that looks like JSON is read as the old format first.
 */
public final class SavedNames {

    private SavedNames() {
    }

    @Nullable
    public static Component read(ValueInput input, String key) {
        String legacy = input.getStringOr(key, "");
        if (legacy.startsWith("{") || legacy.startsWith("\"") || legacy.startsWith("[")) {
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
