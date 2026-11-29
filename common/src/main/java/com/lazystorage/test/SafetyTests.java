package com.lazystorage.test;

import com.lazystorage.chest.FrontIcon;
import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.chest.LazyChestMenu;
import com.lazystorage.config.ServerConfig;
import com.lazystorage.network.NetworkContentsPayload;
import com.lazystorage.network.NetworkGroupsPayload;
import com.lazystorage.registry.ModRegistry;
import com.lazystorage.routing.FilterEntry;
import com.lazystorage.routing.StorageRole;
import com.lazystorage.routing.StorageRules;
import com.lazystorage.routing.StorageRulesMenu;
import com.lazystorage.storage.ControllerMenu;
import com.lazystorage.storage.NetworkEntry;
import com.lazystorage.storage.NetworkGroup;
import com.lazystorage.storage.NetworkLinking;
import com.lazystorage.storage.StorageControllerBlockEntity;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenCustomHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * GameTest bodies for server safety and edge cases found in review (decisions 65-66): what a modified client can't
 * do, size limits on synced data, config validation, and save/load of every field. Loader holders are generated
 * by {@code scripts/gen_test_holders.py}.
 */
public final class SafetyTests {

    private static final BlockPos CONTROLLER = new BlockPos(0, 1, 0);
    private static final BlockPos CHEST = new BlockPos(1, 1, 1);
    private static final BlockPos OTHER = new BlockPos(2, 1, 2);

    private SafetyTests() {
    }

    // ---- what a modified client can't do ------------------------------------------------------------------------

    /** Hotbar swaps only accept vanilla's buttons: out-of-range ones never delete items or fill armour slots. */
    public static void chestMenuRejectsBadSwapButtons(GameTestHelper helper) {
        LazyChestBlockEntity chest = placeChest(helper, CHEST);
        chest.setItem(0, new ItemStack(Items.DIAMOND, 20));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        LazyChestMenu menu = new LazyChestMenu(0, player.getInventory(), chest);

        for (int button : new int[]{41, 99, 36, 39, -1}) {
            menu.clicked(0, button, ClickType.SWAP, player);
        }
        menu.clicked(0, 5, ClickType.PICKUP, player);
        helper.assertValueEqual(chest.countItem(Items.DIAMOND), 20, "nothing left the chest");
        helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "no stack put into an armour slot");
        helper.assertTrue(menu.getCarried().isEmpty(), "nothing picked up by an unknown button");

        menu.clicked(0, 3, ClickType.SWAP, player); // a real hotbar slot still works
        helper.assertValueEqual(player.getInventory().getItem(3).getCount(), 20, "valid swap");
        helper.succeed();
    }

    /** The By Chest view only reaches storages linked to the open controller. */
    public static void byChestSourceMustBeLinked(GameTestHelper helper) {
        StorageControllerBlockEntity controller = placeController(helper);
        controller.link(placeChest(helper, CHEST));
        LazyChestBlockEntity stranger = placeChest(helper, OTHER); // not linked
        stranger.setItem(0, new ItemStack(Items.DIAMOND, 10));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ControllerMenu menu = new ControllerMenu(0, player.getInventory(), controller);

        menu.handleAction(ControllerMenu.TAKE_ALL, new ItemStack(Items.DIAMOND), stranger.getBlockPos());
        helper.assertValueEqual(player.getInventory().countItem(Items.DIAMOND), 0, "nothing taken from an unlinked chest");
        menu.setCarried(new ItemStack(Items.DIRT, 5));
        menu.handleAction(ControllerMenu.INSERT_CARRIED, ItemStack.EMPTY, stranger.getBlockPos());
        helper.assertValueEqual(menu.getCarried().getCount(), 5, "nothing stored into an unlinked chest");
        helper.assertValueEqual(stranger.countItem(Items.DIRT), 0, "unlinked chest untouched");
        helper.succeed();
    }

    /** Client packets spend a per-tick budget; the actions themselves (and GameTests) don't. */
    public static void terminalClientBudget(GameTestHelper helper) {
        StorageControllerBlockEntity controller = placeController(helper);
        ControllerMenu menu = new ControllerMenu(0, helper.makeMockPlayer(GameType.SURVIVAL).getInventory(), controller);
        int allowed = 0;
        while (allowed < 100 && menu.spendClientBudget(1)) {
            allowed++;
        }
        helper.assertValueEqual(allowed, ControllerMenu.ACTIONS_PER_TICK, "budget per tick");
        helper.assertFalse(menu.spendClientBudget(ControllerMenu.HEAVY_COST), "heavy actions refused too");
        helper.succeed();
    }

    /** A huge priority step clamps instead of overflowing to the other end. Bad filter indices change nothing. */
    public static void rulesMenuRejectsBadInput(GameTestHelper helper) {
        LazyChestBlockEntity chest = placeChest(helper, CHEST);
        chest.setRules(StorageRules.DEFAULT.withFilterAdded(FilterEntry.ofItem(Items.DIAMOND)).withPriority(5));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        StorageRulesMenu menu = new StorageRulesMenu(0, player.getInventory(), chest, null, StorageRulesMenu.ORIGIN_CHEST);

        menu.handleAction(2, Integer.MAX_VALUE, ""); // the removed ADD_PRIORITY action does nothing
        helper.assertValueEqual(chest.rules().priority(), 5, "priority unchanged");
        for (int index : new int[]{-1, 1, 999}) {
            menu.handleAction(StorageRulesMenu.REMOVE_ENTRY, index, "");
            menu.handleAction(StorageRulesMenu.CYCLE_ENTRY, index, "");
        }
        helper.assertValueEqual(chest.rules().filters().size(), 1, "out-of-range filter indices ignored");
        helper.assertValueEqual(chest.rules().filters().get(0).filter(), "minecraft:diamond", "filter unchanged");
        helper.succeed();
    }

    // ---- size limits on synced data -----------------------------------------------------------------------------

    /** Front icons are display-only copies: a pinned shulker box full of items doesn't ride along in chunk packets. */
    public static void frontIconIsDisplayOnly(GameTestHelper helper) {
        LazyChestBlockEntity chest = placeChest(helper, CHEST);
        ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
        NonNullList<ItemStack> inside = NonNullList.withSize(27, new ItemStack(Items.WRITABLE_BOOK));
        shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(inside));
        shulker.set(DataComponents.CUSTOM_NAME, Component.literal("Loot"));

        chest.setFrontIcon(FrontIcon.pin(shulker));
        helper.assertTrue(chest.displayIcon().is(Items.SHULKER_BOX), "still shows the shulker box");
        // (Shulker box items always have an empty container component; what matters is that nothing was copied.)
        helper.assertTrue(chest.displayIcon().getComponentsPatch().isEmpty(), "without its contents or name");
        helper.assertTrue(chest.frontIcon().pinned().getComponentsPatch().isEmpty(), "nor in the saved setting");

        chest.setFrontIcon(FrontIcon.DEFAULT); // auto: the most common item, also stripped
        chest.setItem(0, shulker.copy());
        chest.refreshIcon();
        helper.assertTrue(chest.displayIcon().getComponentsPatch().isEmpty(), "auto icon stripped too");

        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        book.set(DataComponents.STORED_ENCHANTMENTS, net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        book.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        chest.setFrontIcon(FrontIcon.pin(book));
        helper.assertTrue(chest.displayIcon().hasFoil(), "keeps its glint");
        helper.succeed();
    }

    /** Exact filters only keep small source stacks, and only so many of them. */
    public static void exactFilterSourcesAreCapped(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
        NonNullList<ItemStack> inside = NonNullList.withSize(27, ItemStack.EMPTY);
        for (int i = 0; i < 27; i++) {
            ItemStack named = new ItemStack(Items.DIAMOND_SWORD);
            named.set(DataComponents.CUSTOM_NAME, Component.literal("Sword number " + i + " with a long name"));
            inside.set(i, named);
        }
        shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(inside));
        FilterEntry big = FilterEntry.ofStack(shulker, registries);
        helper.assertTrue(big.source().isEmpty(), "too big to keep: plain item filter");
        helper.assertValueEqual(big.kind(), FilterEntry.Kind.ITEM, "still a filter for the item");

        StorageRules rules = StorageRules.DEFAULT;
        List<net.minecraft.world.item.Item> items = net.minecraft.core.registries.BuiltInRegistries.ITEM.stream()
                .filter(i -> i != Items.AIR).limit(StorageRules.MAX_SOURCED_FILTERS + 5).toList();
        for (net.minecraft.world.item.Item item : items) { // different items, so no filter is a duplicate
            ItemStack named = new ItemStack(item);
            named.set(DataComponents.CUSTOM_NAME, Component.literal("Named"));
            rules = rules.withFilterAdded(FilterEntry.exact(named));
        }
        long sourced = rules.filters().stream().filter(f -> !f.source().isEmpty()).count();
        helper.assertValueEqual((int) sourced, StorageRules.MAX_SOURCED_FILTERS, "sources capped");
        helper.assertTrue(rules.withoutSources().filters().stream().allMatch(f -> f.source().isEmpty()), "summaries drop sources");
        helper.succeed();
    }

    /** Big contents go out in parts, each under the packet limit, and the client puts them back together. */
    public static void contentsPayloadSplits(GameTestHelper helper) {
        List<NetworkEntry> entries = new ArrayList<>();
        String padding = "x".repeat(400);
        for (int i = 0; i < 3000; i++) {
            ItemStack named = new ItemStack(Items.PAPER);
            named.set(DataComponents.CUSTOM_NAME, Component.literal(i + padding));
            entries.add(new NetworkEntry(named, i + 1));
        }
        List<NetworkContentsPayload> parts = NetworkContentsPayload.parts(7, 3, entries, helper.getLevel().registryAccess());
        helper.assertTrue(parts.size() > 1, "split into parts: " + parts.size());
        helper.assertTrue(parts.get(0).first() && !parts.get(0).last(), "first part flagged");
        helper.assertTrue(parts.get(parts.size() - 1).last(), "last part flagged");
        int total = 0;
        for (NetworkContentsPayload part : parts) {
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
            NetworkContentsPayload.STREAM_CODEC.encode(buf, part);
            helper.assertTrue(buf.writerIndex() < 1024 * 1024, "part under the 1 MiB limit: " + buf.writerIndex());
            buf.release();
            total += part.entries().size();
        }
        helper.assertValueEqual(total, entries.size(), "no entry lost");

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ControllerMenu clientMenu = new ControllerMenu(0, player.getInventory(), 0);
        parts.forEach(clientMenu::receiveContentsPart);
        helper.assertValueEqual(clientMenu.clientContents().size(), entries.size(), "reassembled");
        helper.assertValueEqual(clientMenu.clientChestCount(), 3, "chest count");
        helper.succeed();
    }

    /** Sections travel as positions in the contents and come back as the same items and counts. */
    public static void groupSectionsRoundTrip(GameTestHelper helper) {
        List<NetworkEntry> contents = List.of(new NetworkEntry(new ItemStack(Items.DIRT), 50),
                new NetworkEntry(new ItemStack(Items.DIAMOND), 3), new NetworkEntry(new ItemStack(Items.STONE), 9));
        Map<ItemStack, Integer> index = new Object2ObjectOpenCustomHashMap<>(NetworkEntry.ITEM_TYPE);
        for (int i = 0; i < contents.size(); i++) {
            index.put(contents.get(i).prototype(), i);
        }
        NetworkGroup group = new NetworkGroup("chest:1", Component.literal("Gems"), new ItemStack(Items.CHEST),
                Optional.of(new BlockPos(1, 2, 3)), List.of(new NetworkEntry(new ItemStack(Items.DIAMOND), 2),
                new NetworkEntry(new ItemStack(Items.EMERALD), 1))); // emerald isn't in the contents: skipped
        NetworkGroup back = NetworkGroupsPayload.Section.of(group, index).resolve(contents);
        helper.assertValueEqual(back.entries().size(), 1, "known items only");
        helper.assertTrue(back.entries().get(0).prototype().is(Items.DIAMOND), "same item");
        helper.assertValueEqual(back.entries().get(0).count(), 2L, "this section's count, not the network's");
        helper.assertValueEqual(back.source(), group.source(), "source kept");
        helper.succeed();
    }

    // ---- config ---------------------------------------------------------------------------------------------------

    /** Every setting is clamped, multipliers never fall from tier to tier, and the values survive the network codec. */
    public static void serverConfigValidates(GameTestHelper helper) {
        ServerConfig.Values wild = new ServerConfig.Values();
        wild.range = -5;
        wild.rangeUpgrades = null;
        wild.rowsPerPearl = 9;
        wild.stackMultipliers = new int[]{8, 4, 0, 200, 7, 7};
        wild.unstackablesPerSlot = 0;
        wild.sortAllMillisPerTick = Double.NaN;
        ServerConfig.Values v = wild.validated();
        helper.assertValueEqual(v.range, ServerConfig.WHOLE_DIMENSION, "negative range: whole dimension");
        helper.assertValueEqual(v.rangeUpgrades.length, 3, "missing upgrades filled in");
        helper.assertValueEqual(v.rowsPerPearl, ServerConfig.MAX_ROWS_PER_PEARL, "rows clamped");
        helper.assertValueEqual(java.util.Arrays.toString(v.stackMultipliers), "[8, 8, 8, 64]", "rising, clamped, 4 tiers");
        helper.assertValueEqual(v.unstackablesPerSlot, 1, "at least 1");
        helper.assertValueEqual(v.sortAllMillisPerTick, 3.0, "NaN: default");

        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        ServerConfig.STREAM_CODEC.encode(buf, v);
        helper.assertValueEqual(ServerConfig.STREAM_CODEC.decode(buf), v, "codec round trip");
        buf.release();

        // A falling multiplier can't come from the file any more, but an upgrade never shrinks slots regardless.
        LazyChestBlockEntity chest = placeChest(helper, CHEST);
        chest.applyStackTier(2);
        chest.setItem(0, new ItemStack(Items.COBBLESTONE, 64));
        helper.assertFalse(chest.applyStackTier(1), "lower tier refused");
        helper.assertValueEqual(chest.countItem(Items.COBBLESTONE), 64, "nothing lost");
        helper.succeed();
    }

    // ---- save / load ------------------------------------------------------------------------------------------------

    /** Every saved field of a Lazy Chest survives a save and load into a fresh block entity. */
    public static void lazyChestSaveLoadAllFields(GameTestHelper helper) {
        StorageControllerBlockEntity controller = placeController(helper);
        LazyChestBlockEntity chest = placeChest(helper, CHEST);
        controller.link(chest);
        chest.addPearl();
        chest.applyStackTier(2);
        chest.setSortRule(com.lazystorage.chest.SortRule.COUNT);
        chest.rename(Component.literal("Ores"));
        chest.setRules(StorageRules.DEFAULT.withFilterAdded(FilterEntry.ofItem(Items.DIAMOND)).withPriority(7));
        chest.setFrontIcon(FrontIcon.pin(new ItemStack(Items.EMERALD)));
        chest.insertIntoGroup(0, new ItemStack(Items.DIAMOND, 200));
        chest.insertIntoGroup(1, new ItemStack(Items.IRON_SWORD, 40));
        CompoundTag tag = chest.saveWithoutMetadata(helper.getLevel().registryAccess());

        BlockState state = helper.getLevel().getBlockState(chest.getBlockPos());
        LazyChestBlockEntity fresh = new LazyChestBlockEntity(chest.getBlockPos(), state);
        fresh.loadWithComponents(tag, helper.getLevel().registryAccess());
        helper.assertValueEqual(fresh.visibleSlots(), 36, "pearl");
        helper.assertValueEqual(fresh.multiplier(), chest.multiplier(), "stack tier");
        helper.assertValueEqual(fresh.sortRule(), com.lazystorage.chest.SortRule.COUNT, "sort rule");
        helper.assertValueEqual(fresh.label().getString(), "Ores", "label");
        helper.assertValueEqual(fresh.rules(), chest.rules(), "rules");
        helper.assertValueEqual(fresh.frontIcon(), chest.frontIcon(), "front icon");
        helper.assertValueEqual(fresh.controllerPos(), controller.getBlockPos(), "controller link");
        helper.assertValueEqual(fresh.groupDisplay(0).getCount(), 200, "big stack");
        helper.assertValueEqual(fresh.countItem(Items.IRON_SWORD), 40, "counted stacks");
        helper.succeed();
    }

    /**
     * Items that can't fit even at the hard maximum size (decision 67) are kept, saved, and dropped beside the chest,
     * never deleted.
     */
    public static void itemsBeyondHardCapAreDropped(GameTestHelper helper) {
        LazyChestBlockEntity chest = placeChest(helper, CHEST);
        chest.setItem(0, new ItemStack(Items.DIRT, 5));
        CompoundTag tag = chest.saveWithoutMetadata(helper.getLevel().registryAccess());
        CompoundTag far = (CompoundTag) new ItemStack(Items.DIAMOND, 10).save(helper.getLevel().registryAccess());
        far.putInt("Slot", 5_000_000); // further than any chest can ever reach
        tag.getList("Items", net.minecraft.nbt.Tag.TAG_COMPOUND).add(far);

        chest.loadWithComponents(tag, helper.getLevel().registryAccess());
        helper.assertValueEqual(chest.countItem(Items.DIRT), 5, "items that fit stay");
        int waiting = chest.pendingSpill().stream().filter(st -> st.is(Items.DIAMOND)).mapToInt(ItemStack::getCount).sum();
        helper.assertValueEqual(waiting, 10, "the rest wait to be dropped");

        CompoundTag again = chest.saveWithoutMetadata(helper.getLevel().registryAccess());
        helper.assertTrue(again.contains("Spill"), "and are saved meanwhile");

        chest.spillPending();
        helper.assertTrue(chest.pendingSpill().isEmpty(), "dropped");
        int dropped = helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(chest.getBlockPos()).inflate(3))
                .stream().filter(e -> e.getItem().is(Items.DIAMOND)).mapToInt(e -> e.getItem().getCount()).sum();
        helper.assertValueEqual(dropped, 10, "beside the chest");
        helper.succeed();
    }

    /** A controller keeps its links, range tier and owner through save and load. */
    public static void controllerSaveLoad(GameTestHelper helper) {
        StorageControllerBlockEntity controller = placeController(helper);
        controller.link(placeChest(helper, CHEST));
        controller.link(placeChest(helper, OTHER));
        controller.upgradeRange();
        java.util.UUID owner = java.util.UUID.randomUUID();
        controller.setOwner(owner);
        CompoundTag tag = controller.saveWithoutMetadata(helper.getLevel().registryAccess());

        StorageControllerBlockEntity fresh = new StorageControllerBlockEntity(controller.getBlockPos(),
                helper.getLevel().getBlockState(controller.getBlockPos()));
        fresh.loadWithComponents(tag, helper.getLevel().registryAccess());
        helper.assertValueEqual(fresh.linkedPositions(), controller.linkedPositions(), "links in order");
        helper.assertValueEqual(fresh.rangeTier(), 1, "range tier");
        helper.assertValueEqual(fresh.owner(), owner, "owner");
        helper.succeed();
    }

    /** Placing a storage next to a network only auto-links it for the controller's owner (decision 66). */
    public static void autoLinkOnlyForOwner(GameTestHelper helper) {
        StorageControllerBlockEntity controller = placeController(helper);
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        Player stranger = helper.makeMockPlayer(GameType.SURVIVAL);
        controller.setOwner(owner.getUUID());

        BlockPos next = CONTROLLER.east(); // touching the controller
        placeChest(helper, next);
        NetworkLinking.autoLink(helper.getLevel(), helper.absolutePos(next), stranger);
        helper.assertValueEqual(controller.linkCount(), 0, "stranger's chest not linked");
        NetworkLinking.autoLink(helper.getLevel(), helper.absolutePos(next), owner);
        helper.assertValueEqual(controller.linkCount(), 1, "owner's chest linked");

        controller.setOwner(null); // older controllers without an owner keep auto-linking for everyone
        BlockPos above = CONTROLLER.above();
        placeChest(helper, above);
        NetworkLinking.autoLink(helper.getLevel(), helper.absolutePos(above), stranger);
        helper.assertValueEqual(controller.linkCount(), 2, "no owner: linked");
        helper.succeed();
    }

    /**
     * Every English string uses only valid placeholders: {@code %s}, {@code %1$s} or {@code %%}. Anything else
     * ({@code %category}) is read as a broken placeholder and shows garbled text in game.
     */
    public static void langStringsHaveValidPlaceholders(GameTestHelper helper) {
        try (var in = SafetyTests.class.getResourceAsStream("/assets/lazystorage/lang/en_us.json")) {
            helper.assertTrue(in != null, "en_us.json found");
            var json = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
            java.util.regex.Pattern bad = java.util.regex.Pattern.compile("%(?!s|%|\\d+\\$s)");
            List<String> broken = new ArrayList<>();
            for (var entry : json.entrySet()) {
                String text = entry.getValue().getAsString().replace("%%", "");
                if (bad.matcher(text).find()) {
                    broken.add(entry.getKey());
                }
            }
            helper.assertTrue(broken.isEmpty(), "strings with a stray % (write %% for a literal one): " + broken);
        } catch (java.io.IOException e) {
            helper.fail("couldn't read en_us.json: " + e);
        }
        helper.succeed();
    }

    /**
     * A storage's priority is its place in one network (decision 80/87): never copied onto its item, so broken
     * storages stack, and reset when it leaves the network or moves to another controller.
     */
    public static void priorityStaysWithTheNetwork(GameTestHelper helper) {
        helper.setBlock(CONTROLLER, ModRegistry.STORAGE_CONTROLLER);
        StorageControllerBlockEntity first = helper.getBlockEntity(CONTROLLER);
        helper.setBlock(OTHER, ModRegistry.STORAGE_CONTROLLER);
        StorageControllerBlockEntity second = helper.getBlockEntity(OTHER);
        LazyChestBlockEntity plain = placeChest(helper, CHEST);
        LazyChestBlockEntity filtered = placeChest(helper, new BlockPos(2, 1, 0));
        filtered.setRules(StorageRules.DEFAULT.withFilterAdded(FilterEntry.ofItem(Items.DIAMOND)));
        first.link(plain);
        first.link(filtered);
        first.normalizePriorities();
        helper.assertTrue(plain.rules().priority() > 0 && filtered.rules().priority() > 0, "numbered in the network");

        helper.assertFalse(plain.collectComponents().has(ModRegistry.STORAGE_RULES), "plain chest item: no rules, so it stacks");
        helper.assertValueEqual(filtered.collectComponents().get(ModRegistry.STORAGE_RULES).priority(), 0, "filters kept, priority not");

        second.link(filtered);
        helper.assertValueEqual(filtered.rules().priority(), 0, "moved to another network: bottom of its role");
        first.unlink(helper.absolutePos(CHEST));
        helper.assertValueEqual(plain.rules().priority(), 0, "unlinked: priority reset");
        helper.succeed();
    }

    /** Typed name patterns: bad ones refused, and the rules editor takes at most 8 actions a tick from a client. */
    public static void textFiltersAndRulesBudget(GameTestHelper helper) {
        for (String bad : new String[]{"*", "**", "*sl ab*", "*sl!ab*", "*" + "a".repeat(70) + "*"}) {
            helper.assertTrue(FilterEntry.parse(bad) == null, "refused: " + bad);
        }
        helper.assertTrue(FilterEntry.parse("*SLAB*") != null && FilterEntry.parse("*SLAB*").filter().equals("*slab*"), "lower-cased");

        LazyChestBlockEntity chest = placeChest(helper, CHEST);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        StorageRulesMenu menu = new StorageRulesMenu(0, player.getInventory(), chest, null, StorageRulesMenu.ORIGIN_CHEST);
        for (int i = 0; i < StorageRulesMenu.ACTIONS_PER_TICK; i++) {
            helper.assertTrue(menu.spendClientBudget(), "action " + i + " accepted");
        }
        helper.assertFalse(menu.spendClientBudget(), "the next one this tick is refused");
        helper.succeed();
    }

    // ---- helpers ------------------------------------------------------------------------------------------------

    private static StorageControllerBlockEntity placeController(GameTestHelper helper) {
        helper.setBlock(CONTROLLER, ModRegistry.STORAGE_CONTROLLER);
        return helper.getBlockEntity(CONTROLLER);
    }

    private static LazyChestBlockEntity placeChest(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, ModRegistry.LAZY_CHEST);
        return helper.getBlockEntity(pos);
    }
}
