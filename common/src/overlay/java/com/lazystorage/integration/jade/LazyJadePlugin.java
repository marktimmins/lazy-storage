package com.lazystorage.integration.jade;

import com.lazystorage.LazyStorage;
import com.lazystorage.block.LazyChestBlock;
import com.lazystorage.block.StorageConnectorBlock;
import com.lazystorage.block.StorageControllerBlock;
import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.integration.BlockInfo;
import com.lazystorage.storage.StorageConnectorBlockEntity;
import com.lazystorage.storage.StorageControllerBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

/**
 * Jade tooltips for Lazy Storage blocks (lines from {@link BlockInfo}). Found by the annotation on NeoForge and the
 * {@code jade} entrypoint on Fabric. Compiled by each loader from {@code common/src/overlay}.
 */
@WailaPlugin
public class LazyJadePlugin implements IWailaPlugin {

    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(ServerData.INSTANCE, LazyChestBlockEntity.class);
        registration.registerBlockDataProvider(ServerData.INSTANCE, StorageControllerBlockEntity.class);
        registration.registerBlockDataProvider(ServerData.INSTANCE, StorageConnectorBlockEntity.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(Tooltip.INSTANCE, LazyChestBlock.class);
        registration.registerBlockComponent(Tooltip.INSTANCE, StorageControllerBlock.class);
        registration.registerBlockComponent(Tooltip.INSTANCE, StorageConnectorBlock.class);
    }

    private static final Identifier UID = LazyStorage.id("info");

    /**
     * Draws the lines on the client. Since Minecraft 1.21.6 Jade refuses a data provider that also draws (it crashes
     * the game at startup), so the two halves are separate providers sharing one id, like Jade's own.
     */
    private enum Tooltip implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            BlockInfo.lines(accessor.getServerData()).forEach(tooltip::add);
        }

        @Override
        public Identifier getUid() {
            return UID;
        }
    }

    /** Collects the block's data on the server. */
    private enum ServerData implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            BlockInfo.write(accessor.getBlockEntity(), data);
        }

        @Override
        public Identifier getUid() {
            return UID;
        }
    }
}
