package com.lazystorage.test;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.entity.BlockEntity;

/** GameTest helpers (since 1.21.5 the helper's own {@code getBlockEntity} needs the class). */
final class TestBlocks {

    private TestBlocks() {
    }

    /** The block entity at a test-relative position, cast to what the caller expects. */
    @SuppressWarnings("unchecked")
    static <T extends BlockEntity> T be(GameTestHelper helper, BlockPos pos) {
        BlockEntity be = helper.getLevel().getBlockEntity(helper.absolutePos(pos));
        if (be == null) {
            throw helper.assertionException(net.minecraft.network.chat.Component.literal("No block entity at " + pos));
        }
        return (T) be;
    }

    /** Loads a block entity from a saved tag, as the world does. */
    static void load(GameTestHelper helper, BlockEntity be, net.minecraft.nbt.CompoundTag tag) {
        be.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                net.minecraft.util.ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), tag));
    }

    /** An item stack as a saved tag. */
    static net.minecraft.nbt.CompoundTag itemTag(GameTestHelper helper, net.minecraft.world.item.ItemStack stack) {
        return (net.minecraft.nbt.CompoundTag) net.minecraft.world.item.ItemStack.CODEC.encodeStart(
                helper.getLevel().registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), stack)
                .getOrThrow();
    }
}
