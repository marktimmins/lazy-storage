package com.lazystorage.neoforge;

import com.lazystorage.LazyStorage;
import com.lazystorage.test.LazyChestTests;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** NeoForge registration of {@link LazyChestTests}. Run with {@code ./gradlew :neoforge:runGameTestServer}. */
@GameTestHolder(LazyStorage.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NeoForgeLazyChestTests {

    private NeoForgeLazyChestTests() {
    }

    @GameTest(template = LazyChestTests.EMPTY_TEMPLATE)
    public static void pearlUpgradesAddSlots(GameTestHelper helper) {
        LazyChestTests.pearlUpgradesAddSlots(helper);
    }

    @GameTest(template = LazyChestTests.EMPTY_TEMPLATE)
    public static void menuRowsFitChest(GameTestHelper helper) {
        LazyChestTests.menuRowsFitChest(helper);
    }

    @GameTest(template = LazyChestTests.EMPTY_TEMPLATE)
    public static void saveLoadKeepsEverySlot(GameTestHelper helper) {
        LazyChestTests.saveLoadKeepsEverySlot(helper);
    }

    @GameTest(template = LazyChestTests.EMPTY_TEMPLATE)
    public static void loadGrowsToFitOldSaves(GameTestHelper helper) {
        LazyChestTests.loadGrowsToFitOldSaves(helper);
    }

    @GameTest(template = LazyChestTests.EMPTY_TEMPLATE)
    public static void sortCompactsAndOrders(GameTestHelper helper) {
        LazyChestTests.sortCompactsAndOrders(helper);
    }

    @GameTest(template = LazyChestTests.EMPTY_TEMPLATE)
    public static void renameFromMenu(GameTestHelper helper) {
        LazyChestTests.renameFromMenu(helper);
    }

    @GameTest(template = LazyChestTests.EMPTY_TEMPLATE)
    public static void hopperInsertsIntoChest(GameTestHelper helper) {
        LazyChestTests.hopperInsertsIntoChest(helper);
    }

    @GameTest(template = LazyChestTests.EMPTY_TEMPLATE)
    public static void breakingKeepsUpgradesAndSpillsContents(GameTestHelper helper) {
        LazyChestTests.breakingKeepsUpgradesAndSpillsContents(helper);
    }

    @GameTest(template = LazyChestTests.EMPTY_TEMPLATE)
    public static void upgradeKitConvertsDoubleChest(GameTestHelper helper) {
        LazyChestTests.upgradeKitConvertsDoubleChest(helper);
    }
}
