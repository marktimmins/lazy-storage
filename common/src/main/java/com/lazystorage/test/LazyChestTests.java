package com.lazystorage.test;

import com.lazystorage.block.LazyChestBlock;
import com.lazystorage.chest.ChestColor;
import com.lazystorage.chest.ChestUpgrades;
import com.lazystorage.chest.FrontIcon;
import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.chest.LazyChestInteractions;
import net.minecraft.world.InteractionResult;
import com.lazystorage.chest.LazyChestMenu;
import com.lazystorage.chest.SortRule;
import com.lazystorage.registry.ModRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import com.lazystorage.routing.StorageRules;
import com.lazystorage.routing.StorageRole;
import com.lazystorage.routing.FilterEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Loader-independent GameTest bodies for the Lazy Chest. Each loader has a thin annotated holder that delegates
 * here, because NeoForge and Fabric discover and name GameTests differently. The holders are generated: after
 * adding or renaming a test, re-run {@code python scripts/gen_test_holders.py}.
 * <p>
 * All tests use the empty 3x3x3 {@code lazystorage:empty} structure.
 */
public final class LazyChestTests {

    public static final String EMPTY_TEMPLATE = "empty";
    private static final BlockPos CHEST = new BlockPos(1, 1, 1);

    private LazyChestTests() {
    }

    // ---- capacity -----------------------------------------------------------------------------------------------

    /** Ender pearls add one row (9 slots) each, existing items stay in place, and the cap holds. */
    public static void pearlUpgradesAddSlots(GameTestHelper helper) {
        LazyChestBlockEntity chest = placeChest(helper);
        chest.setItem(26, new ItemStack(Items.DIAMOND, 5));
        helper.assertValueEqual(chest.getContainerSize(), 27, "base slots");

        helper.assertTrue(chest.addPearl(), "first pearl applies");
        helper.assertValueEqual(chest.getContainerSize(), 36, "slots after one pearl");
        helper.assertValueEqual(chest.getItem(26).getCount(), 5, "existing items kept");

        for (int i = 1; i < com.lazystorage.config.ServerConfig.maxPearls(); i++) {
            chest.addPearl();
        }
        helper.assertValueEqual(chest.getContainerSize(), 243, "slots at cap");
        helper.assertFalse(chest.addPearl(), "pearl past the cap is refused");
        helper.succeed();
    }

    /** The screen is only as tall as the chest needs: 27 slots = 3 rows, 36 = 4, big chests cap at 6 and scroll. */
    public static void menuRowsFitChest(GameTestHelper helper) {
        LazyChestBlockEntity chest = placeChest(helper);
        helper.assertValueEqual(LazyChestMenu.viewRowsFor(chest), 3, "27 slots");
        chest.addPearl();
        helper.assertValueEqual(LazyChestMenu.viewRowsFor(chest), 4, "36 slots");
        for (int i = 0; i < 5; i++) {
            chest.addPearl();
        }
        helper.assertValueEqual(LazyChestMenu.viewRowsFor(chest), 6, "81 slots");
        LazyChestMenu menu = new LazyChestMenu(0, helper.makeMockPlayer(GameType.SURVIVAL).getInventory(), chest);
        helper.assertValueEqual(menu.maxScrollRow(), 9 - 6, "scrolls the remaining rows");
        helper.succeed();
    }

    /**
     * 26.4 groups a screen's slots by section, and a group takes clicks anywhere inside the box around its slots. The
     * front icon slot sits left of the panel, under the tabs, so it must not share a section with the chest grid:
     * that box covered the Rules tab and swallowed its clicks (playtest). The tabs are 20x20 at x -22, y 4 and 26
     * (LazyChestScreen), in the same container-relative coordinates as slots.
     */
    public static void slotGroupsClearTheTabs(GameTestHelper helper) {
        LazyChestMenu menu = new LazyChestMenu(0, helper.makeMockPlayer(GameType.SURVIVAL).getInventory(), placeChest(helper));
        java.util.Map<net.minecraft.world.inventory.Slot.Section, int[]> boxes = new java.util.EnumMap<>(net.minecraft.world.inventory.Slot.Section.class);
        for (net.minecraft.world.inventory.Slot slot : menu.slots) {
            // A slot widget is 18x18 around the slot's 16x16 item (SlotWidget).
            int[] box = boxes.computeIfAbsent(slot.getSection(), section -> new int[] {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE});
            box[0] = Math.min(box[0], slot.x - 1);
            box[1] = Math.min(box[1], slot.y - 1);
            box[2] = Math.max(box[2], slot.x + 17);
            box[3] = Math.max(box[3], slot.y + 17);
        }
        int[][] tabs = {{-22, 4, -2, 24}, {-22, 26, -2, 46}};
        boxes.forEach((section, box) -> {
            for (int[] tab : tabs) {
                boolean overlaps = box[0] < tab[2] && tab[0] < box[2] && box[1] < tab[3] && tab[1] < box[3];
                helper.assertFalse(overlaps, "slot group " + section + " covers the tab at y " + tab[1]);
            }
        });
        helper.succeed();
    }

    // ---- persistence ------------------------------------------------------------------------------------------

    /** Items in every slot survive save/load, and contents never ride along on the item form. */
    public static void saveLoadKeepsEverySlot(GameTestHelper helper) {
        LazyChestBlockEntity chest = placeChest(helper);
        for (int i = 0; i < com.lazystorage.config.ServerConfig.maxPearls(); i++) {
            chest.addPearl();
        }
        int last = chest.getContainerSize() - 1;
        chest.setItem(0, new ItemStack(Items.APPLE, 1));
        chest.setItem(200, new ItemStack(Items.GOLD_INGOT, 7));
        chest.setItem(last, new ItemStack(Items.EMERALD, 3));
        CompoundTag saved = chest.saveWithoutMetadata(helper.getLevel().registryAccess());

        LazyChestBlockEntity copy = new LazyChestBlockEntity(chest.getBlockPos(), chest.getBlockState());
        TestBlocks.load(helper, copy, saved);
        helper.assertValueEqual(copy.getContainerSize(), chest.getContainerSize(), "capacity restored");
        assertSlot(helper, copy, 0, Items.APPLE, 1);
        assertSlot(helper, copy, 200, Items.GOLD_INGOT, 7);
        assertSlot(helper, copy, last, Items.EMERALD, 3);

        DataComponentMap components = chest.collectComponents();
        helper.assertFalse(components.has(DataComponents.CONTAINER), "no container component");
        helper.succeed();
    }

    /**
     * A chest saved by Minecraft 1.21.1 (no DataVersion, decision 94) loads with its stacks upgraded: the old
     * enchantment and JSON name formats, a renamed item (chain), the label and a pinned front icon. Saved again, a
     * label that looks like JSON ({@code [Ores]}) stays as it is.
     */
    public static void oldWorldChestUpgrades(GameTestHelper helper) {
        LazyChestBlockEntity chest = placeChest(helper);
        CompoundTag saved = chest.saveWithoutMetadata(helper.getLevel().registryAccess());
        saved.remove(com.lazystorage.chest.OldSaves.VERSION_TAG);

        CompoundTag sword = new CompoundTag();
        sword.putInt("Slot", 0);
        sword.putString("id", "minecraft:diamond_sword");
        sword.putInt("count", 1);
        CompoundTag levels = new CompoundTag();
        levels.putInt("minecraft:mending", 1);
        CompoundTag enchantments = new CompoundTag();
        enchantments.put("levels", levels);
        enchantments.putBoolean("show_in_tooltip", true);
        CompoundTag components = new CompoundTag();
        components.put("minecraft:enchantments", enchantments);
        components.putString("minecraft:custom_name", "{\"text\":\"Bob\"}");
        sword.put("components", components);
        CompoundTag chain = new CompoundTag();
        chain.putInt("Slot", 1);
        chain.putString("id", "minecraft:chain");
        chain.putInt("count", 5);
        ListTag items = new ListTag();
        items.add(sword);
        items.add(chain);
        saved.put("Items", items);
        saved.putString("CustomName", "{\"text\":\"[Ores]\"}");
        CompoundTag icon = (CompoundTag) FrontIcon.CODEC.encodeStart(
                helper.getLevel().registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE),
                FrontIcon.of(FrontIcon.Mode.PINNED, new ItemStack(Items.STONE))).getOrThrow();
        CompoundTag oldIcon = new CompoundTag();
        oldIcon.putString("id", "minecraft:chain");
        oldIcon.putInt("count", 1);
        icon.put("item", oldIcon);
        saved.put("FrontIcon", icon);

        LazyChestBlockEntity copy = new LazyChestBlockEntity(chest.getBlockPos(), chest.getBlockState());
        TestBlocks.load(helper, copy, saved);
        ItemStack loadedSword = copy.getItem(0);
        var mending = helper.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.MENDING);
        helper.assertTrue(loadedSword.is(Items.DIAMOND_SWORD), "the sword survived");
        helper.assertValueEqual(net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(mending, loadedSword), 1,
                "with its Mending");
        helper.assertValueEqual(loadedSword.getHoverName().getString(), "Bob", "and its name");
        assertSlot(helper, copy, 1, Items.IRON_CHAIN, 5);
        helper.assertValueEqual(copy.getCustomName().getString(), "[Ores]", "the label");
        helper.assertTrue(copy.frontIcon().pinned().is(Items.IRON_CHAIN), "the pinned icon, renamed too");

        CompoundTag again = copy.saveWithoutMetadata(helper.getLevel().registryAccess());
        LazyChestBlockEntity reloaded = new LazyChestBlockEntity(chest.getBlockPos(), chest.getBlockState());
        TestBlocks.load(helper, reloaded, again);
        helper.assertValueEqual(reloaded.getCustomName().getString(), "[Ores]", "a [label] isn't read as JSON once saved");
        helper.assertValueEqual(reloaded.getItem(0).getHoverName().getString(), "Bob", "items keep their names");
        assertSlot(helper, reloaded, 1, Items.IRON_CHAIN, 5);

        // Filters made in 1.21.1 name the item by its old id: they follow the rename (icon too).
        var ops = helper.getLevel().registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        CompoundTag oldFilter = new CompoundTag();
        oldFilter.putString("filter", "minecraft:chain");
        oldFilter.putString("icon", "minecraft:chain");
        var filter = com.lazystorage.routing.FilterEntry.CODEC.parse(ops, oldFilter).getOrThrow();
        helper.assertValueEqual(filter.filter(), "minecraft:iron_chain", "item filter renamed");
        helper.assertValueEqual(filter.icon().orElse(null), Items.IRON_CHAIN, "filter icon renamed");
        helper.assertTrue(filter.matches(new ItemStack(Items.IRON_CHAIN)), "old chain filter takes iron chains");
        oldFilter.putString("filter", "=minecraft:chain");
        oldFilter.putString("icon", "lazystorage:no_such_item");
        filter = com.lazystorage.routing.FilterEntry.CODEC.parse(ops, oldFilter).getOrThrow();
        helper.assertValueEqual(filter.filter(), "=minecraft:iron_chain", "exact filter renamed");
        helper.assertTrue(filter.icon().isEmpty(), "an unknown icon is dropped, not the whole filter");
        oldFilter.putString("filter", "#c:chains");
        helper.assertValueEqual(com.lazystorage.routing.FilterEntry.CODEC.parse(ops, oldFilter).getOrThrow().filter(), "#c:chains", "tags untouched");
        helper.succeed();
    }

    /** A save with items beyond the current capacity (e.g. the per-pearl size changed) grows to fit, never deletes. */
    public static void loadGrowsToFitOldSaves(GameTestHelper helper) {
        LazyChestBlockEntity chest = placeChest(helper);
        CompoundTag saved = chest.saveWithoutMetadata(helper.getLevel().registryAccess());
        // Old-format save: 2 pearls (were 10 slots each) with an item in slot 46, stored as vanilla's byte slot.
        saved.putInt("Pearls", 2);
        ListTag items = new ListTag();
        CompoundTag entry = TestBlocks.itemTag(helper, new ItemStack(Items.DIAMOND, 9));
        entry.putByte("Slot", (byte) 46);
        items.add(entry);
        saved.put("Items", items);

        TestBlocks.load(helper, chest, saved);
        helper.assertTrue(chest.getContainerSize() > 46, "grew to fit slot 46");
        assertSlot(helper, chest, 46, Items.DIAMOND, 9);
        helper.succeed();
    }

    // ---- sorting & GUI actions --------------------------------------------------------------------------------

    /** Sorting merges partial stacks and orders by the chest's rule. */
    public static void sortCompactsAndOrders(GameTestHelper helper) {
        LazyChestBlockEntity chest = placeChest(helper);
        chest.setItem(0, new ItemStack(Items.STONE, 10));
        chest.setItem(5, new ItemStack(Items.APPLE, 3));
        chest.setItem(9, new ItemStack(Items.STONE, 60));
        chest.setItem(20, new ItemStack(Items.DIRT, 1));

        helper.assertValueEqual(chest.sortRule(), SortRule.NAME, "default rule");
        chest.sortContents();
        // Name order: Apple, Dirt, Stone (70 = 64 + 6).
        assertSlot(helper, chest, 0, Items.APPLE, 3);
        assertSlot(helper, chest, 1, Items.DIRT, 1);
        assertSlot(helper, chest, 2, Items.STONE, 64);
        assertSlot(helper, chest, 3, Items.STONE, 6);
        helper.assertTrue(chest.getItem(4).isEmpty(), "rest of chest empty after compaction");

        chest.cycleSortRule(); // MOD (all minecraft) then name: same order
        chest.cycleSortRule(); // COUNT: Stone (70) first
        helper.assertValueEqual(chest.sortRule(), SortRule.COUNT, "rule after cycling");
        chest.sortContents();
        assertSlot(helper, chest, 0, Items.STONE, 64);
        assertSlot(helper, chest, 2, Items.APPLE, 3);
        helper.succeed();
    }

    /** Sorting an already sorted chest reports no change. */
    public static void sortReportsWhetherAnythingChanged(GameTestHelper helper) {
        LazyChestBlockEntity chest = placeChest(helper);
        chest.setItem(3, new ItemStack(Items.STONE, 10));
        helper.assertTrue(chest.sortContents(), "first sort moves the stone to slot 0");
        helper.assertTrue(!chest.sortContents(), "second sort changes nothing");
        helper.succeed();
    }

    /** "Keep sorted": the chest re-sorts itself after its contents change. */
    public static void autoSortKeepsChestSorted(GameTestHelper helper) {
        LazyChestBlockEntity chest = placeChest(helper);
        chest.setRules(com.lazystorage.routing.StorageRules.DEFAULT.withAutoSort(true));
        chest.setItem(7, new ItemStack(Items.STONE, 5));
        chest.setItem(2, new ItemStack(Items.APPLE, 3));
        chest.setItem(12, new ItemStack(Items.STONE, 4));
        helper.succeedWhen(() -> {
            assertSlot(helper, chest, 0, Items.APPLE, 3);
            assertSlot(helper, chest, 1, Items.STONE, 9);
            helper.assertTrue(chest.getItem(2).isEmpty(), "compacted");
        });
    }

    /** Renaming from the chest screen trims, labels the chest, and a blank name clears the label. */
    public static void renameFromMenu(GameTestHelper helper) {
        LazyChestBlockEntity chest = placeChest(helper);
        LazyChestMenu menu = new LazyChestMenu(0, helper.makeMockPlayer(GameType.SURVIVAL).getInventory(), chest);
        menu.rename("  Building blocks  ");
        helper.assertValueEqual(chest.getCustomName().getString(), "Building blocks", "label set");
        menu.rename("x".repeat(80));
        helper.assertValueEqual(chest.getCustomName().getString().length(), 50, "label capped at anvil length");
        menu.rename("   ");
        helper.assertTrue(chest.getCustomName() == null, "blank name clears the label");
        helper.succeed();
    }

    // ---- front icon -------------------------------------------------------------------------------------------

    /** Auto mode shows the item with the most items in the chest, and follows changes to the contents. */
    public static void frontIconAutoPicksMostCommon(GameTestHelper helper) {
        LazyChestBlockEntity chest = placeChest(helper);
        chest.setItem(0, new ItemStack(Items.DIRT, 10));
        chest.setItem(1, new ItemStack(Items.STONE, 6));
        chest.setItem(5, new ItemStack(Items.STONE, 6));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(chest.displayIcon().is(Items.STONE), "stone (12) beats dirt (10)"))
                .thenExecute(() -> chest.setItem(2, new ItemStack(Items.DIRT, 5)))
                .thenWaitUntil(() -> helper.assertTrue(chest.displayIcon().is(Items.DIRT), "dirt (15) now leads"))
                .thenExecute(() -> {
                    helper.assertValueEqual(chest.displayIcon().getCount(), 1, "icon is a single item");
                    chest.clearContent();
                })
                .thenWaitUntil(() -> helper.assertTrue(chest.displayIcon().isEmpty(), "empty chest shows nothing"))
                .thenSucceed();
    }

    /** The rules tab shows the same front icon slot (decision 96); other ways into the editor don't change it. */
    public static void frontIconFromRulesTab(GameTestHelper helper) {
        LazyChestBlockEntity chest = placeChest(helper);
        chest.setItem(0, new ItemStack(Items.DIRT, 10));
        chest.refreshIcon();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var menu = new com.lazystorage.routing.StorageRulesMenu(0, player.getInventory(), chest, null,
                com.lazystorage.routing.StorageRulesMenu.ORIGIN_CHEST);
        menu.setCarried(new ItemStack(Items.DIAMOND, 3));
        menu.handleAction(com.lazystorage.routing.StorageRulesMenu.ICON_CLICK, 0, "");
        helper.assertTrue(chest.displayIcon().is(Items.DIAMOND), "left-click holding an item pins it");
        helper.assertValueEqual(menu.getCarried().getCount(), 3, "nothing used up");
        menu.handleAction(com.lazystorage.routing.StorageRulesMenu.ICON_CLICK, 1, "");
        helper.assertValueEqual(chest.frontIcon().mode(), FrontIcon.Mode.AUTO, "right-click: back to auto");
        menu.handleAction(com.lazystorage.routing.StorageRulesMenu.ICON_PICK, BuiltInRegistries.ITEM.getId(Items.EMERALD), "");
        helper.assertTrue(chest.displayIcon().is(Items.EMERALD), "picker pins any item");

        var fromManager = new com.lazystorage.routing.StorageRulesMenu(0, player.getInventory(), chest, null,
                com.lazystorage.routing.StorageRulesMenu.ORIGIN_CONTROLLER);
        fromManager.handleAction(com.lazystorage.routing.StorageRulesMenu.ICON_CLICK, 1, "");
        helper.assertTrue(chest.displayIcon().is(Items.EMERALD), "no icon slot outside the chest's own tab");
        helper.succeed();
    }

    /**
     * The icon slot: clicking with an item pins it without using it up, the picker pins any item, right-click
     * toggles Auto. A pinned icon survives save/load and rides along on the chest item.
     */
    public static void frontIconFromMenu(GameTestHelper helper) {
        LazyChestBlockEntity chest = placeChest(helper);
        chest.setItem(0, new ItemStack(Items.DIRT, 10));
        chest.refreshIcon();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        LazyChestMenu menu = new LazyChestMenu(0, player.getInventory(), chest);
        int icon = menu.iconSlotIndex();
        helper.assertTrue(menu.getSlot(icon).getItem().is(Items.DIRT), "slot shows the auto icon");

        menu.setCarried(new ItemStack(Items.DIAMOND, 3));
        menu.clicked(icon, 0, ContainerInput.PICKUP, player);
        helper.assertValueEqual(chest.frontIcon().mode(), FrontIcon.Mode.PINNED, "pinned");
        helper.assertTrue(chest.displayIcon().is(Items.DIAMOND), "shows the pinned item");
        helper.assertValueEqual(menu.getCarried().getCount(), 3, "nothing used up");
        menu.clicked(icon, 0, ContainerInput.QUICK_MOVE, player);
        helper.assertValueEqual(chest.countItem(Items.DIAMOND), 0, "shift-click never stores the icon");

        CompoundTag saved = chest.saveWithoutMetadata(helper.getLevel().registryAccess());
        LazyChestBlockEntity copy = new LazyChestBlockEntity(chest.getBlockPos(), chest.getBlockState());
        TestBlocks.load(helper, copy, saved);
        helper.assertValueEqual(copy.frontIcon(), chest.frontIcon(), "pinned icon saved");
        helper.assertTrue(copy.displayIcon().is(Items.DIAMOND), "shown icon restored on load");

        menu.clicked(icon, 1, ContainerInput.PICKUP, player);
        helper.assertValueEqual(chest.frontIcon().mode(), FrontIcon.Mode.AUTO, "right-click on a pinned icon: auto");
        helper.assertTrue(chest.displayIcon().is(Items.DIRT), "auto icon back");
        menu.clicked(icon, 1, ContainerInput.PICKUP, player);
        helper.assertValueEqual(chest.frontIcon().mode(), FrontIcon.Mode.OFF, "right-click on auto: off");
        helper.assertTrue(chest.displayIcon().isEmpty(), "off shows nothing");
        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(icon, 0, ContainerInput.PICKUP, player);
        helper.assertValueEqual(chest.frontIcon().mode(), FrontIcon.Mode.OFF, "empty-handed click only opens the picker (client)");
        menu.clicked(icon, 1, ContainerInput.PICKUP, player);
        helper.assertValueEqual(chest.frontIcon().mode(), FrontIcon.Mode.AUTO, "right-click on off: auto");

        menu.clickMenuButton(player, LazyChestMenu.BUTTON_PICK_ICON_BASE + BuiltInRegistries.ITEM.getId(Items.EMERALD));
        helper.assertTrue(chest.displayIcon().is(Items.EMERALD), "picker pins any item");
        chest.clearContent();
        BlockPos abs = helper.absolutePos(CHEST);
        helper.getLevel().destroyBlock(abs, true);
        ItemStack drop = helper.getEntities(net.minecraft.world.entity.EntityTypes.ITEM, CHEST, 2).stream().map(ItemEntity::getItem)
                .filter(s -> s.is(ModRegistry.LAZY_CHEST.asItem())).findFirst().orElse(ItemStack.EMPTY);
        helper.assertValueEqual(drop.get(ModRegistry.FRONT_ICON), FrontIcon.pin(new ItemStack(Items.EMERALD)), "icon kept on the item");
        helper.succeed();
    }

    /**
     * Auto name (decision 57): a Filtered chest with the option on is named after its first filter and its Auto icon
     * shows that filter. A typed name turns it off; blacklists and General chests keep their usual name.
     */
    public static void autoNameFromFilters(GameTestHelper helper) {
        LazyChestBlockEntity chest = placeChest(helper);
        chest.setItem(0, new ItemStack(Items.DIRT, 10));
        chest.rename(Component.literal("Stuff"));
        StorageRules rules = StorageRules.DEFAULT.withFilterAdded(FilterEntry.ofItem(Items.DIAMOND));
        chest.setRules(rules.withAutoName(false));
        helper.assertValueEqual(chest.displayLabel().getString(), "Stuff", "off: the label shows");
        helper.assertTrue(chest.displayIcon().is(Items.DIRT), "auto icon: most common item");

        chest.setRules(rules.withAutoName(true));
        helper.assertValueEqual(chest.displayLabel().getString(), "Diamond", "named after the filter");
        helper.assertTrue(chest.displayIcon().is(Items.DIAMOND), "auto icon follows the filter");
        helper.assertValueEqual(chest.label().getString(), "Stuff", "typed label kept underneath");

        chest.setRules(chest.rules().withFilterAdded(FilterEntry.parse("#minecraft:logs")));
        helper.assertValueEqual(chest.displayLabel().getString(), "Diamond +1", "more filters");
        chest.setRules(new StorageRules(StorageRole.FILTERED, false, List.of(FilterEntry.parse("#minecraft:logs")), 0,
                false, false, false, true));
        helper.assertTrue(chest.displayLabel().getString().contains("Log"), "tag name: " + chest.displayLabel().getString());
        chest.setRules(chest.rules().withBlacklist(true));
        helper.assertValueEqual(chest.displayLabel().getString(), "Stuff", "blacklists aren't named");
        helper.assertTrue(chest.displayIcon().is(Items.DIRT), "and the icon goes back to the most common item");
        chest.setRules(chest.rules().withBlacklist(false));

        LazyChestMenu menu = new LazyChestMenu(0, helper.makeMockPlayer(GameType.SURVIVAL).getInventory(), chest);
        menu.rename("Logs and more");
        helper.assertFalse(chest.rules().autoName(), "typing a name turns auto name off");
        helper.assertValueEqual(chest.displayLabel().getString(), "Logs and more", "typed name shown");
        helper.succeed();
    }

    // ---- world interaction ------------------------------------------------------------------------------------

    /** Items are applied only with sneak + right-click; a plain click leaves them alone (the chest opens instead). */
    public static void sneakClickAppliesItems(GameTestHelper helper) {
        LazyChestBlockEntity chest = placeChest(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos abs = helper.absolutePos(CHEST);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(abs), Direction.NORTH, abs, false);

        ItemStack pearls = new ItemStack(Items.ENDER_PEARL, 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, pearls);
        helper.assertValueEqual(LazyChestInteractions.onUseBlock(player, helper.getLevel(), InteractionHand.MAIN_HAND, hit),
                InteractionResult.PASS, "plain click passes");
        helper.assertValueEqual(chest.getContainerSize(), 27, "no pearl used without sneaking");

        player.setShiftKeyDown(true);
        LazyChestInteractions.onUseBlock(player, helper.getLevel(), InteractionHand.MAIN_HAND, hit);
        helper.assertValueEqual(chest.getContainerSize(), 36, "sneak-click applies a pearl");
        helper.assertValueEqual(pearls.getCount(), 1, "one pearl used");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DYE.pick(net.minecraft.world.item.DyeColor.LIME)));
        LazyChestInteractions.onUseBlock(player, helper.getLevel(), InteractionHand.MAIN_HAND, hit);
        helper.assertValueEqual(stateAt(helper, CHEST).getValue(LazyChestBlock.COLOR), ChestColor.LIME, "dyed");

        ItemStack sponge = new ItemStack(Items.SPONGE);
        player.setItemInHand(InteractionHand.MAIN_HAND, sponge);
        LazyChestInteractions.onUseBlock(player, helper.getLevel(), InteractionHand.MAIN_HAND, hit);
        helper.assertValueEqual(stateAt(helper, CHEST).getValue(LazyChestBlock.COLOR), ChestColor.NONE, "sponge clears colour");
        helper.assertFalse(sponge.isEmpty(), "sponge not used up");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DYE.pick(net.minecraft.world.item.DyeColor.LIME)));
        LazyChestInteractions.onUseBlock(player, helper.getLevel(), InteractionHand.MAIN_HAND, hit);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WET_SPONGE));
        LazyChestInteractions.onUseBlock(player, helper.getLevel(), InteractionHand.MAIN_HAND, hit);
        helper.assertValueEqual(stateAt(helper, CHEST).getValue(LazyChestBlock.COLOR), ChestColor.NONE, "wet sponge clears colour too");

        ItemStack tag = new ItemStack(Items.NAME_TAG);
        tag.set(DataComponents.CUSTOM_NAME, Component.literal("Ores"));
        player.setItemInHand(InteractionHand.MAIN_HAND, tag);
        LazyChestInteractions.onUseBlock(player, helper.getLevel(), InteractionHand.MAIN_HAND, hit);
        helper.assertValueEqual(chest.getCustomName().getString(), "Ores", "named");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        helper.assertValueEqual(LazyChestInteractions.onUseBlock(player, helper.getLevel(), InteractionHand.MAIN_HAND, hit),
                InteractionResult.PASS, "other items are left to vanilla");
        helper.succeed();
    }

    /** Vanilla hoppers can insert into the chest (proves the Container view works for automation). */
    public static void hopperInsertsIntoChest(GameTestHelper helper) {
        LazyChestBlockEntity chest = placeChest(helper);
        BlockPos hopperPos = CHEST.above();
        helper.setBlock(hopperPos, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        HopperBlockEntity hopper = TestBlocks.be(helper, hopperPos);
        hopper.setItem(0, new ItemStack(Items.IRON_INGOT, 3));
        helper.succeedWhen(() -> helper.assertValueEqual(chest.countItem(Items.IRON_INGOT), 3, "iron moved by hopper"));
    }

    /** Breaking spills contents; the dropped chest keeps upgrades, label and colour. */
    public static void breakingKeepsUpgradesAndSpillsContents(GameTestHelper helper) {
        LazyChestBlockEntity chest = placeChest(helper);
        chest.addPearl();
        chest.addPearl();
        chest.rename(Component.literal("Ores"));
        chest.setItem(30, new ItemStack(Items.COBBLESTONE, 32));
        BlockPos abs = helper.absolutePos(CHEST);
        helper.getLevel().setBlock(abs, helper.getLevel().getBlockState(abs).setValue(LazyChestBlock.COLOR, ChestColor.RED), 3);

        helper.getLevel().destroyBlock(abs, true);

        List<ItemEntity> drops = helper.getEntities(net.minecraft.world.entity.EntityTypes.ITEM, CHEST, 2);
        ItemStack chestDrop = drops.stream().map(ItemEntity::getItem).filter(s -> s.is(ModRegistry.LAZY_CHEST.asItem()))
                .findFirst().orElse(ItemStack.EMPTY);
        helper.assertFalse(chestDrop.isEmpty(), "chest item dropped");
        helper.assertValueEqual(chestDrop.getOrDefault(ModRegistry.CHEST_UPGRADES, ChestUpgrades.DEFAULT).pearls(), 2, "pearls kept");
        helper.assertValueEqual(chestDrop.getHoverName().getString(), "Ores", "label kept");
        helper.assertValueEqual(chestDrop.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY)
                .get(LazyChestBlock.COLOR), ChestColor.RED, "colour kept");
        helper.assertFalse(chestDrop.has(DataComponents.CONTAINER), "contents not stored in the item");
        // Vanilla spills containers in random-sized clumps, so sum them.
        int spilled = drops.stream().map(ItemEntity::getItem).filter(s -> s.is(Items.COBBLESTONE)).mapToInt(ItemStack::getCount).sum();
        helper.assertValueEqual(spilled, 32, "cobblestone spilled");
        helper.succeed();
    }

    /** A vanilla double chest needs two kits and becomes two separate single Lazy Chests, contents kept. */
    public static void upgradeKitConvertsDoubleChest(GameTestHelper helper) {
        BlockPos left = CHEST;
        BlockPos right = CHEST.east();
        placeVanillaDoubleChest(helper, left, right);

        // One kit is not enough: nothing changes.
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack kits = new ItemStack(ModRegistry.CHEST_UPGRADE_KIT, 1);
        useKit(helper, player, kits, left);
        helper.assertBlockPresent(Blocks.CHEST, left);
        helper.assertBlockPresent(Blocks.CHEST, right);
        helper.assertValueEqual(kits.getCount(), 1, "kit not used");

        // Two kits convert both halves.
        kits.setCount(2);
        useKit(helper, player, kits, left);
        helper.assertBlockPresent(ModRegistry.LAZY_CHEST, left);
        helper.assertBlockPresent(ModRegistry.LAZY_CHEST, right);
        helper.assertValueEqual(stateAt(helper, left).getValue(LazyChestBlock.FACING), Direction.NORTH, "facing kept");
        LazyChestBlockEntity lazyLeft = TestBlocks.be(helper, left);
        LazyChestBlockEntity lazyRight = TestBlocks.be(helper, right);
        helper.assertValueEqual(lazyLeft.getContainerSize(), 27, "left is a plain single chest");
        helper.assertValueEqual(lazyLeft.countItem(Items.OAK_LOG), 27, "left half contents");
        helper.assertValueEqual(lazyRight.countItem(Items.BIRCH_LOG), 27, "right half contents");
        helper.assertTrue(helper.getEntities(net.minecraft.world.entity.EntityTypes.ITEM).isEmpty(), "nothing dropped");
        helper.assertTrue(kits.isEmpty(), "two kits consumed");
        helper.succeed();
    }

    // ---- helpers ----------------------------------------------------------------------------------------------

    private static LazyChestBlockEntity placeChest(GameTestHelper helper) {
        helper.setBlock(CHEST, ModRegistry.LAZY_CHEST);
        return TestBlocks.be(helper, CHEST);
    }

    /** Facing north, a LEFT half connects clockwise (east) and a RIGHT half counter-clockwise (west). */
    private static void placeVanillaDoubleChest(GameTestHelper helper, BlockPos left, BlockPos right) {
        helper.setBlock(left, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.LEFT));
        helper.setBlock(right, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.RIGHT));
        ChestBlockEntity leftChest = TestBlocks.be(helper, left);
        ChestBlockEntity rightChest = TestBlocks.be(helper, right);
        for (int i = 0; i < 27; i++) {
            leftChest.setItem(i, new ItemStack(Items.OAK_LOG, 1));
            rightChest.setItem(i, new ItemStack(Items.BIRCH_LOG, 1));
        }
    }

    private static void useKit(GameTestHelper helper, Player player, ItemStack kits, BlockPos target) {
        player.setItemInHand(InteractionHand.MAIN_HAND, kits);
        BlockPos abs = helper.absolutePos(target);
        kits.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(abs), Direction.NORTH, abs, false)));
    }

    private static BlockState stateAt(GameTestHelper helper, BlockPos pos) {
        return helper.getLevel().getBlockState(helper.absolutePos(pos));
    }

    private static void assertSlot(GameTestHelper helper, LazyChestBlockEntity chest, int slot, Item item, int count) {
        ItemStack stack = chest.getItem(slot);
        helper.assertTrue(stack.is(item) && stack.getCount() == count,
                "slot " + slot + ": expected " + count + "x " + item + " but was " + stack);
    }
}
