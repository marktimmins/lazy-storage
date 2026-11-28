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
import net.minecraft.resources.ResourceLocation;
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
        registration.registerBlockDataProvider(Provider.INSTANCE, LazyChestBlockEntity.class);
        registration.registerBlockDataProvider(Provider.INSTANCE, StorageControllerBlockEntity.class);
        registration.registerBlockDataProvider(Provider.INSTANCE, StorageConnectorBlockEntity.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(Provider.INSTANCE, LazyChestBlock.class);
        registration.registerBlockComponent(Provider.INSTANCE, StorageControllerBlock.class);
        registration.registerBlockComponent(Provider.INSTANCE, StorageConnectorBlock.class);
    }

    private enum Provider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
        INSTANCE;

        private static final ResourceLocation UID = LazyStorage.id("info");

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            BlockInfo.lines(accessor.getServerData()).forEach(tooltip::add);
        }

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            BlockInfo.write(accessor.getBlockEntity(), data);
        }

        @Override
        public ResourceLocation getUid() {
            return UID;
        }
    }
}
