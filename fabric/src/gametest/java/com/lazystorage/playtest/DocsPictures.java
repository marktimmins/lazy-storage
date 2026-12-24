package com.lazystorage.playtest;

import com.lazystorage.LazyStorage;
import com.lazystorage.block.LazyChestBlock;
import com.lazystorage.block.StorageConnectorBlock;
import com.lazystorage.chest.ChestColor;
import com.lazystorage.chest.FrontIcon;
import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.client.ClientConfig;
import com.lazystorage.client.ControllerScreen;
import com.lazystorage.client.LazyChestScreen;
import com.lazystorage.client.LazyConfigScreen;
import com.lazystorage.client.StorageRulesScreen;
import com.lazystorage.config.ServerConfig;
import com.lazystorage.registry.ModRegistry;
import com.lazystorage.routing.FilterEntry;
import com.lazystorage.routing.StorageRole;
import com.lazystorage.routing.StorageRules;
import com.lazystorage.storage.ControllerMenu;
import com.lazystorage.storage.NetworkMember;
import com.lazystorage.storage.StorageControllerBlockEntity;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import static com.lazystorage.playtest.Playtester.LEFT;
import static com.lazystorage.playtest.Playtester.check;

/**
 * Takes every picture on the wiki (SPEC decision 101): a real client builds each scene in a small wooden room, and the
 * picture is cropped to what the page is about. Uses the same hands as the playtests ({@link Playtester}), but proves
 * nothing: a picture here never fails a pull request.
 * <p>
 * Run with {@code ./gradlew :fabric:runClientGameTest -PdocsPictures}, or some scenes with
 * {@code -PdocsPictures=terminal,recipes}. Pictures go to {@code fabric/build/run/clientGameTest/docs-pictures}, named
 * like the files in {@code docs/wiki/images}, and {@code scripts/update_docs_pictures.py} copies the changed ones there.
 * On GitHub the "Docs pictures" workflow does all of it.
 * <p>
 * The room is 11x11 with the player in the middle looking south, so a block's x grows to the <em>left</em> of the picture.
 */
public final class DocsPictures implements FabricClientGameTest {

    private static final Logger LOGGER = LoggerFactory.getLogger("lazystorage-docs");
    /** Set (to nothing for every scene, or to scene names) when this run is for the wiki's pictures. */
    private static final String PROPERTY = "lazystorage.docsPictures";
    private static final int GUI_SCALE = 3;
    private static final int PANEL_WIDTH = 176;
    /** Room for the tabs left of a panel, the buttons above it, and a little background around it all. */
    private static final int TABS = 28;
    private static final int TOP_BUTTONS = 18;
    private static final int MARGIN = 6;

    private final Map<String, Runnable> scenes = new LinkedHashMap<>();
    private Playtester player;
    private Path output;

    static boolean wanted() {
        return System.getProperty(PROPERTY) != null;
    }

    public DocsPictures() {
        scenes.put("chestWall", this::chestWall);
        scenes.put("chestColours", this::chestColours);
        scenes.put("chestUpgrades", this::chestUpgrades);
        scenes.put("chestUpgradeKit", this::chestUpgradeKit);
        scenes.put("chestScreen", this::chestScreen);
        scenes.put("blockInfo", this::blockInfo);
        scenes.put("overflowLamp", this::overflowLamp);
        scenes.put("connector", this::connector);
        scenes.put("linkingWand", this::linkingWand);
        scenes.put("wandWall", this::wandWall);
        scenes.put("locate", this::locate);
        scenes.put("rules", this::rules);
        scenes.put("terminal", this::terminal);
        scenes.put("jei", this::jei);
        scenes.put("smelterBank", this::smelterBank);
        scenes.put("smelterScreens", this::smelterScreens);
        scenes.put("settings", this::settings);
        scenes.put("recipes", this::recipes);
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!wanted()) {
            return;
        }
        List<String> only = Arrays.stream(System.getProperty(PROPERTY).split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        check(scenes.keySet().containsAll(only), "Unknown scene in " + only + ", pick from " + scenes.keySet());
        output = FabricLoader.getInstance().getGameDir().resolve("docs-pictures");
        List<String> failures = new ArrayList<>();
        context.runOnClient(client -> {
            client.options.guiScale().set(GUI_SCALE);
            client.options.glintSpeed().set(0.0); // the wand's shimmer would differ in every picture
            client.options.bobView().set(false);
        });
        try (TestSingleplayerContext world = context.worldBuilder()
                .adjustSettings(settings -> settings.getGameRules().set(GameRules.RANDOM_TICK_SPEED, 0, null)).create()) {
            world.getConnection().waitForChunksRender();
            player = new Playtester(context, world);
            player.runCommand("gamemode creative @a"); // no hearts and hunger over the hotbar
            scenes.forEach((name, scene) -> {
                if (!only.isEmpty() && !only.contains(name)) {
                    return;
                }
                try {
                    room();
                    scene.run();
                    LOGGER.info("[docs] DONE {}", name);
                } catch (AssertionError | RuntimeException e) {
                    LOGGER.error("[docs] FAIL {}", name, e);
                    failures.add(name + ": " + e.getMessage());
                    context.takeScreenshot("FAILED_docs_" + name);
                }
            });
            room();
        }
        if (!failures.isEmpty()) {
            throw new AssertionError(failures.size() + " scene(s) failed:\n  " + String.join("\n  ", failures));
        }
    }

    // ---- the chest --------------------------------------------------------------------------------------------

    /** A wall of labelled, coloured chests around a controller. */
    private void chestWall() {
        Object[][] chests = {
                {"Nether", ChestColor.PINK, Items.NETHERRACK}, {"Plants & Seeds", ChestColor.BROWN, Items.WHEAT_SEEDS},
                {"Stone", ChestColor.RED, Items.COBBLESTONE}, {"Weapons", ChestColor.ORANGE, Items.IRON_SWORD},
                {"Slabs", ChestColor.YELLOW, Items.STONE_SLAB}, {"Concrete", ChestColor.LIME, Items.CONCRETE.pick(DyeColor.RED)},
                {"Other", ChestColor.CYAN, Items.MINECART},
                {"Building Blocks", ChestColor.BROWN, Items.BRICKS}, {"Wood", ChestColor.RED, Items.OAK_LOG},
                {"Tools", ChestColor.ORANGE, Items.IRON_PICKAXE}, {"Overflow", ChestColor.YELLOW, Items.ENDER_CHEST},
                {"Food", ChestColor.LIME, Items.BREAD}, {"Enchanting", ChestColor.CYAN, Items.ENCHANTED_BOOK},
                {"Potions", ChestColor.PURPLE, Items.POTION},
                {"Ingots & Gems", ChestColor.RED, Items.IRON_INGOT}, {"End", ChestColor.ORANGE, Items.END_STONE},
                {"Armour", ChestColor.YELLOW, Items.IRON_CHESTPLATE}, null,
                {"Mob Drops", ChestColor.CYAN, Items.BONE}, {"Ores & Raw", ChestColor.PURPLE, Items.RAW_IRON},
                {"Redstone", ChestColor.BLACK, Items.REDSTONE}};
        for (int i = 0; i < chests.length; i++) {
            BlockPos pos = player.at(3 - i % 7, 2 - i / 7, 5);
            if (chests[i] == null) {
                player.setBlock(pos, ModRegistry.STORAGE_CONTROLLER);
            } else {
                chest(pos, (ChestColor) chests[i][1], 0, (String) chests[i][0], (Item) chests[i][2]);
            }
        }
        stand(0.5, 1.7, 0, 1);
        picture("chest-wall");
    }

    private void chestColours() {
        List<ChestColor> colours = Arrays.stream(ChestColor.values()).filter(colour -> colour != ChestColor.NONE).toList();
        for (int i = 0; i < colours.size(); i++) {
            chest(player.at(4 - i % 8, 1 - i / 8, 5), colours.get(i), 0, null, null);
        }
        stand(1.0, 1.4, 0, 10);
        picture("chest-colours");
    }

    /** One chest per stack upgrade tier, wood to netherite. */
    private void chestUpgrades() {
        String[] names = {"Wood", "Iron", "Gold", "Diamond", "Netherite"};
        for (int tier = 0; tier < ServerConfig.STACK_TIERS; tier++) {
            chest(player.at(2 - tier, 0, 4), ChestColor.NONE, tier, names[tier],
                    tier == 0 ? Items.CHEST : ModRegistry.STACK_UPGRADES[tier]);
        }
        stand(0.5, 1.7, 0, 25);
        picture("chest-upgrades");
    }

    /** The same chest before and after a Chest Upgrade Kit, side by side. */
    private void chestUpgradeKit() {
        BlockPos pos = player.at(0, 0, 3);
        player.setBlock(pos, Blocks.CHEST);
        player.give(0, new ItemStack(ModRegistry.CHEST_UPGRADE_KIT));
        hud(true);
        stand(0.5, 0.5, 0, 22);
        BufferedImage before = shoot(70, false);
        player.sneakUseOn(pos, new ItemStack(ModRegistry.CHEST_UPGRADE_KIT));
        check(player.onServer((level, p) -> level.getBlockState(pos).is(ModRegistry.LAZY_CHEST)), "the kit upgraded the chest");
        stand(0.5, 0.5, 0, 22);
        BufferedImage after = shoot(70, false);
        int half = 230 * GUI_SCALE;
        int left = (before.getWidth() - half) / 2;
        int gap = 2 * GUI_SCALE;
        BufferedImage both = new BufferedImage(half * 2 + gap, before.getHeight(), BufferedImage.TYPE_INT_RGB);
        both.getGraphics().drawImage(before.getSubimage(left, 0, half, before.getHeight()), 0, 0, null);
        both.getGraphics().drawImage(after.getSubimage(left, 0, half, after.getHeight()), half + gap, 0, null);
        save("chest-upgrade-kit", both);
    }

    /** A big, full chest, and its front icon picker. */
    private void chestScreen() {
        BlockPos pos = player.at(0, 0, 3);
        chest(pos, ChestColor.NONE, 4, null, null);
        player.onChest(pos, chest -> {
            while (chest.pearls() < 8) {
                chest.addPearl();
            }
            return true;
        });
        fill(pos, stack(Items.DIAMOND, 1024), stack(Items.EMERALD, 247), stack(Items.LAPIS_LAZULI, 853), stack(Items.QUARTZ, 121),
                stack(Items.AMETHYST_SHARD, 385), stack(Items.REDSTONE, 964), stack(Items.IRON_INGOT, 713), stack(Items.COPPER_INGOT, 566),
                stack(Items.GOLD_INGOT, 503), stack(Items.NETHERITE_INGOT, 12), stack(Items.ENDER_PEARL, 176), stack(Items.ARROW, 512),
                stack(Items.BREAD, 64), stack(Items.GOLDEN_APPLE, 9), stack(Items.COOKED_BEEF, 192), stack(Items.WATER_BUCKET, 3),
                stack(Items.LAVA_BUCKET, 2), stack(Items.BOW, 5), stack(Items.IRON_SWORD, 14), stack(Items.DIAMOND_SWORD, 2),
                stack(Items.DIAMOND_PICKAXE, 3), stack(Items.DIAMOND_AXE, 1), stack(Items.DIAMOND_SHOVEL, 1), stack(Items.DIAMOND_HELMET, 1),
                stack(Items.DIAMOND_CHESTPLATE, 1), stack(Items.DIAMOND_LEGGINGS, 1), stack(Items.DIAMOND_BOOTS, 1), stack(Items.SADDLE, 4),
                stack(Items.OAK_LOG, 640), stack(Items.COBBLESTONE, 1024), stack(Items.TRIDENT, 1));
        openChest(pos);
        chestPicture("chest-screen");

        player.clickPanel(-13, 63, LEFT);
        player.input.typeChars("dia");
        chestPicture("front-icon-picker");
    }

    /** What Jade shows when looking at a chest. */
    private void blockInfo() {
        BlockPos controller = player.at(0, 0, -3); // behind the camera
        BlockPos pos = player.at(0, 0, 3);
        player.setBlock(controller, ModRegistry.STORAGE_CONTROLLER);
        chest(pos, ChestColor.CYAN, 2, null, null);
        rules(pos, filtered("%lazystorage:ingots_gems", "minecraft:diamond"));
        fill(pos, stack(Items.IRON_INGOT, 245), stack(Items.DIAMOND, 64), stack(Items.GOLD_INGOT, 64));
        link(controller, pos);
        hud(true);
        stand(0.5, 0.2, 0, 22);
        BufferedImage all = shoot(70, false);
        save("block-info", all.getSubimage(all.getWidth() / 5, 0, all.getWidth() * 3 / 5, all.getHeight() * 7 / 10));
    }

    // ---- the network in the world -----------------------------------------------------------------------------

    /** A comparator on an Overflow chest lights a lamp as soon as something lands in it. */
    private void overflowLamp() {
        BlockPos pos = player.at(1, 0, 4);
        chest(pos, ChestColor.YELLOW, 0, "Overflow", Items.ENDER_CHEST);
        rules(pos, StorageRules.DEFAULT.withRole(StorageRole.OVERFLOW));
        setState(player.at(0, 0, 4), Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.EAST));
        setState(player.at(-1, 0, 4), Blocks.REDSTONE_LAMP.defaultBlockState());
        fill(pos, stack(Items.COBBLESTONE, 640));
        player.waitFor(() -> player.onServer((level, p) -> level.getBlockState(player.at(-1, 0, 4)).getValue(RedstoneLampBlock.LIT)),
                "the lamp to light up");
        stand(0.5, 1.9, 0, 30);
        picture("overflow-lamp");
    }

    private void connector() {
        BlockPos controller = player.at(2, 0, 3);
        BlockPos connector = player.at(0, 0, 3);
        player.setBlock(controller, ModRegistry.STORAGE_CONTROLLER);
        connector(connector, Direction.WEST, Blocks.BARREL.defaultBlockState());
        link(controller, connector);
        hud(true);
        stand(0.5, 0.6, 0, 25);
        picture("connector");
    }

    /** The outlines while holding a wand. */
    private void linkingWand() {
        BlockPos controller = player.at(2, 0, 4);
        BlockPos connector = player.at(0, 0, 4);
        BlockPos chest = player.at(-3, 0, 4);
        player.setBlock(controller, ModRegistry.STORAGE_CONTROLLER);
        connector(connector, Direction.WEST, Blocks.CHEST.defaultBlockState());
        chest(chest, ChestColor.NONE, 0, null, null);
        link(controller, connector, chest);
        player.useOn(controller, new ItemStack(ModRegistry.LINKING_WAND));
        hud(true);
        stand(0.5, 0.5, 0, 17);
        picture("linking-wand");
    }

    /** One sneak + right-click links the whole wall. */
    private void wandWall() {
        BlockPos controller = player.at(3, 0, 4);
        player.setBlock(controller, ModRegistry.STORAGE_CONTROLLER);
        Object[][] chests = {{"Building", Items.BRICKS}, {"Ingots & Gems", Items.DIAMOND}, {"Redstone", Items.REDSTONE}, {"Food", Items.BREAD},
                {"Tools", Items.IRON_PICKAXE}, {"Weapons", Items.IRON_SWORD}, {"Wood", Items.OAK_LOG}, {"Overflow", Items.ENDER_CHEST}};
        for (int i = 0; i < chests.length; i++) {
            BlockPos pos = player.at(1 - i % 4, 1 - i / 4, 4);
            chest(pos, ChestColor.NONE, 0, (String) chests[i][0], (Item) chests[i][1]);
            player.onServer((level, p) -> {
                ((NetworkMember) level.getBlockEntity(pos)).setPlacerId(p.getUUID()); // the wand only spreads through your own
                return null;
            });
        }
        player.useOn(controller, new ItemStack(ModRegistry.LINKING_WAND));
        ItemStack wand = player.onServer((level, p) -> p.getInventory().getItem(0).copy());
        hud(true);
        player.sneakUseOn(player.at(0, 1, 4), wand);
        checkLinks(controller, chests.length);
        stand(0.5, 0.3, 0, 8);
        save("wand-wall-link", shoot(15, false)); // while the message still shows
    }

    /** Locate: the storage's outline through the wall, and its position in chat. */
    private void locate() {
        BlockPos controller = player.at(-1, 0, 3);
        BlockPos hidden = player.at(1, 0, 9);
        player.setBlock(controller, ModRegistry.STORAGE_CONTROLLER);
        chest(hidden, ChestColor.NONE, 0, "Lost Property", null);
        link(controller, hidden);
        openTerminal(controller, 3);
        player.waitUntil(client -> ((ControllerMenu) client.player.containerMenu).clientMembers().size() == 1, "the chest in the Chest Manager");
        hud(true);
        player.context.runOnClient(client -> client.gui.hud.getChat().clearMessages(false));
        player.clickPanel(162, 26, LEFT);
        player.waitUntil(client -> client.gui.screen() == null, "the terminal to close");
        player.context.runOnClient(client -> client.player.absSnapRotationTo(0, 15)); // a command would add to the chat
        // The outline pulses: always take it at its brightest.
        shootWhen(client -> Math.sin(client.level.getGameTime() * 0.4) > 0.98, "locate");
        setState(hidden, Blocks.AIR.defaultBlockState());
    }

    // ---- rules ------------------------------------------------------------------------------------------------

    private void rules() {
        BlockPos controller = player.at(-2, 0, 3);
        BlockPos pos = player.at(0, 0, 3);
        player.setBlock(controller, ModRegistry.STORAGE_CONTROLLER);
        chest(pos, ChestColor.NONE, 0, "Favourite Things", null);
        link(controller, pos);
        fill(pos, stack(Items.BUCKET, 16));
        Item bed = Items.BED.pick(DyeColor.BROWN);
        ItemStack book = player.onServer((level, p) -> mending(level, new ItemStack(Items.ENCHANTED_BOOK)));
        rules(pos, filtered("minecraft:bucket", "%lazystorage:ores").withAutoName(false).withAutoSort(true)
                .withFilterAdded(FilterEntry.exact(book))
                .withFilterAdded(new FilterEntry("#minecraft:beds", java.util.Optional.of(bed))));
        openRules(pos);
        rulesPicture("rules-editor");

        player.clickPanel(16 + 3 * 18, 132, LEFT); // the bed's filter
        rulesPicture("filter-options");
        player.input.pressKey(InputConstants.KEY_ESCAPE);

        player.clickPanel(16 + 4 * 18, 132, LEFT); // the free slot
        player.input.typeChars("diamond");
        rulesPicture("rules-item-picker");
        player.input.pressKey(InputConstants.KEY_ESCAPE);

        player.clickWidget("lazystorage.gui.rules.category");
        rulesPicture("rules-categories");
        player.input.pressKey(InputConstants.KEY_ESCAPE);
        player.closeScreen();

        player.onChest(pos, chest -> {
            chest.setLabel(Component.literal("Slabs"));
            chest.setFrontIcon(FrontIcon.pin(new ItemStack(Items.STONE_SLAB)));
            chest.setRules(StorageRules.DEFAULT.withRole(StorageRole.FILTERED).withAutoName(false));
            return null;
        });
        openRules(pos);
        player.clickWidget("lazystorage.gui.rules.add");
        player.input.typeChars("*slab*");
        player.input.pressKey(InputConstants.KEY_RETURN);
        player.sync();
        player.movePanel(16, 132);
        panelPicture("rules-name-filter", TABS, MARGIN, PANEL_WIDTH + MARGIN, MARGIN);
    }

    // ---- the terminal -----------------------------------------------------------------------------------------

    /**
     * The network the terminal's pictures show: eight storages around a controller, one of each kind the pages talk about.
     */
    private BlockPos network() {
        BlockPos controller = player.at(0, 0, 4);
        BlockPos ingots = player.at(2, 1, 4);
        BlockPos redstone = player.at(1, 1, 4);
        BlockPos food = player.at(0, 1, 4);
        BlockPos tools = player.at(-1, 1, 4);
        BlockPos overflow = player.at(-2, 1, 4);
        BlockPos keepsakes = player.at(2, 0, 4);
        BlockPos general = player.at(1, 0, 4);
        BlockPos connector = player.at(-1, 0, 4);
        player.setBlock(controller, ModRegistry.STORAGE_CONTROLLER);
        chest(ingots, ChestColor.CYAN, 3, null, null);
        chest(redstone, ChestColor.RED, 2, null, null);
        chest(food, ChestColor.LIME, 1, null, null);
        chest(tools, ChestColor.ORANGE, 0, null, null);
        chest(overflow, ChestColor.YELLOW, 1, "Overflow", null);
        chest(keepsakes, ChestColor.PURPLE, 0, "Keepsakes", null);
        chest(general, ChestColor.NONE, 1, "General", null);
        connector(connector, Direction.WEST, Blocks.BARREL.defaultBlockState());
        rules(ingots, filtered("%lazystorage:ingots_gems"));
        rules(redstone, filtered("%lazystorage:redstone"));
        rules(food, filtered("%lazystorage:food"));
        rules(tools, filtered("%lazystorage:tools"));
        rules(overflow, StorageRules.DEFAULT.withRole(StorageRole.OVERFLOW));
        rules(keepsakes, StorageRules.DEFAULT.withRole(StorageRole.MANUAL));
        fill(ingots, stack(Items.DIAMOND, 97), stack(Items.IRON_INGOT, 1290), stack(Items.GOLD_INGOT, 318), stack(Items.EMERALD, 45),
                stack(Items.COPPER_INGOT, 512));
        fill(redstone, stack(Items.REDSTONE, 1728), stack(Items.REPEATER, 64), stack(Items.PISTON, 48), stack(Items.HOPPER, 22),
                stack(Items.REDSTONE_TORCH, 64));
        fill(food, stack(Items.BREAD, 128), stack(Items.GOLDEN_CARROT, 96), stack(Items.COOKED_BEEF, 64), stack(Items.CAKE, 2));
        fill(tools, stack(Items.DIAMOND_PICKAXE, 1), stack(Items.DIAMOND_AXE, 1), stack(Items.DIAMOND_SHOVEL, 1), stack(Items.BUCKET, 16));
        fill(overflow, stack(Items.IRON_INGOT, 320));
        fill(general, stack(Items.OAK_LOG, 192), stack(Items.COBBLESTONE, 128), stack(Items.GLASS, 64), stack(Items.DIAMOND_BOOTS, 1));
        ItemStack[] enchanted = player.onServer((level, p) -> new ItemStack[]{mending(level, new ItemStack(Items.ENCHANTED_BOOK)),
                mending(level, new ItemStack(Items.DIAMOND_SWORD)), mending(level, new ItemStack(Items.ELYTRA))});
        fill(keepsakes, enchanted);
        player.onServer((level, p) -> {
            BaseContainerBlockEntity barrel = (BaseContainerBlockEntity) level.getBlockEntity(player.at(-2, 0, 4));
            barrel.setItem(0, stack(Items.BONE, 40));
            barrel.setItem(1, stack(Items.STRING, 31));
            barrel.setItem(2, stack(Items.GUNPOWDER, 17));
            return null;
        });
        link(controller, ingots, redstone, food, tools, overflow, connector, general, keepsakes);
        checkLinks(controller, 8);
        return controller;
    }

    private void terminal() {
        BlockPos controller = network();
        player.context.runOnClient(client -> { // whatever was opened before, start with every section collapsed
            ClientConfig.setSectionsCollapsed(false);
            ClientConfig.setSectionsCollapsed(true);
        });
        try {
            openTerminal(controller, 0);
            player.waitUntil(client -> !((ControllerMenu) client.player.containerMenu).clientContents().isEmpty(), "items in the terminal");
            leaveSearchBox();
            toggleItemList(); // the tooltip reaches over it
            player.movePanel(PANEL_WIDTH - 4 - 6, -6);
            panelPicture("sort-all", TABS, TOP_BUTTONS, 390, MARGIN);
            toggleItemList();

            player.clickPanel(80, 9, LEFT);
            player.input.typeChars("mending");
            terminalPicture("terminal-search");
            player.clickPanel(80, 9, Playtester.RIGHT);

            player.clickTab(1);
            waitForSections();
            terminalPicture("terminal-collapsed");
            toggleSection("Food");
            terminalPicture("terminal-by-category");
            player.clickTab(2);
            waitForSections();
            toggleSection("Ingots & Gems");
            terminalPicture("terminal-by-chest");
            player.clickTab(3);
            player.waitUntil(client -> ((ControllerMenu) client.player.containerMenu).clientMembers().size() == 8, "the Chest Manager's rows");
            terminalPicture("chest-manager");
            player.clickTab(0);

            // Diamond leggings in the grid, with the recipe book beside it.
            player.onServer((level, p) -> {
                for (int cell : new int[]{0, 1, 2, 3, 5, 6, 8}) {
                    ((ControllerMenu) p.containerMenu).craftSlots().setItem(cell, new ItemStack(Items.DIAMOND));
                }
                return null;
            });
            player.runCommand("recipe give @a *");
            player.clickPanel(ControllerMenu.PANEL_LEFT + 36, 133, LEFT);
            check(player.isRecipeBookOpen(), "the recipe book opens");
            player.clickPanel(player.panelWidth() - RecipeBookComponent.IMAGE_WIDTH + 123, 20, LEFT); // only what can be crafted
            away();
            panelPicture("terminal", TABS, TOP_BUTTONS, player.panelWidth() + MARGIN, MARGIN);
            player.clickPanel(ControllerMenu.PANEL_LEFT + 36, 133, LEFT);
        } finally {
            player.context.runOnClient(client -> ClientConfig.setSectionsCollapsed(false));
        }
    }

    /** JEI's recipe for something in the terminal, with its "+" button. */
    private void jei() {
        BlockPos controller = network();
        openTerminal(controller, 0);
        leaveSearchBox();
        player.hoverTerminalItem(Items.DIAMOND_BOOTS);
        player.input.pressKey(InputConstants.KEY_R);
        player.waitUntil(client -> client.gui.screen() != null && !(client.gui.screen() instanceof ControllerScreen), "JEI's recipes to open");
        away();
        // JEI's screen isn't one of ours: these numbers were found by looking at the picture.
        save("terminal-crafting-jei", crop(shoot(25, false), 194, 20, 231, 130));
    }

    /** Clicks an empty cell of the terminal, so keys don't go to the search box. */
    private void leaveSearchBox() {
        player.clickPanel(16 + 8 * 18, 26 + 8 * 18, LEFT);
    }

    /** Hides or shows JEI's item list (Ctrl + O). */
    private void toggleItemList() {
        player.input.holdControl();
        player.input.pressKey(InputConstants.KEY_O);
        player.input.releaseControl();
    }

    // ---- smelters ---------------------------------------------------------------------------------------------

    private void smelterBank() {
        freeze(); // or the furnaces go out: they have nothing to burn
        for (int i = 0; i < 6; i++) {
            int x = 3 - i;
            boolean furnaceBelow = i % 2 == 1;
            BlockPos furnace = player.at(x, furnaceBelow ? 0 : 1, 4);
            BlockPos connector = player.at(x, furnaceBelow ? 1 : 0, 4);
            setState(furnace, lit(furnaceBelow ? Blocks.FURNACE : Blocks.BLAST_FURNACE));
            setState(connector, ModRegistry.STORAGE_CONNECTOR.defaultBlockState()
                    .setValue(StorageConnectorBlock.FACING, furnaceBelow ? Direction.EAST : Direction.WEST));
        }
        stand(1.0, 1.1, 0, 10);
        picture("smelter-bank");
    }

    private void smelterScreens() {
        freeze(); // so "Cooking 62%" says the same every time
        BlockPos controller = player.at(-1, 0, 3);
        player.setBlock(controller, ModRegistry.STORAGE_CONTROLLER);
        BlockPos[] smelters = new BlockPos[4];
        for (int i = 0; i < smelters.length; i++) {
            smelters[i] = player.at(3 - i, 1, 4);
            boolean blast = i % 2 == 1;
            boolean cooking = i < 2;
            BlockState furnace = (blast ? Blocks.BLAST_FURNACE : Blocks.FURNACE).defaultBlockState().setValue(AbstractFurnaceBlock.LIT, cooking);
            setState(smelters[i].below(), furnace);
            setState(smelters[i], ModRegistry.STORAGE_CONNECTOR.defaultBlockState().setValue(StorageConnectorBlock.FACING, Direction.DOWN));
            rules(smelters[i], filtered("%lazystorage:smeltable").withAutoName(false));
            label(smelters[i], (blast ? "Blast Furnace " : "Furnace ") + (i / 2 + 1));
        }
        smelt(smelters[0].below(), stack(Items.BEEF, 8), stack(Items.COAL, 1), 124);
        smelt(smelters[1].below(), stack(Items.RAW_IRON, 16), stack(Items.COAL, 2), 35);
        link(controller, smelters);
        BlockPos general = player.at(-2, 0, 4);
        chest(general, ChestColor.NONE, 3, null, null);
        fill(general, stack(Items.IRON_INGOT, 617), stack(Items.COOKED_BEEF, 88), stack(Items.OAK_LOG, 256));
        link(controller, general);
        openTerminal(controller, 4);
        player.waitUntil(client -> ((ControllerMenu) client.player.containerMenu).clientMembers().size() == 5, "the smelters");
        terminalPicture("smelters-tab");
        player.closeScreen();

        // The first blast furnace runs out of coal.
        setState(smelters[1].below(), Blocks.BLAST_FURNACE.defaultBlockState());
        smelt(smelters[1].below(), stack(Items.RAW_IRON, 16), ItemStack.EMPTY, 0);
        openTerminal(controller, 4);
        player.waitUntil(client -> ((ControllerMenu) client.player.containerMenu).clientMembers().size() == 5, "the smelters");
        terminalPicture("smelters-out-of-fuel");
        player.closeScreen();

        player.useEmptyHandedOn(smelters[2]);
        player.expectScreen(StorageRulesScreen.class);
        player.movePanel(16, 132);
        panelPicture("smelter-rules", MARGIN, MARGIN, PANEL_WIDTH + MARGIN, MARGIN);
    }

    private void smelt(BlockPos pos, ItemStack input, ItemStack fuel, int progress) {
        player.onServer((level, p) -> {
            AbstractFurnaceBlockEntity furnace = (AbstractFurnaceBlockEntity) level.getBlockEntity(pos);
            furnace.setItem(0, input);
            furnace.setItem(1, fuel);
            furnace.cookingTimer = progress;
            return null;
        });
    }

    private static BlockState lit(Block furnace) {
        return furnace.defaultBlockState().setValue(AbstractFurnaceBlock.LIT, true);
    }

    // ---- settings and recipes ---------------------------------------------------------------------------------

    private void settings() {
        player.context.setScreen(() -> new LazyConfigScreen(null));
        player.expectScreen(LazyConfigScreen.class);
        away();
        BufferedImage all = shoot(25, false);
        int width = 370 * GUI_SCALE;
        save("settings", all.getSubimage((all.getWidth() - width) / 2, 0, width, all.getHeight()));
    }

    /** Every recipe the mod adds, read from the game. */
    private void recipes() {
        String[] items = {"lazy_chest", "chest_upgrade_kit", "storage_controller", "storage_connector", "linking_wand", "range_upgrade",
                "iron_stack_upgrade", "gold_stack_upgrade", "diamond_stack_upgrade", "netherite_stack_upgrade"};
        for (String item : items) {
            RecipeDisplay recipe = player.onServer((level, p) -> level.recipeAccess()
                    .byKey(ResourceKey.create(Registries.RECIPE, LazyStorage.id(item)))
                    .orElseThrow(() -> new AssertionError("No recipe called " + item)).value().display().getFirst());
            player.context.setScreen(() -> new RecipePicture(recipe));
            player.expectScreen(RecipePicture.class);
            away();
            int[] area = player.context.computeOnClient(client -> {
                RecipePicture screen = (RecipePicture) client.gui.screen();
                return new int[]{screen.left(), screen.top(), screen.panelWidth(), screen.panelHeight()};
            });
            save("recipes/" + item.replace('_', '-'), crop(shoot(5, false), area[0], area[1], area[2], area[3]));
        }
        player.context.setScreen(() -> null);
    }

    // ---- building scenes --------------------------------------------------------------------------------------

    /** An empty, well-lit wooden room without the HUD, with the player in the middle. */
    private void room() {
        player.runCommand("tick unfreeze");
        hud(false);
        player.reset();
        player.onServer((level, p) -> {
            for (BlockPos pos : BlockPos.betweenClosed(player.at(-6, -1, -6), player.at(6, 7, 6))) {
                int x = Math.abs(pos.getX() - player.at(0, 0, 0).getX());
                int z = Math.abs(pos.getZ() - player.at(0, 0, 0).getZ());
                boolean floor = pos.getY() < player.at(0, 0, 0).getY();
                if (floor || x == 6 || z == 6) {
                    level.setBlockAndUpdate(pos, (floor ? Blocks.SPRUCE_PLANKS : Blocks.OAK_PLANKS).defaultBlockState());
                }
            }
            for (int x = -4; x <= 4; x += 4) {
                level.setBlockAndUpdate(player.at(x, 4, 2), Blocks.LIGHT.defaultBlockState()); // can't be seen
            }
            return null;
        });
        player.sync();
        player.context.waitTicks(5); // the chunks redraw
    }

    /** Where the picture is taken from: {@code x} and {@code z} like {@link Playtester#at}, but in fractions of a block. */
    private void stand(double x, double z, float yaw, float pitch) {
        BlockPos middle = player.at(0, 0, 0);
        player.runCommand(String.format(Locale.ROOT, "tp @a %.2f %d %.2f %.1f %.1f", middle.getX() + x, middle.getY(), middle.getZ() + z, yaw, pitch));
        player.sync();
    }

    private void freeze() {
        player.runCommand("tick freeze");
        player.sync();
    }

    private void hud(boolean shown) {
        player.context.runOnClient(client -> {
            if (client.gui.hud.isHidden() == shown) {
                client.gui.hud.toggle();
            }
        });
    }

    /** The mouse in the corner, so nothing on the screen is highlighted. */
    private void away() {
        player.moveMouse(0, 0);
    }

    private void setState(BlockPos pos, BlockState state) {
        player.onServer((level, p) -> level.setBlockAndUpdate(pos, state));
        player.sync();
    }

    private void chest(BlockPos pos, ChestColor colour, int tier, String label, Item icon) {
        setState(pos, ModRegistry.LAZY_CHEST.defaultBlockState().setValue(LazyChestBlock.COLOR, colour));
        player.onChest(pos, chest -> {
            if (tier > 0) {
                chest.applyStackTier(tier);
            }
            if (label != null) {
                chest.setLabel(Component.literal(label));
            }
            if (icon != null) {
                chest.setFrontIcon(FrontIcon.pin(new ItemStack(icon)));
            }
            return null;
        });
    }

    /** A connector and, on the side it faces, the block it connects. */
    private void connector(BlockPos pos, Direction facing, BlockState connected) {
        setState(pos.relative(facing), connected);
        setState(pos, ModRegistry.STORAGE_CONNECTOR.defaultBlockState().setValue(StorageConnectorBlock.FACING, facing));
    }

    private void onMember(BlockPos pos, Consumer<NetworkMember> action) {
        player.onServer((level, p) -> {
            action.accept((NetworkMember) level.getBlockEntity(pos));
            return null;
        });
    }

    private void rules(BlockPos pos, StorageRules rules) {
        onMember(pos, member -> member.setRules(rules));
    }

    private void label(BlockPos pos, String label) {
        onMember(pos, member -> member.setLabel(Component.literal(label)));
    }

    private static StorageRules filtered(String... filters) {
        StorageRules rules = StorageRules.DEFAULT.withRole(StorageRole.FILTERED);
        for (String filter : filters) {
            rules = rules.withFilterAdded(FilterEntry.parse(filter));
        }
        return rules;
    }

    private void link(BlockPos controller, BlockPos... storages) {
        player.onController(controller, c -> {
            for (BlockPos pos : storages) {
                c.link((NetworkMember) c.getLevel().getBlockEntity(pos));
            }
            return null;
        });
    }

    private void checkLinks(BlockPos controller, int count) {
        int links = player.onController(controller, StorageControllerBlockEntity::linkCount);
        check(links == count, links + " storages linked instead of " + count);
    }

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }

    private static ItemStack mending(ServerLevel level, ItemStack stack) {
        stack.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING), 1);
        return stack;
    }

    /** Puts stacks of any size in a chest, each in the next free slots. */
    private void fill(BlockPos pos, ItemStack... stacks) {
        player.onChest(pos, chest -> {
            int group = 0;
            for (ItemStack stack : stacks) {
                ItemStack rest = stack.copy();
                while (!rest.isEmpty()) {
                    check(group < chest.visibleSlots(), "everything fits in the chest");
                    rest = chest.insertIntoGroup(group++, rest);
                }
            }
            return null;
        });
        player.sync();
    }

    private void openChest(BlockPos pos) {
        player.useEmptyHandedOn(pos);
        player.expectScreen(LazyChestScreen.class);
    }

    private void openRules(BlockPos pos) {
        openChest(pos);
        player.clickTab(1);
        player.expectScreen(StorageRulesScreen.class);
    }

    private void openTerminal(BlockPos controller, int tab) {
        player.useEmptyHandedOn(controller);
        player.expectScreen(ControllerScreen.class);
        if (!player.isTabOpen(tab)) {
            player.clickTab(tab); // the game remembers the last tab
        }
    }

    private void waitForSections() {
        player.waitUntil(client -> !((ControllerMenu) client.player.containerMenu).clientGroups().isEmpty(), "the sections");
    }

    /** Clicks a section's header, when every section is collapsed. */
    private void toggleSection(String name) {
        int row = player.context.computeOnClient(client -> ((ControllerMenu) client.player.containerMenu).clientGroups().stream()
                .map(group -> group.name().getString()).sorted(Comparator.comparing((String s) -> s.toLowerCase(Locale.ROOT))).toList().indexOf(name));
        check(row >= 0, "a section called " + name);
        player.clickPanel(60, 26 + row * 18, LEFT);
    }

    // ---- taking pictures --------------------------------------------------------------------------------------

    /** The whole window. */
    private void picture(String name) {
        save(name, shoot(player.context.computeOnClient(client -> client.gui.screen() == null) ? 70 : 25, false));
    }

    private void chestPicture(String name) {
        away();
        panelPicture(name, TABS, TOP_BUTTONS, PANEL_WIDTH + 14 + MARGIN, MARGIN);
    }

    private void rulesPicture(String name) {
        away();
        panelPicture(name, TABS, MARGIN, PANEL_WIDTH + MARGIN, MARGIN);
    }

    private void terminalPicture(String name) {
        away();
        panelPicture(name, TABS, TOP_BUTTONS, ControllerMenu.PANEL_LEFT + ControllerMenu.PANEL_WIDTH + MARGIN, MARGIN);
    }

    /** The open screen's panel: up to {@code right} pixels from its left edge, and this much around the other sides. */
    private void panelPicture(String name, int left, int above, int right, int below) {
        BufferedImage all = shoot(25, false);
        int[] corner = player.corner();
        save(name, crop(all, corner[0] - left, corner[1] - above, left + right, above + player.panelHeight() + below));
    }

    /** Cuts out an area given in GUI pixels, as far as it's inside the window. */
    private static BufferedImage crop(BufferedImage all, int x, int y, int width, int height) {
        int left = Math.max(0, x * GUI_SCALE);
        int top = Math.max(0, y * GUI_SCALE);
        int right = Math.min(all.getWidth(), (x + width) * GUI_SCALE);
        int bottom = Math.min(all.getHeight(), (y + height) * GUI_SCALE);
        return all.getSubimage(left, top, right - left, bottom - top);
    }

    private BufferedImage shoot(int ticks, boolean keepChat) {
        BufferedImage[] shot = new BufferedImage[1];
        player.whenStill(ticks, keepChat, () -> shot[0] = capture());
        return shot[0];
    }

    /** Takes the picture at the first moment {@code moment} is true, leaving the chat alone. */
    private void shootWhen(java.util.function.Predicate<net.minecraft.client.Minecraft> moment, String name) {
        player.whenStill(20, true, () -> {
            player.waitUntil(moment, "the right moment");
            save(name, capture());
        });
    }

    private BufferedImage capture() {
        Path file = player.context.takeScreenshot(TestScreenshotOptions.of("latest").disableCounterPrefix()
                .withDestinationDir(output.resolveSibling("docs-pictures-raw")));
        try {
            return ImageIO.read(file.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void save(String name, BufferedImage picture) {
        Path file = output.resolve(name + ".png");
        try {
            Files.createDirectories(file.getParent());
            BufferedImage plain = new BufferedImage(picture.getWidth(), picture.getHeight(), BufferedImage.TYPE_INT_RGB);
            plain.getGraphics().drawImage(picture, 0, 0, null);
            ImageIO.write(plain, "png", file.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
