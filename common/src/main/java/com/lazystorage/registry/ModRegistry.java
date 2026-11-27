package com.lazystorage.registry;

import com.lazystorage.LazyStorage;
import com.lazystorage.block.LazyChestBlock;
import com.lazystorage.block.StorageConnectorBlock;
import com.lazystorage.block.StorageControllerBlock;
import com.lazystorage.item.LinkingWandItem;
import com.lazystorage.platform.Services;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Loader-agnostic registration. Objects are created inside the register callbacks (not in static
 * initialisers) because NeoForge only allows block/item construction while its registries are unfrozen.
 * <p>
 * Order matters: blocks, then items, then creative tabs.
 */
public final class ModRegistry {

    public static Block STORAGE_CONTROLLER;
    public static Block LAZY_CHEST;
    public static Block STORAGE_CONNECTOR;

    public static Item LINKING_WAND;

    private static final List<Item> TAB_ITEMS = new ArrayList<>();

    private ModRegistry() {
    }

    public static void registerBlocks(BiConsumer<ResourceLocation, Block> registrar) {
        STORAGE_CONTROLLER = block(registrar, "storage_controller", new StorageControllerBlock(
                BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f).sound(SoundType.METAL)
                        .requiresCorrectToolForDrops()));
        LAZY_CHEST = block(registrar, "lazy_chest", new LazyChestBlock(
                BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5f).sound(SoundType.WOOD)));
        STORAGE_CONNECTOR = block(registrar, "storage_connector", new StorageConnectorBlock(
                BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0f).sound(SoundType.METAL)));
    }

    public static void registerItems(BiConsumer<ResourceLocation, Item> registrar) {
        blockItem(registrar, "storage_controller", STORAGE_CONTROLLER);
        blockItem(registrar, "lazy_chest", LAZY_CHEST);
        blockItem(registrar, "storage_connector", STORAGE_CONNECTOR);
        LINKING_WAND = item(registrar, "linking_wand", new LinkingWandItem(new Item.Properties().stacksTo(1)));
    }

    public static void registerCreativeTabs(BiConsumer<ResourceLocation, CreativeModeTab> registrar) {
        registrar.accept(LazyStorage.id("main"), Services.PLATFORM.creativeTabBuilder()
                .title(Component.translatable("itemGroup." + LazyStorage.MOD_ID))
                .icon(() -> new ItemStack(LAZY_CHEST))
                .displayItems((params, output) -> TAB_ITEMS.forEach(output::accept))
                .build());
    }

    private static Block block(BiConsumer<ResourceLocation, Block> registrar, String name, Block block) {
        registrar.accept(LazyStorage.id(name), block);
        return block;
    }

    private static Item blockItem(BiConsumer<ResourceLocation, Item> registrar, String name, Block block) {
        return item(registrar, name, new BlockItem(block, new Item.Properties()));
    }

    private static Item item(BiConsumer<ResourceLocation, Item> registrar, String name, Item item) {
        registrar.accept(LazyStorage.id(name), item);
        TAB_ITEMS.add(item);
        return item;
    }
}
