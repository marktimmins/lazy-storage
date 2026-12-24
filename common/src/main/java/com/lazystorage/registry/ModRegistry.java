package com.lazystorage.registry;

import com.lazystorage.LazyStorage;
import com.lazystorage.block.LazyChestBlock;
import com.lazystorage.block.StorageConnectorBlock;
import com.lazystorage.block.StorageControllerBlock;
import com.lazystorage.chest.ChestUpgrades;
import com.lazystorage.chest.FrontIcon;
import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.chest.LazyChestMenu;
import com.lazystorage.item.ChestUpgradeKitItem;
import com.lazystorage.item.LazyChestItem;
import com.lazystorage.item.LinkingWandItem;
import com.lazystorage.item.RangeUpgradeItem;
import com.lazystorage.item.StackUpgradeItem;
import com.lazystorage.item.StorageControllerItem;
import com.lazystorage.routing.StorageRules;
import com.lazystorage.routing.StorageRulesMenu;
import com.lazystorage.storage.ControllerUpgrades;
import com.lazystorage.platform.Services;
import com.lazystorage.storage.ControllerMenu;
import com.lazystorage.storage.StorageConnectorBlockEntity;
import com.lazystorage.storage.StorageControllerBlockEntity;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Loader-agnostic registration. Objects are created inside the register callbacks (not in static
 * initialisers) because NeoForge only allows block/item construction while its registries are unfrozen.
 * <p>
 * Loaders must call these in order: data components, blocks, items, block entities, menus, creative tabs.
 */
public final class ModRegistry {

    public static DataComponentType<ChestUpgrades> CHEST_UPGRADES;
    /** On a Linking Wand: the controller it links chests to. */
    public static DataComponentType<GlobalPos> LINKED_CONTROLLER;
    public static DataComponentType<ControllerUpgrades> CONTROLLER_UPGRADES;
    public static DataComponentType<StorageRules> STORAGE_RULES;
    public static DataComponentType<FrontIcon> FRONT_ICON;

    public static Block STORAGE_CONTROLLER;
    public static Block LAZY_CHEST;
    public static Block STORAGE_CONNECTOR;

    public static Item LINKING_WAND;
    public static Item CHEST_UPGRADE_KIT;
    public static Item RANGE_UPGRADE;
    /** Stack upgrades by tier: index 1 = iron ... 4 = netherite (index 0 unused). */
    public static final Item[] STACK_UPGRADES = new Item[com.lazystorage.config.ServerConfig.STACK_TIERS];

    public static BlockEntityType<LazyChestBlockEntity> LAZY_CHEST_BE;
    public static BlockEntityType<StorageControllerBlockEntity> STORAGE_CONTROLLER_BE;
    public static BlockEntityType<StorageConnectorBlockEntity> STORAGE_CONNECTOR_BE;

    public static MenuType<LazyChestMenu> LAZY_CHEST_MENU;
    public static MenuType<ControllerMenu> CONTROLLER_MENU;
    public static MenuType<StorageRulesMenu> STORAGE_RULES_MENU;

    private static final List<Item> TAB_ITEMS = new ArrayList<>();

    private ModRegistry() {
    }

    public static void registerDataComponents(BiConsumer<Identifier, DataComponentType<?>> registrar) {
        CHEST_UPGRADES = DataComponentType.<ChestUpgrades>builder()
                .persistent(ChestUpgrades.CODEC)
                .networkSynchronized(ChestUpgrades.STREAM_CODEC)
                .build();
        registrar.accept(LazyStorage.id("chest_upgrades"), CHEST_UPGRADES);
        LINKED_CONTROLLER = DataComponentType.<GlobalPos>builder()
                .persistent(GlobalPos.CODEC)
                .networkSynchronized(GlobalPos.STREAM_CODEC)
                .build();
        registrar.accept(LazyStorage.id("linked_controller"), LINKED_CONTROLLER);
        CONTROLLER_UPGRADES = DataComponentType.<ControllerUpgrades>builder()
                .persistent(ControllerUpgrades.CODEC)
                .networkSynchronized(ControllerUpgrades.STREAM_CODEC)
                .build();
        registrar.accept(LazyStorage.id("controller_upgrades"), CONTROLLER_UPGRADES);
        STORAGE_RULES = DataComponentType.<StorageRules>builder()
                .persistent(StorageRules.CODEC)
                .networkSynchronized(StorageRules.STREAM_CODEC)
                .build();
        registrar.accept(LazyStorage.id("storage_rules"), STORAGE_RULES);
        FRONT_ICON = DataComponentType.<FrontIcon>builder()
                .persistent(FrontIcon.CODEC)
                .networkSynchronized(FrontIcon.STREAM_CODEC)
                .build();
        registrar.accept(LazyStorage.id("front_icon"), FRONT_ICON);
    }

    public static void registerBlocks(BiConsumer<Identifier, Block> registrar) {
        STORAGE_CONTROLLER = block(registrar, "storage_controller", new StorageControllerBlock(
                blockProperties("storage_controller").mapColor(MapColor.METAL).strength(3.5f).sound(BlockSoundSets.METAL)
                        .requiresCorrectToolForDrops()));
        LAZY_CHEST = block(registrar, "lazy_chest", new LazyChestBlock(
                blockProperties("lazy_chest").mapColor(MapColor.WOOD).strength(2.5f).sound(BlockSoundSets.WOOD)));
        STORAGE_CONNECTOR = block(registrar, "storage_connector", new StorageConnectorBlock(
                blockProperties("storage_connector").mapColor(MapColor.METAL).strength(2.0f).sound(BlockSoundSets.METAL)));
    }

    public static void registerItems(BiConsumer<Identifier, Item> registrar) {
        item(registrar, "lazy_chest", new LazyChestItem(LAZY_CHEST, itemProperties("lazy_chest").useBlockDescriptionPrefix()));
        CHEST_UPGRADE_KIT = item(registrar, "chest_upgrade_kit", new ChestUpgradeKitItem(itemProperties("chest_upgrade_kit")));
        item(registrar, "storage_controller", new StorageControllerItem(STORAGE_CONTROLLER, itemProperties("storage_controller").useBlockDescriptionPrefix()));
        blockItem(registrar, "storage_connector", STORAGE_CONNECTOR);
        LINKING_WAND = item(registrar, "linking_wand", new LinkingWandItem(itemProperties("linking_wand").stacksTo(1)));
        RANGE_UPGRADE = item(registrar, "range_upgrade", new RangeUpgradeItem(itemProperties("range_upgrade")));
        String[] tiers = {null, "iron", "gold", "diamond", "netherite"};
        for (int tier = 1; tier < tiers.length; tier++) {
            Item.Properties properties = itemProperties(tiers[tier] + "_stack_upgrade");
            if (tier == 4) {
                properties = properties.fireResistant();
            }
            STACK_UPGRADES[tier] = item(registrar, tiers[tier] + "_stack_upgrade", new StackUpgradeItem(tier, properties));
        }
    }

    public static void registerBlockEntities(BiConsumer<Identifier, BlockEntityType<?>> registrar) {
        LAZY_CHEST_BE = Services.PLATFORM.createBlockEntityType(LazyChestBlockEntity::new, LAZY_CHEST);
        registrar.accept(LazyStorage.id("lazy_chest"), LAZY_CHEST_BE);
        STORAGE_CONTROLLER_BE = Services.PLATFORM.createBlockEntityType(StorageControllerBlockEntity::new, STORAGE_CONTROLLER);
        registrar.accept(LazyStorage.id("storage_controller"), STORAGE_CONTROLLER_BE);
        STORAGE_CONNECTOR_BE = Services.PLATFORM.createBlockEntityType(StorageConnectorBlockEntity::new, STORAGE_CONNECTOR);
        registrar.accept(LazyStorage.id("storage_connector"), STORAGE_CONNECTOR_BE);
    }

    public static void registerMenus(BiConsumer<Identifier, MenuType<?>> registrar) {
        LAZY_CHEST_MENU = Services.PLATFORM.createMenuType(LazyChestMenu::new);
        registrar.accept(LazyStorage.id("lazy_chest"), LAZY_CHEST_MENU);
        CONTROLLER_MENU = Services.PLATFORM.createMenuType(ControllerMenu::new);
        registrar.accept(LazyStorage.id("storage_controller"), CONTROLLER_MENU);
        STORAGE_RULES_MENU = Services.PLATFORM.createMenuType(StorageRulesMenu::new);
        registrar.accept(LazyStorage.id("storage_rules"), STORAGE_RULES_MENU);
    }

    public static void registerCreativeTabs(BiConsumer<Identifier, CreativeModeTab> registrar) {
        registrar.accept(LazyStorage.id("main"), Services.PLATFORM.creativeTabBuilder()
                .title(Component.translatable("itemGroup." + LazyStorage.MOD_ID))
                .icon(() -> new ItemStack(LAZY_CHEST))
                .displayItems((params, output) -> {
                    for (Item item : TAB_ITEMS) {
                        output.accept(item);
                    }
                })
                .build());
    }

    private static Block block(BiConsumer<Identifier, Block> registrar, String name, Block block) {
        registrar.accept(LazyStorage.id(name), block);
        return block;
    }

    private static Item blockItem(BiConsumer<Identifier, Item> registrar, String name, Block block) {
        return item(registrar, name, new BlockItem(block, itemProperties(name).useBlockDescriptionPrefix()));
    }

    /** Since 1.21.2 a block's properties carry its id. */
    private static BlockBehaviour.Properties blockProperties(String name) {
        return BlockBehaviour.Properties.of().setId(net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.BLOCK, LazyStorage.id(name)));
    }

    private static Item.Properties itemProperties(String name) {
        return new Item.Properties().setId(net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.ITEM, LazyStorage.id(name)));
    }

    private static Item item(BiConsumer<Identifier, Item> registrar, String name, Item item) {
        registrar.accept(LazyStorage.id(name), item);
        TAB_ITEMS.add(item);
        return item;
    }
}
