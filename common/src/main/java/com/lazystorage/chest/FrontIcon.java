package com.lazystorage.chest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;

/**
 * The item shown on a Lazy Chest's front (SPEC.md 3.3, decision 56). Travels with the chest item as
 * {@code lazystorage:front_icon}.
 *
 * @param mode   auto (most common item inside), pinned (always {@code pinned}) or off
 * @param pinned the pinned item (count 1); empty unless the mode is {@link Mode#PINNED}
 */
public record FrontIcon(Mode mode, ItemStack pinned) {

    public enum Mode implements StringRepresentable {
        AUTO("auto"), PINNED("pinned"), OFF("off");

        public static final Codec<Mode> CODEC = StringRepresentable.fromEnum(Mode::values);

        private final String key;

        Mode(String key) {
            this.key = key;
        }

        @Override
        public String getSerializedName() {
            return key;
        }

        public static Mode byId(int id) {
            Mode[] modes = values();
            return modes[Math.floorMod(id, modes.length)];
        }
    }

    /**
     * A chest's colour and stack tier in one small int, for screens that draw the icon slot like the chest's front
     * (synced as menu data, which only carries 16 bits).
     */
    public static int look(LazyChestBlockEntity chest) {
        net.minecraft.world.level.block.state.BlockState state = chest.getBlockState();
        if (!state.hasProperty(com.lazystorage.block.LazyChestBlock.COLOR)) {
            return 0;
        }
        return state.getValue(com.lazystorage.block.LazyChestBlock.COLOR).ordinal()
                | state.getValue(com.lazystorage.block.LazyChestBlock.TIER) << 8;
    }

    public static ChestColor lookColor(int look) {
        ChestColor[] colors = ChestColor.values();
        return colors[Math.clamp(look & 0xFF, 0, colors.length - 1)];
    }

    public static int lookTier(int look) {
        return (look >> 8) & 0xFF;
    }

    public static final FrontIcon DEFAULT = new FrontIcon(Mode.AUTO, ItemStack.EMPTY);
    public static final FrontIcon OFF = new FrontIcon(Mode.OFF, ItemStack.EMPTY);

    public static final Codec<FrontIcon> CODEC = RecordCodecBuilder.create(i -> i.group(
            Mode.CODEC.optionalFieldOf("mode", Mode.AUTO).forGetter(FrontIcon::mode),
            ItemStack.OPTIONAL_CODEC.optionalFieldOf("item", ItemStack.EMPTY).forGetter(FrontIcon::pinned)
    ).apply(i, FrontIcon::of));

    public static final StreamCodec<RegistryFriendlyByteBuf, FrontIcon> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(Mode::byId, Mode::ordinal), FrontIcon::mode,
            ItemStack.OPTIONAL_STREAM_CODEC, FrontIcon::pinned,
            FrontIcon::of);

    /** Normalises: a pinned icon without an item falls back to auto, and only pinned icons keep an item. */
    public static FrontIcon of(Mode mode, ItemStack pinned) {
        if (mode == Mode.PINNED && pinned.isEmpty()) {
            return DEFAULT;
        }
        // Display-only copy: the icon rides along in every chunk packet (decision 65).
        return new FrontIcon(mode, mode == Mode.PINNED ? IconStacks.forDisplay(pinned) : ItemStack.EMPTY);
    }

    public static FrontIcon pin(ItemStack stack) {
        return of(Mode.PINNED, stack);
    }

    public boolean isDefault() {
        return mode == Mode.AUTO;
    }

    // ItemStack has no value equality, and data components need it (item stacking, change detection).
    @Override
    public boolean equals(Object other) {
        return other instanceof FrontIcon icon && icon.mode == mode && ItemStack.matches(icon.pinned, pinned);
    }

    @Override
    public int hashCode() {
        return 31 * mode.hashCode() + ItemStack.hashItemAndComponents(pinned);
    }
}
