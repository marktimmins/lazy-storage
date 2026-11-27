package com.lazystorage.chest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Upgrades and settings that travel with a Lazy Chest when it is broken and re-placed
 * (item data component {@code lazystorage:chest_upgrades}).
 *
 * @param pearls    ender pearls applied; each adds {@link #SLOTS_PER_PEARL} visible slots
 * @param stackTier stack upgrade tier (0 = none); see {@link #STACK_MULTIPLIERS}
 * @param sortRule  {@link SortRule} ordinal
 */
public record ChestUpgrades(int pearls, int stackTier, int sortRule) {

    public static final int BASE_SLOTS = 27;
    /** One full row per pearl, so the chest grid never has a part-filled row. */
    public static final int SLOTS_PER_PEARL = 9;
    /** SPEC.md 11.2 A: 27 + 24 * 9 = 243 visible slots (27 rows). Becomes a server config option later. */
    public static final int MAX_PEARLS = 24;
    public static final int MAX_VISIBLE_SLOTS = BASE_SLOTS + MAX_PEARLS * SLOTS_PER_PEARL;
    /** Virtual stack multipliers by tier (SPEC.md 3.4): none, iron, gold, diamond, netherite. */
    public static final int[] STACK_MULTIPLIERS = {1, 2, 4, 8, 16};

    public static final ChestUpgrades DEFAULT = new ChestUpgrades(0, 0, 0);

    public static final Codec<ChestUpgrades> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, MAX_PEARLS).optionalFieldOf("pearls", 0).forGetter(ChestUpgrades::pearls),
            Codec.intRange(0, STACK_MULTIPLIERS.length - 1).optionalFieldOf("stack_tier", 0).forGetter(ChestUpgrades::stackTier),
            Codec.INT.optionalFieldOf("sort_rule", 0).forGetter(ChestUpgrades::sortRule)
    ).apply(i, ChestUpgrades::new));

    public static final StreamCodec<ByteBuf, ChestUpgrades> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ChestUpgrades::pearls,
            ByteBufCodecs.VAR_INT, ChestUpgrades::stackTier,
            ByteBufCodecs.VAR_INT, ChestUpgrades::sortRule,
            ChestUpgrades::new);

    public static int visibleSlots(int pearls) {
        return BASE_SLOTS + Math.min(pearls, MAX_PEARLS) * SLOTS_PER_PEARL;
    }

    public int visibleSlots() {
        return visibleSlots(pearls);
    }

    public boolean isDefault() {
        return pearls == 0 && stackTier == 0 && sortRule == 0;
    }
}
