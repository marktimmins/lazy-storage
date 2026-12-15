package com.lazystorage.chest;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Lazy Chest tint. Stored as a block state property so colour changes re-render automatically and
 * survive breaking via the vanilla {@code copy_state} loot function.
 */
public enum ChestColor implements StringRepresentable {
    NONE(null),
    WHITE(DyeColor.WHITE), ORANGE(DyeColor.ORANGE), MAGENTA(DyeColor.MAGENTA), LIGHT_BLUE(DyeColor.LIGHT_BLUE),
    YELLOW(DyeColor.YELLOW), LIME(DyeColor.LIME), PINK(DyeColor.PINK), GRAY(DyeColor.GRAY),
    LIGHT_GRAY(DyeColor.LIGHT_GRAY), CYAN(DyeColor.CYAN), PURPLE(DyeColor.PURPLE), BLUE(DyeColor.BLUE),
    BROWN(DyeColor.BROWN), GREEN(DyeColor.GREEN), RED(DyeColor.RED), BLACK(DyeColor.BLACK);

    private static final int UNDYED_TINT = 0xFFFFFFFF;

    @Nullable
    private final DyeColor dye;
    @Nullable
    private final TagKey<Item> dyeTag;

    ChestColor(@Nullable DyeColor dye) {
        this.dye = dye;
        this.dyeTag = dye == null ? null
                : TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", "dyes/" + dye.getSerializedName()));
    }

    @Override
    public String getSerializedName() {
        return dye == null ? "none" : dye.getSerializedName();
    }

    /** ARGB tint for block and item colour providers. */
    public int tint() {
        return dye == null ? UNDYED_TINT : dye.getTextureDiffuseColor();
    }

    /**
     * Finds the colour an item would apply: vanilla dyes directly, modded dyes through the
     * {@code c:dyes/<colour>} convention tags. Returns null if the stack is not a dye.
     */
    @Nullable
    public static ChestColor fromDye(ItemStack stack) {
        if (stack.has(net.minecraft.core.component.DataComponents.DYE)) {
            return of(stack.get(net.minecraft.core.component.DataComponents.DYE));
        }
        for (ChestColor color : values()) {
            if (color.dyeTag != null && stack.is(color.dyeTag)) {
                return color;
            }
        }
        return null;
    }

    public static ChestColor of(DyeColor dye) {
        for (ChestColor color : values()) {
            if (color.dye == dye) {
                return color;
            }
        }
        return NONE;
    }
}
