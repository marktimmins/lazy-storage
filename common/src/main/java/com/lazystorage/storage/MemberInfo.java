package com.lazystorage.storage;

import com.lazystorage.block.LazyChestBlock;
import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.registry.ModRegistry;
import com.lazystorage.routing.StorageRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;

/**
 * One row of the controller's Chest Manager: a linked Lazy Chest or Storage Connector.
 *
 * @param usedSlots  slots in use (Lazy Chests only, otherwise -1)
 * @param totalSlots the chest's size (Lazy Chests only, otherwise -1)
 * @param online     false when its chunk isn't loaded; the name and rules are then unknown
 * @param smelter    a Smelter connector (decision 84): not a storage, so it has no place in the fill order
 * @param status     what a Smelter's furnace is doing, when the Smelters tab asked for it (decision 86), else EMPTY
 */
public record MemberInfo(BlockPos pos, ItemStack icon, Component name, StorageRules rules, int usedSlots, int totalSlots,
                         boolean online, boolean smelter, SmelterStatus status) {

    public MemberInfo(BlockPos pos, ItemStack icon, Component name, StorageRules rules, int usedSlots, int totalSlots, boolean online) {
        this(pos, icon, name, rules, usedSlots, totalSlots, online, false, SmelterStatus.EMPTY);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, MemberInfo> STREAM_CODEC = StreamCodec.of(
            (buf, info) -> {
                BlockPos.STREAM_CODEC.encode(buf, info.pos);
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, info.icon);
                ComponentSerialization.STREAM_CODEC.encode(buf, info.name);
                StorageRules.STREAM_CODEC.encode(buf, info.rules);
                buf.writeVarInt(info.usedSlots);
                buf.writeVarInt(info.totalSlots);
                buf.writeBoolean(info.online);
                buf.writeBoolean(info.smelter);
                SmelterStatus.STREAM_CODEC.encode(buf, info.status);
            },
            buf -> new MemberInfo(BlockPos.STREAM_CODEC.decode(buf), ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                    ComponentSerialization.STREAM_CODEC.decode(buf), StorageRules.STREAM_CODEC.decode(buf),
                    buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean(), SmelterStatus.STREAM_CODEC.decode(buf)));
    public static final StreamCodec<RegistryFriendlyByteBuf, List<MemberInfo>> LIST_STREAM_CODEC =
            STREAM_CODEC.apply(ByteBufCodecs.list());

    /** Describes the member at {@code pos}. Call after {@link StorageControllerBlockEntity#network()} pruned stale links. */
    public static MemberInfo of(Level level, BlockPos pos) {
        return of(level, pos, false);
    }

    /** As {@link #of(Level, BlockPos)}; with {@code withStatus}, Smelters also carry their furnace's status. */
    public static MemberInfo of(Level level, BlockPos pos, boolean withStatus) {
        if (!level.isLoaded(pos)) {
            return new MemberInfo(pos, new ItemStack(ModRegistry.LAZY_CHEST),
                    Component.translatable("lazystorage.gui.manager.unloaded"), StorageRules.DEFAULT, -1, -1, false);
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof LazyChestBlockEntity chest) {
            ItemStack icon = new ItemStack(ModRegistry.LAZY_CHEST);
            if (chest.getBlockState().hasProperty(LazyChestBlock.COLOR)) {
                icon.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY
                        .with(LazyChestBlock.COLOR, chest.getBlockState().getValue(LazyChestBlock.COLOR)));
            }
            // Visible slots, as the player sees them (with stack upgrades, several real slots make one).
            return new MemberInfo(pos, icon, chest.displayLabel(), chest.rules().withoutSources(), chest.usedGroups(), chest.visibleSlots(), true);
        }
        if (be instanceof StorageConnectorBlockEntity connector) {
            // Don't load the faced block's chunk just to draw an icon (it can sit across a chunk border).
            Item target = level.isLoaded(connector.targetPos()) ? level.getBlockState(connector.targetPos()).getBlock().asItem() : Items.AIR;
            ItemStack icon = new ItemStack(target == Items.AIR ? ModRegistry.STORAGE_CONNECTOR.asItem() : target);
            var furnace = connector.furnace();
            SmelterStatus status = withStatus && furnace != null ? SmelterStatus.of(furnace, connector.rules()) : SmelterStatus.EMPTY;
            return new MemberInfo(pos, icon, connector.displayLabel(), connector.rules().withoutSources(), -1, -1, true,
                    furnace != null, status);
        }
        return new MemberInfo(pos, ItemStack.EMPTY, Component.literal("?"), StorageRules.DEFAULT, -1, -1, false);
    }

    /** Equality that compares item stacks by content (records use ItemStack's identity equals). */
    public static boolean same(List<MemberInfo> a, List<MemberInfo> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            MemberInfo x = a.get(i);
            MemberInfo y = b.get(i);
            if (!x.pos.equals(y.pos) || !ItemStack.matches(x.icon, y.icon) || !x.name.equals(y.name) || !x.rules.equals(y.rules)
                    || x.usedSlots != y.usedSlots || x.totalSlots != y.totalSlots || x.online != y.online || x.smelter != y.smelter
                    || !x.status.same(y.status)) {
                return false;
            }
        }
        return true;
    }
}
