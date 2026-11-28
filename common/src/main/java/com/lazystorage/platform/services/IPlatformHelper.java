package com.lazystorage.platform.services;

import com.lazystorage.storage.NetworkStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.nio.file.Path;
import java.util.function.BiFunction;

public interface IPlatformHelper {

    /**
     * Gets the name of the current platform
     *
     * @return The name of the current platform.
     */
    String getPlatformName();

    /**
     * Checks if a mod with the given id is loaded.
     *
     * @param modId The mod to check if it is loaded.
     * @return True if the mod is loaded, false otherwise.
     */
    boolean isModLoaded(String modId);

    /** A mod's display name ("Create" for {@code create}), or empty if it isn't loaded. */
    java.util.Optional<String> modName(String modId);

    /**
     * Check if the game is currently in a development environment.
     *
     * @return True if in a development environment, false otherwise.
     */
    boolean isDevelopmentEnvironment();

    /**
     * Gets the name of the environment type as a string.
     *
     * @return The name of the environment type.
     */
    default String getEnvironmentName() {

        return isDevelopmentEnvironment() ? "development" : "production";
    }

    /**
     * Creates a creative tab builder appropriate for the current loader.
     */
    CreativeModeTab.Builder creativeTabBuilder();

    /** Builds a menu on the client from the extra int sent when it was opened. */
    @FunctionalInterface
    interface MenuFactory<T extends AbstractContainerMenu> {
        T create(int containerId, Inventory inventory, int openData);
    }

    /**
     * Creates a menu type whose client side receives one int when opened (e.g. the number of visible rows).
     * Vanilla's MenuType constructor is private and has no open-data support, so each loader provides its own.
     * Open such menus with {@link #openMenu}.
     */
    <T extends AbstractContainerMenu> MenuType<T> createMenuType(MenuFactory<T> factory);

    /** Opens a menu created by {@link #createMenuType}, sending {@code openData} to the client. */
    void openMenu(ServerPlayer player, MenuProvider provider, int openData);

    /** Client only: sends a payload to the server. Payloads are registered by each loader's entry point. */
    void sendToServer(CustomPacketPayload payload);

    /** Server only: sends a payload to one player. */
    void sendToPlayer(ServerPlayer player, CustomPacketPayload payload);

    /**
     * The item inventory of the block at {@code pos}, accessed from {@code side}, through the loader's item API
     * (NeoForge item handler capability / Fabric Transfer API). Null if the block has none. Server side only.
     */
    @Nullable
    NetworkStorage findItemStorage(Level level, BlockPos pos, Direction side);

    /** The game's config directory ({@code .minecraft/config}). */
    Path configDir();

    /** Creates a block entity type (vanilla's factory interface is package-private; loaders widen it). */
    <T extends BlockEntity> BlockEntityType<T> createBlockEntityType(BiFunction<BlockPos, BlockState, T> factory, Block... blocks);
}
