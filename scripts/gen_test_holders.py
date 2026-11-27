"""Regenerates both loaders' GameTest holders from the public static test methods in LazyChestTests.

Run after adding, removing or renaming a test:  python scripts/gen_test_holders.py
"""
import os, re
os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
src = open('common/src/main/java/com/lazystorage/test/LazyChestTests.java', encoding='utf-8').read()
tests = re.findall(r'public static void (\w+)\(GameTestHelper helper\)', src)

def methods(static, template):
    out = []
    for t in tests:
        out.append('''    @GameTest(template = %s)
    public %svoid %s(GameTestHelper helper) {
        LazyChestTests.%s(helper);
    }
''' % (template, 'static ' if static else '', t, t))
    return '\n'.join(out)

neo = '''package com.lazystorage.neoforge;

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

%s}
''' % methods(True, 'LazyChestTests.EMPTY_TEMPLATE')

fab = '''package com.lazystorage.fabric;

import com.lazystorage.LazyStorage;
import com.lazystorage.test.LazyChestTests;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** Fabric registration of {@link LazyChestTests}. Run with {@code ./gradlew :fabric:runGametest}. */
public class FabricLazyChestTests implements FabricGameTest {

    private static final String TEMPLATE = LazyStorage.MOD_ID + ":" + LazyChestTests.EMPTY_TEMPLATE;

%s}
''' % methods(False, 'TEMPLATE')

open('neoforge/src/main/java/com/lazystorage/neoforge/NeoForgeLazyChestTests.java', 'w', encoding='utf-8', newline='\n').write(neo)
open('fabric/src/main/java/com/lazystorage/fabric/FabricLazyChestTests.java', 'w', encoding='utf-8', newline='\n').write(fab)
print(len(tests), 'tests:', ', '.join(tests))
