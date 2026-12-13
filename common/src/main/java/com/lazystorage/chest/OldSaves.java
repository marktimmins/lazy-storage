package com.lazystorage.chest;

import com.lazystorage.LazyStorage;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Upgrading our saves from older Minecraft versions (decision 94). Vanilla's data fixer only upgrades the item lists
 * of block entities and components it knows, so a Lazy Chest saved by 1.21.1 would hand today's codecs old-format
 * stacks: renamed items (chain) fail to load, old enchantment or name formats break the stack. Our block entities
 * therefore save a {@code DataVersion}; one without it came from 1.21.1 (data version 3955), and its stacks go
 * through vanilla's {@code item_stack} fixer before they're read.
 */
public final class OldSaves {

    /** Data version of Minecraft 1.21.1, the only version that saved without a {@code DataVersion}. */
    public static final int MC_1_21_1 = 3955;
    public static final String VERSION_TAG = "DataVersion";

    /**
     * An item stack codec for stacks inside our own components (front icon, exact filters), which also ride on items
     * where we can't know the save's version: a stack that no longer decodes is upgraded from 1.21.1 and tried again,
     * and one that still fails becomes empty rather than breaking the whole component (and the item carrying it).
     */
    public static final Codec<ItemStack> LENIENT_STACK = new Codec<>() {
        @Override
        public <T> DataResult<com.mojang.datafixers.util.Pair<ItemStack, T>> decode(DynamicOps<T> ops, T input) {
            var result = ItemStack.OPTIONAL_CODEC.decode(ops, input);
            if (result.isSuccess()) {
                return result;
            }
            Tag tag = ops.convertTo(NbtOps.INSTANCE, input);
            DynamicOps<Tag> nbt = ops instanceof RegistryOps<T> registryOps ? registryOps.withParent(NbtOps.INSTANCE) : NbtOps.INSTANCE;
            var fixed = ItemStack.OPTIONAL_CODEC.parse(nbt, fixItem(tag, MC_1_21_1)).result();
            if (fixed.isEmpty()) {
                LazyStorage.LOG.warn("Dropped an unreadable item from a saved filter or icon: {}", tag);
            }
            return DataResult.success(com.mojang.datafixers.util.Pair.of(fixed.orElse(ItemStack.EMPTY), ops.empty()));
        }

        @Override
        public <T> DataResult<T> encode(ItemStack stack, DynamicOps<T> ops, T prefix) {
            return ItemStack.OPTIONAL_CODEC.encode(stack, ops, prefix);
        }
    };

    /**
     * An item saved by id inside our own components (filter icons), upgraded like {@link #fixItemId} when the id is no
     * longer known. Use with {@code lenientOptionalFieldOf}: an id that still isn't known fails, and is dropped.
     */
    public static final Codec<Item> ITEM_BY_NAME = Identifier.CODEC.comapFlatMap(
            id -> BuiltInRegistries.ITEM.getOptional(Identifier.parse(fixItemId(id.toString())))
                    .map(DataResult::success)
                    .orElseGet(() -> DataResult.error(() -> "Unknown item: " + id)),
            BuiltInRegistries.ITEM::getKey);

    private OldSaves() {
    }

    public static int current() {
        return SharedConstants.getCurrentVersion().dataVersion().version();
    }

    /** Whether the block entity data predates {@code DataVersion} (a 1.21.1 save). */
    public static boolean isLegacy(ValueInput input) {
        return input.getInt(VERSION_TAG).isEmpty();
    }

    /** The data version the block entity was saved with. */
    public static int version(ValueInput input) {
        return input.getIntOr(VERSION_TAG, MC_1_21_1);
    }

    public static void writeVersion(ValueOutput output) {
        output.putInt(VERSION_TAG, current());
    }

    /** An item stack tag saved by data version {@code from}, in today's format. */
    public static Tag fixItem(Tag tag, int from) {
        int to = current();
        if (from >= to) {
            return tag;
        }
        return DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, tag), from, to).getValue();
    }

    /**
     * An item id saved in our own data (filters, icons): one the registry doesn't know is run through vanilla's
     * item-rename fixes from 1.21.1 ({@code minecraft:chain} became {@code minecraft:iron_chain}). Ids that are known,
     * or still unknown after fixing (a removed mod), come back unchanged.
     */
    public static String fixItemId(String id) {
        Identifier parsed = Identifier.tryParse(id);
        if (parsed == null || BuiltInRegistries.ITEM.containsKey(parsed)) {
            return id;
        }
        Tag fixed = DataFixers.getDataFixer().update(References.ITEM_NAME,
                new Dynamic<>(NbtOps.INSTANCE, (Tag) StringTag.valueOf(parsed.toString())), MC_1_21_1, current()).getValue();
        String upgraded = fixed.asString().orElse(id);
        Identifier result = Identifier.tryParse(upgraded);
        return result != null && BuiltInRegistries.ITEM.containsKey(result) ? upgraded : id;
    }
}
