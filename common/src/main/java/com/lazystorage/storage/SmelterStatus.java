package com.lazystorage.storage;

import com.lazystorage.routing.StorageRole;
import com.lazystorage.routing.StorageRules;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

/**
 * What a Smelter's furnace is doing, for the terminal's Smelters tab (decision 86). Display copies only.
 *
 * @param progress cooking progress 0-100, or -1 when nothing is cooking
 * @param state    one of the {@code STATE_} constants
 */
public record SmelterStatus(ItemStack input, ItemStack fuel, ItemStack output, int progress, int state) {

    public static final int STATE_NONE = 0;     // not a smelter, or status not asked for
    public static final int STATE_COOKING = 1;
    public static final int STATE_IDLE = 2;     // nothing to cook
    public static final int STATE_NO_FUEL = 3;  // something to cook, but no fuel and not burning
    public static final int STATE_OUTPUT_FULL = 4;
    public static final int STATE_OFF = 5;      // role Manual
    public static final int STATE_CANNOT_COOK = 6; // its input is something this furnace can't cook (put in by hand)

    public static final SmelterStatus EMPTY = new SmelterStatus(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, -1, STATE_NONE);

    public static final StreamCodec<RegistryFriendlyByteBuf, SmelterStatus> STREAM_CODEC = StreamCodec.of(
            (buf, s) -> {
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, s.input);
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, s.fuel);
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, s.output);
                buf.writeVarInt(s.progress + 1);
                buf.writeVarInt(s.state);
            },
            buf -> new SmelterStatus(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                    ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), buf.readVarInt() - 1, buf.readVarInt()));

    /** Reads the furnace. Stacks are copied without their components (display only, and kept small). */
    public static SmelterStatus of(AbstractFurnaceBlockEntity furnace, StorageRules rules) {
        ItemStack input = furnace.getItem(0);
        ItemStack fuel = furnace.getItem(1);
        ItemStack output = furnace.getItem(2);
        boolean lit = furnace.getBlockState().hasProperty(AbstractFurnaceBlock.LIT) && furnace.getBlockState().getValue(AbstractFurnaceBlock.LIT);
        int progress = !input.isEmpty() && furnace.cookingTotalTime > 0
                ? Math.min(100, furnace.cookingProgress * 100 / furnace.cookingTotalTime) : -1;
        int state;
        if (rules.role() == StorageRole.MANUAL) {
            state = STATE_OFF;
        } else if (!output.isEmpty() && output.getCount() >= output.getMaxStackSize()) {
            state = STATE_OUTPUT_FULL;
        } else if (input.isEmpty()) {
            state = STATE_IDLE;
        } else if (!RecipeIndex.canCook(RecipeIndex.typeOf(furnace), input)) {
            state = STATE_CANNOT_COOK;
        } else if (fuel.isEmpty() && !lit) {
            state = STATE_NO_FUEL;
        } else {
            state = STATE_COOKING;
        }
        return new SmelterStatus(display(input), display(fuel), display(output), progress, state);
    }

    private static ItemStack display(ItemStack stack) {
        return stack.isEmpty() ? ItemStack.EMPTY : new ItemStack(stack.getItem(), stack.getCount());
    }

    /** Content equality (ItemStack has none), to skip resending unchanged rows. */
    public boolean same(SmelterStatus other) {
        return progress == other.progress && state == other.state && ItemStack.matches(input, other.input)
                && ItemStack.matches(fuel, other.fuel) && ItemStack.matches(output, other.output);
    }
}
