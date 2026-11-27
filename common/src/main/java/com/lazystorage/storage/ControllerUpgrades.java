package com.lazystorage.storage;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Upgrades applied to a Storage Controller. They travel with the controller item when it's broken
 * (item data component {@code lazystorage:controller_upgrades}).
 *
 * @param rangeTier Range Upgrades applied: 0 = 64 blocks, 1 = 128, 2 = 256, 3 = the whole dimension
 */
public record ControllerUpgrades(int rangeTier) {

    /** Link range per tier, in blocks. The last tier means "anywhere in the same dimension". */
    public static final int[] RANGES = {64, 128, 256, Integer.MAX_VALUE};
    public static final int MAX_RANGE_TIER = RANGES.length - 1;

    public static final ControllerUpgrades DEFAULT = new ControllerUpgrades(0);

    public static final Codec<ControllerUpgrades> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, MAX_RANGE_TIER).optionalFieldOf("range_tier", 0).forGetter(ControllerUpgrades::rangeTier)
    ).apply(i, ControllerUpgrades::new));

    public static final StreamCodec<ByteBuf, ControllerUpgrades> STREAM_CODEC =
            ByteBufCodecs.VAR_INT.map(ControllerUpgrades::new, ControllerUpgrades::rangeTier);

    public static int range(int tier) {
        return RANGES[Math.max(0, Math.min(tier, MAX_RANGE_TIER))];
    }

    public static boolean isUnlimited(int tier) {
        return range(tier) == Integer.MAX_VALUE;
    }

    /** "64 blocks" or "whole dimension", for messages and tooltips. */
    public static Component rangeLabel(int tier) {
        return isUnlimited(tier)
                ? Component.translatable("lazystorage.range.unlimited")
                : Component.translatable("lazystorage.range.blocks", range(tier));
    }

    public boolean isDefault() {
        return rangeTier == 0;
    }
}
