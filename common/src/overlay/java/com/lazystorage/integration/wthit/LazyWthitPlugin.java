package com.lazystorage.integration.wthit;

import com.lazystorage.block.LazyChestBlock;
import com.lazystorage.block.StorageConnectorBlock;
import com.lazystorage.block.StorageControllerBlock;
import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.integration.BlockInfo;
import com.lazystorage.storage.StorageConnectorBlockEntity;
import com.lazystorage.storage.StorageControllerBlockEntity;
import mcp.mobius.waila.api.IBlockAccessor;
import mcp.mobius.waila.api.IBlockComponentProvider;
import mcp.mobius.waila.api.IClientRegistrar;
import mcp.mobius.waila.api.ICommonRegistrar;
import mcp.mobius.waila.api.IDataProvider;
import mcp.mobius.waila.api.IDataWriter;
import mcp.mobius.waila.api.IPluginConfig;
import mcp.mobius.waila.api.IServerAccessor;
import mcp.mobius.waila.api.ITooltip;
import mcp.mobius.waila.api.IWailaClientPlugin;
import mcp.mobius.waila.api.IWailaCommonPlugin;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * WTHIT tooltips for Lazy Storage blocks (lines from {@link BlockInfo}). Declared in {@code waila_plugins.json}.
 * Compiled by each loader from {@code common/src/overlay}.
 */
public final class LazyWthitPlugin {

    private LazyWthitPlugin() {
    }

    /** Server and client: sends the data. */
    public static class Common implements IWailaCommonPlugin, IDataProvider<BlockEntity> {
        @Override
        public void register(ICommonRegistrar registrar) {
            registrar.blockData(this, LazyChestBlockEntity.class);
            registrar.blockData(this, StorageControllerBlockEntity.class);
            registrar.blockData(this, StorageConnectorBlockEntity.class);
        }

        @Override
        public void appendData(IDataWriter data, IServerAccessor<BlockEntity> accessor, IPluginConfig config) {
            BlockInfo.write(accessor.getTarget(), data.raw());
        }
    }

    /** Client: shows the lines. */
    public static class Client implements IWailaClientPlugin, IBlockComponentProvider {
        @Override
        public void register(IClientRegistrar registrar) {
            registrar.body(this, LazyChestBlock.class);
            registrar.body(this, StorageControllerBlock.class);
            registrar.body(this, StorageConnectorBlock.class);
        }

        @Override
        public void appendBody(ITooltip tooltip, IBlockAccessor accessor, IPluginConfig config) {
            BlockInfo.lines(accessor.getData().raw()).forEach(tooltip::addLine);
        }
    }
}
