package com.lazystorage.fabric;

import com.lazystorage.LazyStorage;
import com.lazystorage.test.LazyChestTests;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** Fabric registration of {@link LazyChestTests}. Run with {@code ./gradlew :fabric:runGametest}. */
public class FabricLazyChestTests implements FabricGameTest {

    private static final String TEMPLATE = LazyStorage.MOD_ID + ":" + LazyChestTests.EMPTY_TEMPLATE;

    @GameTest(template = TEMPLATE)
    public void pearlUpgradesAddSlots(GameTestHelper helper) {
        LazyChestTests.pearlUpgradesAddSlots(helper);
    }

    @GameTest(template = TEMPLATE)
    public void menuRowsFitChest(GameTestHelper helper) {
        LazyChestTests.menuRowsFitChest(helper);
    }

    @GameTest(template = TEMPLATE)
    public void saveLoadKeepsEverySlot(GameTestHelper helper) {
        LazyChestTests.saveLoadKeepsEverySlot(helper);
    }

    @GameTest(template = TEMPLATE)
    public void loadGrowsToFitOldSaves(GameTestHelper helper) {
        LazyChestTests.loadGrowsToFitOldSaves(helper);
    }

    @GameTest(template = TEMPLATE)
    public void sortCompactsAndOrders(GameTestHelper helper) {
        LazyChestTests.sortCompactsAndOrders(helper);
    }

    @GameTest(template = TEMPLATE)
    public void renameFromMenu(GameTestHelper helper) {
        LazyChestTests.renameFromMenu(helper);
    }

    @GameTest(template = TEMPLATE)
    public void hopperInsertsIntoChest(GameTestHelper helper) {
        LazyChestTests.hopperInsertsIntoChest(helper);
    }

    @GameTest(template = TEMPLATE)
    public void breakingKeepsUpgradesAndSpillsContents(GameTestHelper helper) {
        LazyChestTests.breakingKeepsUpgradesAndSpillsContents(helper);
    }

    @GameTest(template = TEMPLATE)
    public void upgradeKitConvertsDoubleChest(GameTestHelper helper) {
        LazyChestTests.upgradeKitConvertsDoubleChest(helper);
    }
}
