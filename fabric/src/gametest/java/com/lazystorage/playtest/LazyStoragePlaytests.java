package com.lazystorage.playtest;

import com.lazystorage.block.LazyChestBlock;
import com.lazystorage.chest.ChestColor;
import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.chest.LazyChestMenu;
import com.lazystorage.chest.SortRule;
import com.lazystorage.client.ControllerScreen;
import com.lazystorage.client.LazyChestScreen;
import com.lazystorage.client.LazyConfigScreen;
import com.lazystorage.client.StorageRulesScreen;
import com.lazystorage.config.ServerConfig;
import com.lazystorage.registry.ModRegistry;
import com.lazystorage.routing.FilterEntry;
import com.lazystorage.routing.StorageRole;
import com.lazystorage.storage.ControllerMenu;
import com.lazystorage.storage.StorageControllerBlockEntity;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import static com.lazystorage.playtest.Playtester.LEFT;
import static com.lazystorage.playtest.Playtester.RIGHT;
import static com.lazystorage.playtest.Playtester.check;
import static com.lazystorage.playtest.Playtester.checkEqual;

/**
 * Automated playtests: a real client loads a world and clicks through the basic use cases. The GameTests in
 * {@code common/.../test} cover the logic on a server; these cover what only a client can break (screens, tabs, clicks).
 * <p>
 * Run with {@code ./gradlew :fabric:runClientGameTest}, or one playtest with {@code -Pplaytest=chestTabs}. Every playtest
 * runs even if an earlier one failed. Screenshots go to {@code fabric/build/run/clientGameTest/screenshots}; a failed
 * playtest leaves one named {@code FAILED_<name>}.
 */
public final class LazyStoragePlaytests implements FabricClientGameTest {

    private static final Logger LOGGER = LoggerFactory.getLogger("lazystorage-playtest");

    private static final Map<String, Consumer<Playtester>> PLAYTESTS = new LinkedHashMap<>();

    static {
        PLAYTESTS.put("placeBlocks", LazyStoragePlaytests::placeBlocks);
        PLAYTESTS.put("chestLooks", LazyStoragePlaytests::chestLooks);
        PLAYTESTS.put("configScreen", LazyStoragePlaytests::configScreen);
        PLAYTESTS.put("chestTabs", LazyStoragePlaytests::chestTabs);
        PLAYTESTS.put("chestMoveItems", LazyStoragePlaytests::chestMoveItems);
        PLAYTESTS.put("chestSortAndRename", LazyStoragePlaytests::chestSortAndRename);
        PLAYTESTS.put("chestUpgrades", LazyStoragePlaytests::chestUpgrades);
        PLAYTESTS.put("chestScroll", LazyStoragePlaytests::chestScroll);
        PLAYTESTS.put("rulesAddFilter", LazyStoragePlaytests::rulesAddFilter);
        PLAYTESTS.put("rulesRoles", LazyStoragePlaytests::rulesRoles);
        PLAYTESTS.put("rulesTypeFilter", LazyStoragePlaytests::rulesTypeFilter);
        PLAYTESTS.put("connectorRules", LazyStoragePlaytests::connectorRules);
        PLAYTESTS.put("wandLinksChest", LazyStoragePlaytests::wandLinksChest);
        PLAYTESTS.put("terminalMoveItems", LazyStoragePlaytests::terminalMoveItems);
        PLAYTESTS.put("terminalTabs", LazyStoragePlaytests::terminalTabs);
        PLAYTESTS.put("terminalSearch", LazyStoragePlaytests::terminalSearch);
        PLAYTESTS.put("terminalCrafting", LazyStoragePlaytests::terminalCrafting);
        PLAYTESTS.put("terminalRecipeBook", LazyStoragePlaytests::terminalRecipeBook);
        PLAYTESTS.put("terminalDeposit", LazyStoragePlaytests::terminalDeposit);
        PLAYTESTS.put("terminalSortAll", LazyStoragePlaytests::terminalSortAll);
        PLAYTESTS.put("terminalViewOrder", LazyStoragePlaytests::terminalViewOrder);
        PLAYTESTS.put("connectedVanillaChest", LazyStoragePlaytests::connectedVanillaChest);
        PLAYTESTS.put("chestManagerOpensRules", LazyStoragePlaytests::chestManagerOpensRules);
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        if (DocsPictures.wanted()) {
            return; // this run is for the wiki's pictures
        }
        String only = System.getProperty("lazystorage.playtest", "");
        check(only.isEmpty() || PLAYTESTS.containsKey(only), "No playtest called " + only + ", pick one of " + PLAYTESTS.keySet());
        List<String> failures = new ArrayList<>();
        context.runOnClient(client -> {
            client.options.guiScale().set(2); // everything fits
            client.options.glintSpeed().set(0.0); // the wand's shimmer would differ in every screenshot
        });
        // Otherwise grass under a block turns to dirt at random, and shows in the screenshots after it.
        try (TestSingleplayerContext world = context.worldBuilder()
                .adjustSettings(settings -> settings.getGameRules().set(GameRules.RANDOM_TICK_SPEED, 0, null)).create()) {
            world.getConnection().waitForChunksRender();
            Playtester player = new Playtester(context, world);
            PLAYTESTS.forEach((name, playtest) -> {
                if (!only.isEmpty() && !only.equals(name)) {
                    return;
                }
                try {
                    player.reset();
                    playtest.accept(player);
                    LOGGER.info("[playtest] PASS {}", name);
                } catch (AssertionError | RuntimeException e) {
                    LOGGER.error("[playtest] FAIL {}", name, e);
                    failures.add(name + ": " + e.getMessage());
                    context.takeScreenshot("FAILED_" + name);
                }
            });
            player.reset();
        }
        if (!failures.isEmpty()) {
            throw new AssertionError(failures.size() + " playtest(s) failed:\n  " + String.join("\n  ", failures));
        }
    }

    // ---- blocks -----------------------------------------------------------------------------------------------

    /** Every block goes down by hand, and storages touching a controller link themselves. */
    private static void placeBlocks(Playtester player) {
        BlockPos controller = player.at(-1, 0, 3);
        BlockPos chest = player.at(0, 0, 3);
        BlockPos connector = player.at(2, 0, 2);
        player.placeByHand(controller, ModRegistry.STORAGE_CONTROLLER);
        player.placeByHand(chest, ModRegistry.LAZY_CHEST);
        check(player.onController(controller, c -> c.isLinked(chest)), "a chest placed against a controller links itself");

        // Sneaking places the connector against a chest instead of opening it.
        player.setBlock(player.at(2, 0, 3), Blocks.CHEST);
        player.sneakUseOn(player.at(2, 0, 3), new ItemStack(ModRegistry.STORAGE_CONNECTOR));
        check(player.onServer((level, p) -> level.getBlockState(connector).is(ModRegistry.STORAGE_CONNECTOR)),
                "the connector was not placed against the chest");
        player.screenshot("blocks");
    }

    /** Every chest colour and stack tier, and a chest's icon and label. */
    private static void chestLooks(Playtester player) {
        int looks = ChestColor.values().length + ServerConfig.STACK_TIERS;
        player.onServer((level, p) -> {
            for (int i = 0; i < looks; i++) {
                int tier = i - ChestColor.values().length;
                BlockState state = ModRegistry.LAZY_CHEST.defaultBlockState();
                level.setBlockAndUpdate(player.at(i % 9 - 4, i / 9, 5), tier < 0
                        ? state.setValue(LazyChestBlock.COLOR, ChestColor.values()[i])
                        : state.setValue(LazyChestBlock.TIER, tier));
            }
            return null;
        });
        player.sync();
        player.screenshot("chest_colours_and_tiers");

        BlockPos pos = player.at(0, 1, 2);
        player.setBlock(pos, ModRegistry.LAZY_CHEST);
        player.onChest(pos, chest -> {
            chest.setLabel(Component.literal("Gems"));
            return chest.insertIntoGroup(0, new ItemStack(Items.DIAMOND, 7));
        });
        player.sync();
        player.screenshot("chest_front");
    }

    /** The balance settings. */
    private static void configScreen(Playtester player) {
        player.context.setScreen(() -> new LazyConfigScreen(null));
        player.expectScreen(LazyConfigScreen.class);
        player.screenshot("config");
    }

    // ---- Lazy Chest -------------------------------------------------------------------------------------------

    private static BlockPos openChest(Playtester player) {
        BlockPos pos = player.at(0, 0, 3);
        player.setBlock(pos, ModRegistry.LAZY_CHEST);
        openChest(player, pos);
        return pos;
    }

    private static void openChest(Playtester player, BlockPos pos) {
        player.useEmptyHandedOn(pos);
        player.expectScreen(LazyChestScreen.class);
    }

    /** The items and rules tabs switch back and forth (the rules tab did nothing in the first 26.4 playtest). */
    private static void chestTabs(Playtester player) {
        openChest(player);
        check(player.isTabOpen(0), "a chest opens on its items");
        player.screenshot("chest_items_tab");
        for (int round = 0; round < 2; round++) {
            player.clickTab(1);
            player.expectScreen(StorageRulesScreen.class);
            check(player.isTabOpen(1), "the rules tab shows as open");
            player.screenshot("chest_rules_tab");
            player.clickTab(0);
            player.expectScreen(LazyChestScreen.class);
        }
    }

    /** Stacks go in and out by left-click, right-click and shift-click. */
    private static void chestMoveItems(Playtester player) {
        BlockPos pos = openChest(player);
        player.give(9, new ItemStack(Items.COBBLESTONE, 64));

        player.clickSlot(player.inventorySlot(9), LEFT);
        player.expectCarried(Items.COBBLESTONE, 64);
        player.clickSlot(4, LEFT);
        player.expectNothingCarried();
        checkEqual(player.onChest(pos, chest -> chest.groupDisplay(4).getCount()), 64, "cobblestone in the clicked slot");
        player.screenshot("chest_with_items");

        player.clickSlot(4, RIGHT);
        player.expectCarried(Items.COBBLESTONE, 32);
        player.clickSlot(5, RIGHT);
        player.expectCarried(Items.COBBLESTONE, 31);
        player.clickSlot(5, LEFT);
        player.expectNothingCarried();
        checkEqual(player.stored(pos, Items.COBBLESTONE), 64, "cobblestone in the chest");

        player.shiftClickSlot(4);
        checkEqual(player.inInventory(Items.COBBLESTONE), 32, "cobblestone shift-clicked into the inventory");
        checkEqual(player.stored(pos, Items.COBBLESTONE), 32, "cobblestone left in the chest");

        player.give(9, new ItemStack(Items.DIRT, 20));
        player.shiftClickSlot(player.inventorySlot(9));
        checkEqual(player.stored(pos, Items.DIRT), 20, "dirt shift-clicked into the chest");
        checkEqual(player.inInventory(Items.DIRT), 0, "dirt left in the inventory");
    }

    /** The sort button, the sort-rule button, and renaming by clicking the title. */
    private static void chestSortAndRename(Playtester player) {
        BlockPos pos = openChest(player);
        player.onChest(pos, chest -> {
            chest.insertIntoGroup(3, new ItemStack(Items.STONE, 5));
            return chest.insertIntoGroup(8, new ItemStack(Items.APPLE, 5));
        });
        player.sync();
        player.clickPanel(176 - 4 - 6, -6, LEFT);
        check(player.onChest(pos, chest -> chest.groupDisplay(0).is(Items.APPLE) && chest.groupDisplay(1).is(Items.STONE)),
                "the sort button sorts by name");

        player.clickPanel(176 - 4 - 11 - 2 - 18, -6, LEFT);
        checkEqual(player.onChest(pos, chest -> chest.sortRule()), SortRule.NAME.next(), "sort rule");

        player.clickPanel(12, 9, LEFT);
        player.input.typeChars("Ores");
        player.input.pressKey(InputConstants.KEY_RETURN);
        player.sync();
        checkEqual(player.onChest(pos, chest -> chest.label() == null ? "" : chest.label().getString()), "Ores", "label");
        player.screenshot("chest_renamed");
    }

    /** Sneak + right-click applies pearls, stack upgrades and dye. */
    private static void chestUpgrades(Playtester player) {
        BlockPos pos = player.at(0, 0, 3);
        player.setBlock(pos, ModRegistry.LAZY_CHEST);
        int slots = player.onChest(pos, chest -> chest.visibleSlots());

        player.sneakUseOn(pos, new ItemStack(Items.ENDER_PEARL));
        checkEqual(player.onChest(pos, chest -> chest.visibleSlots()), slots + 9, "slots after a pearl");
        player.sneakUseOn(pos, new ItemStack(ModRegistry.STACK_UPGRADES[1]));
        checkEqual(player.onChest(pos, chest -> chest.stackTier()), 1, "stack tier");
        player.sneakUseOn(pos, new ItemStack(Items.DYE.pick(DyeColor.RED)));
        checkEqual(player.onServer((level, p) -> level.getBlockState(pos).getValue(LazyChestBlock.COLOR)),
                ChestColor.fromDye(new ItemStack(Items.DYE.pick(DyeColor.RED))), "colour");
        player.closeScreen();
        player.screenshot("chest_upgraded");

        // An upgraded slot holds more than one stack.
        openChest(player, pos);
        for (int i = 0; i < 2; i++) {
            player.give(9, new ItemStack(Items.COBBLESTONE, 64));
            player.clickSlot(player.inventorySlot(9), LEFT);
            player.expectCarried(Items.COBBLESTONE, 64);
            player.clickSlot(0, LEFT);
            player.expectNothingCarried();
        }
        checkEqual(player.onChest(pos, chest -> chest.groupDisplay(0).getCount()), 128, "cobblestone in one slot");
        player.screenshot("chest_big_stack");
    }

    /** A chest too big for the screen scrolls with the wheel, and clicks land on the row that's showing. */
    private static void chestScroll(Playtester player) {
        BlockPos pos = player.at(0, 0, 3);
        player.setBlock(pos, ModRegistry.LAZY_CHEST);
        player.onChest(pos, chest -> {
            for (int i = 0; i < 5; i++) {
                chest.addPearl();
            }
            return chest.insertIntoGroup(9 * 2, new ItemStack(Items.DIAMOND, 7));
        });
        openChest(player, pos);
        player.movePanel(80, 60);
        player.input.scroll(-1);
        player.context.waitTick();
        player.input.scroll(-1);
        player.sync();
        checkEqual(player.onScreen(screen -> ((LazyChestMenu) screen.getMenu()).scrollRow()), 2, "scrolled rows");
        player.clickSlot(0, LEFT);
        player.expectCarried(Items.DIAMOND, 7);
        player.screenshot("chest_scrolled");
        player.clickSlot(0, LEFT);
        player.expectNothingCarried();
    }

    // ---- rules ------------------------------------------------------------------------------------------------

    /** Make a chest Filtered, then click an item onto the filter grid; the item stays with the player. */
    private static void rulesAddFilter(Playtester player) {
        BlockPos pos = openChest(player);
        player.give(9, new ItemStack(Items.IRON_INGOT, 3));
        player.clickTab(1);
        player.expectScreen(StorageRulesScreen.class);
        player.clickPanel(48, 38, LEFT);
        checkEqual(player.onChest(pos, chest -> chest.rules().role()), StorageRole.FILTERED, "role after one click");

        player.clickSlot(player.inventorySlot(9), LEFT);
        player.expectCarried(Items.IRON_INGOT, 3);
        player.clickPanel(16, 132, LEFT);
        checkEqual(player.onChest(pos, chest -> chest.rules().filters().size()), 1, "filters");
        player.expectCarried(Items.IRON_INGOT, 3);
        player.clickSlot(player.inventorySlot(9), LEFT);
        player.expectNothingCarried();
        player.screenshot("rules_filter");
    }

    /** The role button goes through every role and back round. */
    private static void rulesRoles(Playtester player) {
        BlockPos pos = openChest(player);
        player.clickTab(1);
        player.expectScreen(StorageRulesScreen.class);
        StorageRole role = StorageRole.GENERAL;
        for (int i = 0; i < StorageRole.values().length; i++) {
            checkEqual(player.onChest(pos, chest -> chest.rules().role()), role, "role after " + i + " clicks");
            player.screenshot("rules_role_" + role.name().toLowerCase(Locale.ROOT));
            player.clickPanel(48, 38, LEFT);
            role = role.next();
        }
        checkEqual(player.onChest(pos, chest -> chest.rules().role()), StorageRole.GENERAL, "role after a full round");
    }

    /** A tag typed into the filter box, and the category list. */
    private static void rulesTypeFilter(Playtester player) {
        BlockPos pos = openChest(player);
        player.clickTab(1);
        player.expectScreen(StorageRulesScreen.class);
        player.clickPanel(48, 38, LEFT);
        player.clickWidget("lazystorage.gui.rules.add");
        player.input.typeChars("#minecraft:logs");
        player.input.pressKey(InputConstants.KEY_RETURN);
        player.sync();
        checkEqual(player.onChest(pos, chest -> chest.rules().filters().size()), 1, "filters");
        player.clickWidget("lazystorage.gui.rules.category");
        player.screenshot("rules_category_list");
    }

    /** Right-clicking a connector opens its rules. */
    private static void connectorRules(Playtester player) {
        BlockPos pos = player.at(0, 0, 3);
        player.setBlock(pos, ModRegistry.STORAGE_CONNECTOR);
        player.useEmptyHandedOn(pos);
        player.expectScreen(StorageRulesScreen.class);
        player.screenshot("connector_rules");
    }

    // ---- network ----------------------------------------------------------------------------------------------

    /** The wand: click a controller, then click a chest to link it. */
    private static void wandLinksChest(Playtester player) {
        BlockPos controller = player.at(-1, 0, 3);
        BlockPos chest = player.at(1, 0, 3);
        player.setBlock(controller, ModRegistry.STORAGE_CONTROLLER);
        player.setBlock(chest, ModRegistry.LAZY_CHEST);
        player.useOn(controller, new ItemStack(ModRegistry.LINKING_WAND));
        ItemStack wand = player.onServer((level, p) -> p.getInventory().getItem(0).copy());
        check(wand.has(ModRegistry.LINKED_CONTROLLER), "the wand remembers the controller");
        player.useOn(chest, wand);
        check(player.onController(controller, c -> c.isLinked(chest)), "the wand linked the chest");
        player.screenshot("wand_outlines");
    }

    /** Stacks go in and out of the network through the terminal. */
    private static void terminalMoveItems(Playtester player) {
        BlockPos chest = player.at(1, 0, 3);
        player.openTerminal(new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.DIAMOND, 10));
        player.screenshot("terminal");

        player.clickTerminalItem(Items.COBBLESTONE, LEFT, false, false);
        player.expectCarried(Items.COBBLESTONE, 64);
        checkEqual(player.stored(chest, Items.COBBLESTONE), 0, "cobblestone left in the network");
        player.clickPanel(16 + 8 * 18, 26 + 5 * 18, LEFT); // an empty cell
        player.expectNothingCarried();
        checkEqual(player.stored(chest, Items.COBBLESTONE), 64, "cobblestone stored again");

        player.clickTerminalItem(Items.DIAMOND, RIGHT, false, false);
        player.expectCarried(Items.DIAMOND, 5);
        player.clickPanel(16 + 8 * 18, 26 + 5 * 18, LEFT);
        player.expectNothingCarried();

        player.clickTerminalItem(Items.DIAMOND, LEFT, false, true);
        checkEqual(player.inInventory(Items.DIAMOND), 1, "ctrl + click takes one");
        player.clickTerminalItem(Items.COBBLESTONE, LEFT, true, false);
        checkEqual(player.inInventory(Items.COBBLESTONE), 64, "shift + click takes a stack");

        player.give(9, new ItemStack(Items.DIRT, 20));
        player.shiftClickSlot(player.inventorySlot(9));
        checkEqual(player.stored(chest, Items.DIRT), 20, "shift + click in the inventory stores");
    }

    /** All five tabs open when clicked, with their contents. */
    private static void terminalTabs(Playtester player) {
        player.openTerminal(new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.DIAMOND, 10));
        String[] names = {"items", "categories", "chests", "manager", "smelters"};
        for (int tab : new int[]{1, 2, 3, 4, 0}) {
            player.clickTab(tab);
            check(player.isTabOpen(tab), "clicking the " + names[tab] + " tab opens it");
            if (tab == 1 || tab == 2) {
                player.waitUntil(client -> !((ControllerMenu) client.player.containerMenu).clientGroups().isEmpty(),
                        "sections on the " + names[tab] + " tab");
            } else if (tab == 3) {
                player.waitUntil(client -> ((ControllerMenu) client.player.containerMenu).clientMembers().size() == 1,
                        "the chest in the Chest Manager");
            }
            player.screenshot("terminal_" + names[tab]);
        }
        check(player.terminalShows(Items.DIAMOND), "back on All Items, the items are there");
    }

    /** Typing in the search box narrows the grid. */
    private static void terminalSearch(Playtester player) {
        player.openTerminal(new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.DIAMOND, 10));
        player.clickPanel(80, 9, LEFT);
        player.input.typeChars("diam");
        player.context.waitTick();
        check(player.terminalShows(Items.DIAMOND), "diamonds match");
        check(!player.terminalShows(Items.COBBLESTONE), "cobblestone is hidden");
        player.screenshot("terminal_search");
        player.clickPanel(80, 9, RIGHT);
        check(player.terminalShows(Items.COBBLESTONE), "right-click clears the search");
    }

    /** Sticks from planks in the terminal's crafting grid. */
    private static void terminalCrafting(Playtester player) {
        player.openTerminal(new ItemStack(Items.DIAMOND, 10));
        player.give(9, new ItemStack(Items.OAK_PLANKS, 2));
        player.clickSlot(player.inventorySlot(9), LEFT);
        player.expectCarried(Items.OAK_PLANKS, 2);
        player.clickSlot(ControllerMenu.CRAFT_SLOT_START, RIGHT);
        player.clickSlot(ControllerMenu.CRAFT_SLOT_START + 3, RIGHT);
        player.expectNothingCarried();
        player.waitUntil(client -> client.player.containerMenu.getSlot(ControllerMenu.RESULT_SLOT).getItem().is(Items.STICK),
                "sticks in the result slot");
        player.screenshot("terminal_crafting");
        player.clickSlot(ControllerMenu.RESULT_SLOT, LEFT);
        player.expectCarried(Items.STICK, 4);
    }

    /** The recipe book opens beside the terminal, and closes again. */
    private static void terminalRecipeBook(Playtester player) {
        player.openTerminal(new ItemStack(Items.OAK_PLANKS, 64));
        player.clickPanel(ControllerMenu.PANEL_LEFT + 36, 133, LEFT);
        check(player.isRecipeBookOpen(), "the recipe book opens");
        player.screenshot("terminal_recipe_book");
        player.clickPanel(ControllerMenu.PANEL_LEFT + 36, 133, LEFT);
        check(!player.isRecipeBookOpen(), "the recipe book closes");
    }

    /** Deposit stores the inventory but not the hotbar. */
    private static void terminalDeposit(Playtester player) {
        BlockPos chest = player.at(1, 0, 3);
        player.openTerminal(new ItemStack(Items.DIAMOND, 10));
        player.give(1, new ItemStack(Items.APPLE, 3));
        player.give(9, new ItemStack(Items.DIRT, 20));
        player.give(20, new ItemStack(Items.COBBLESTONE, 30));
        player.clickPanel(176 - 8 - 11 - 1 - 6, player.panelHeight() - 94 + 3, LEFT);
        checkEqual(player.stored(chest, Items.DIRT), 20, "dirt deposited");
        checkEqual(player.stored(chest, Items.COBBLESTONE), 30, "cobblestone deposited");
        checkEqual(player.inInventory(Items.APPLE), 3, "apples left in the hotbar");
    }

    /** Sort All moves items to the chest whose filter wants them. */
    private static void terminalSortAll(Playtester player) {
        BlockPos controller = player.at(-1, 0, 3);
        BlockPos general = player.at(1, 0, 3);
        BlockPos filtered = player.at(2, 0, 3);
        player.setBlock(filtered, ModRegistry.LAZY_CHEST);
        player.openTerminal(new ItemStack(Items.DIAMOND, 10), new ItemStack(Items.DIRT, 5));
        player.onServer((level, p) -> {
            LazyChestBlockEntity chest = (LazyChestBlockEntity) level.getBlockEntity(filtered);
            chest.setRules(chest.rules().withRole(StorageRole.FILTERED).withFilterAdded(FilterEntry.parse("minecraft:diamond")));
            return ((StorageControllerBlockEntity) level.getBlockEntity(controller)).link(chest);
        });
        player.sync();
        player.clickPanel(176 - 4 - 6, -6, LEFT);
        player.waitFor(() -> player.stored(filtered, Items.DIAMOND) == 10, "the diamonds in their own chest");
        checkEqual(player.stored(general, Items.DIAMOND), 0, "diamonds left in the general chest");
        checkEqual(player.stored(general, Items.DIRT), 5, "dirt still in the general chest");
    }

    /** The order button: by name, then by count. */
    private static void terminalViewOrder(Playtester player) {
        player.openTerminal(new ItemStack(Items.APPLE, 1), new ItemStack(Items.STONE, 64), new ItemStack(Items.DIRT, 20));
        checkEqual(player.terminalItem(0), Items.APPLE, "first by name");
        player.clickWidget("lazystorage.view_sort.name");
        checkEqual(player.terminalItem(0), Items.STONE, "first by count");
        player.screenshot("terminal_by_count");
        player.clickWidget("lazystorage.view_sort.count");
        player.clickWidget("lazystorage.view_sort.mod"); // back to the start, for the playtests after this one
        checkEqual(player.terminalItem(0), Items.APPLE, "first by name again");
    }

    /** A vanilla chest joins the network through a connector placed against it, and its items come out. */
    private static void connectedVanillaChest(Playtester player) {
        BlockPos vanilla = player.at(2, 0, 3);
        BlockPos connector = player.at(2, 0, 2);
        BlockPos controller = player.at(2, 1, 2);
        player.setBlock(vanilla, Blocks.CHEST);
        player.setBlock(controller, ModRegistry.STORAGE_CONTROLLER);
        player.onServer((level, p) -> {
            ((ChestBlockEntity) level.getBlockEntity(vanilla)).setItem(0, new ItemStack(Items.EMERALD, 12));
            return null;
        });
        player.sneakUseOn(vanilla, new ItemStack(ModRegistry.STORAGE_CONNECTOR));
        check(player.onController(controller, c -> c.isLinked(connector)), "the connector linked itself");
        player.useEmptyHandedOn(controller);
        player.expectScreen(ControllerScreen.class);
        player.clickTab(0);
        player.clickTerminalItem(Items.EMERALD, LEFT, false, false);
        player.expectCarried(Items.EMERALD, 12);
        check(player.onServer((level, p) -> ((ChestBlockEntity) level.getBlockEntity(vanilla)).isEmpty()),
                "the vanilla chest is empty now");
    }

    /** A row in the Chest Manager opens that chest's rules, and Back returns to the terminal. */
    private static void chestManagerOpensRules(Playtester player) {
        player.openTerminal(new ItemStack(Items.DIAMOND, 10));
        player.clickTab(3);
        player.waitUntil(client -> ((ControllerMenu) client.player.containerMenu).clientMembers().size() == 1,
                "the chest in the Chest Manager");
        player.clickPanel(60, 26, LEFT);
        player.expectScreen(StorageRulesScreen.class);
        player.clickPanel(153, 12, LEFT);
        player.expectScreen(ControllerScreen.class);
        check(player.isTabOpen(3), "Back returns to the Chest Manager");
    }
}
