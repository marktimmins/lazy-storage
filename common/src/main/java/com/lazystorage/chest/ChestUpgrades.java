package com.lazystorage.chest;

import com.lazystorage.config.ServerConfig;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Upgrades and settings that travel with a Lazy Chest when it is broken and re-placed
 * (item data component {@code lazystorage:chest_upgrades}).
 *
 * @param pearls    ender pearls applied; each adds {@link ServerConfig#slotsPerPearl()} visible slots
 * @param stackTier stack upgrade tier (0 = none); see {@link ServerConfig#multiplier}
 * @param sortRule  {@link SortRule} ordinal
 */
public record ChestUpgrades(int pearls, int stackTier, int sortRule) {

    public static final int BASE_SLOTS = 27;
    /**
     * The most pearls a chest can ever hold, whatever the config: a chest saved with more items than the current
     * settings allow grows past the configured max to keep them (up to this), and the client menu is sized for it.
     */
    public static final int HARD_MAX_PEARLS = ServerConfig.MAX_PEARLS_LIMIT * ServerConfig.MAX_ROWS_PER_PEARL;
    public static final int HARD_MAX_VISIBLE_SLOTS = BASE_SLOTS + HARD_MAX_PEARLS * 9;

    public static final ChestUpgrades DEFAULT = new ChestUpgrades(0, 0, 0);

    public static final Codec<ChestUpgrades> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, HARD_MAX_PEARLS).optionalFieldOf("pearls", 0).forGetter(ChestUpgrades::pearls),
            Codec.intRange(0, ServerConfig.STACK_TIERS - 1).optionalFieldOf("stack_tier", 0).forGetter(ChestUpgrades::stackTier),
            Codec.INT.optionalFieldOf("sort_rule", 0).forGetter(ChestUpgrades::sortRule)
    ).apply(i, ChestUpgrades::new));

    public static final StreamCodec<ByteBuf, ChestUpgrades> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ChestUpgrades::pearls,
            ByteBufCodecs.VAR_INT, ChestUpgrades::stackTier,
            ByteBufCodecs.VAR_INT, ChestUpgrades::sortRule,
            ChestUpgrades::new);

    /** Visible slots with this many pearls (one or more full rows each, so the grid never has a part-filled row). */
    public static int visibleSlots(int pearls) {
        return Math.min(HARD_MAX_VISIBLE_SLOTS, BASE_SLOTS + pearls * ServerConfig.slotsPerPearl());
    }

    /** Visible slots of a chest with the configured max of pearls (SPEC.md 11.2 A: 243 by default). */
    public static int maxVisibleSlots() {
        return visibleSlots(ServerConfig.maxPearls());
    }

    public int visibleSlots() {
        return visibleSlots(pearls);
    }

    public boolean isDefault() {
        return pearls == 0 && stackTier == 0 && sortRule == 0;
    }
}
