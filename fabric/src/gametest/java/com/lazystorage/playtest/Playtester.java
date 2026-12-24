package com.lazystorage.playtest;

import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.client.ControllerScreen;
import com.lazystorage.registry.ModRegistry;
import com.lazystorage.storage.StorageControllerBlockEntity;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.sdl.SDLKeycode;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The hands and eyes of an automated playtest: it plays through real mouse and keyboard input, so a click goes the whole
 * way a player's does (mouse handler, screen, widgets, packets, server), and then checks both sides.
 * <p>
 * Screen positions are GUI coordinates (what the screen classes use). World positions are relative to where the player
 * stands: {@code at(0, 0, 3)} is the block three in front, on the ground.
 */
final class Playtester {

    static final int LEFT = InputConstants.MOUSE_BUTTON_LEFT;
    static final int RIGHT = InputConstants.MOUSE_BUTTON_RIGHT;
    /** Hotbar slot that always stays empty, to click blocks with an empty hand. */
    private static final int EMPTY_HAND = 8;
    private static final int TIMEOUT = 100;
    /** Two clicks closer together than vanilla's 250 ms can count as a double-click, which gathers items instead. */
    private static final long CLICK_GAP_MILLIS = 300;

    final ClientGameTestContext context;
    final TestInput input;
    private final TestSingleplayerContext world;
    private final BlockPos origin;
    private long lastClick;

    Playtester(ClientGameTestContext context, TestSingleplayerContext world) {
        this.context = context;
        this.input = context.getInput();
        this.world = world;
        this.origin = context.computeOnClient(client -> client.player.blockPosition());
    }

    // ---- world ------------------------------------------------------------------------------------------------

    BlockPos at(int x, int y, int z) {
        return origin.offset(x, y, z);
    }

    /** A clean spot: no blocks, items or inventory left over from the previous playtest, facing south. */
    void reset() {
        closeScreen();
        input.releaseShift();
        input.releaseControl();
        input.releaseKey(options -> options.keyShift);
        onServer((level, player) -> {
            for (BlockPos pos : BlockPos.betweenClosed(at(-5, 0, -5), at(5, 4, 5))) {
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
            player.getInventory().clearContent();
            return null;
        });
        world.getServer().runCommand("kill @e[type=item]");
        world.getServer().runCommand("tp @a %d.5 %d %d.5 0 0".formatted(origin.getX(), origin.getY(), origin.getZ()));
        sync();
    }

    /** Puts a block down directly, for playtests that aren't about placing. */
    void setBlock(BlockPos pos, Block block) {
        onServer((level, player) -> level.setBlockAndUpdate(pos, block.defaultBlockState()));
        waitUntil(client -> client.level.getBlockState(pos).is(block), "the client to see " + block);
    }

    void runCommand(String command) {
        world.getServer().runCommand(command);
    }

    <T> T onServer(BiFunction<ServerLevel, ServerPlayer, T> action) {
        return world.getServer().computeOnServer(server ->
                action.apply(world.getConnection().getServerLevel(), world.getConnection().getServerPlayer()));
    }

    <T> T onChest(BlockPos pos, Function<LazyChestBlockEntity, T> action) {
        return onServer((level, player) -> {
            if (level.getBlockEntity(pos) instanceof LazyChestBlockEntity chest) {
                return action.apply(chest);
            }
            throw new AssertionError("No Lazy Chest at " + pos);
        });
    }

    <T> T onController(BlockPos pos, Function<StorageControllerBlockEntity, T> action) {
        return onServer((level, player) -> {
            if (level.getBlockEntity(pos) instanceof StorageControllerBlockEntity controller) {
                return action.apply(controller);
            }
            throw new AssertionError("No Storage Controller at " + pos);
        });
    }

    /** How many of an item a Lazy Chest holds. */
    int stored(BlockPos chestPos, Item item) {
        return onChest(chestPos, chest -> {
            int total = 0;
            for (int group = 0; group < chest.visibleSlots(); group++) {
                ItemStack shown = chest.groupDisplay(group);
                total += shown.is(item) ? shown.getCount() : 0;
            }
            return total;
        });
    }

    /** How many of an item the player's inventory holds (not the cursor). */
    int inInventory(Item item) {
        return onServer((level, player) -> player.getInventory().countItem(item));
    }

    // ---- hands ------------------------------------------------------------------------------------------------

    /** Puts a stack in an inventory slot (0-8 hotbar, 9-35 the rest). */
    void give(int slot, ItemStack stack) {
        onServer((level, player) -> {
            player.getInventory().setItem(slot, stack.copy());
            return null;
        });
        waitUntil(client -> ItemStack.matches(client.player.getInventory().getItem(slot), stack), "the inventory to update");
    }

    /** Right-clicks a block with a stack in hand, which stays in hotbar slot 0 afterwards. */
    void useOn(BlockPos pos, ItemStack stack) {
        give(0, stack);
        select(0);
        useAt(Vec3.atCenterOf(pos));
    }

    void useEmptyHandedOn(BlockPos pos) {
        select(EMPTY_HAND);
        useAt(Vec3.atCenterOf(pos));
    }

    /** Sneak + right-click. */
    void sneakUseOn(BlockPos pos, ItemStack stack) {
        input.holdKey(options -> options.keyShift);
        context.waitTicks(3);
        useOn(pos, stack);
        input.releaseKey(options -> options.keyShift);
        context.waitTicks(3);
        sync();
    }

    /** Places a block on the ground by right-clicking it, as a player does. */
    void placeByHand(BlockPos pos, Block block) {
        give(0, new ItemStack(block));
        select(0);
        useAt(Vec3.atBottomCenterOf(pos));
        check(onServer((level, player) -> level.getBlockState(pos).is(block)), block + " was not placed");
    }

    private void select(int slot) {
        input.pressKey(options -> options.keyHotbarSlots[slot]);
        sync();
    }

    private void useAt(Vec3 point) {
        context.runOnClient(client -> client.player.lookAt(EntityAnchorArgument.Anchor.EYES, point));
        context.waitTicks(2);
        input.pressKey(options -> options.keyUse);
        context.waitTicks(4);
        sync();
    }

    // ---- screens ----------------------------------------------------------------------------------------------

    void expectScreen(Class<? extends Screen> type) {
        waitUntil(client -> type.isInstance(client.gui.screen()), type.getSimpleName() + " to open");
        sync();
    }

    /** Closes the open screen with Esc. */
    void closeScreen() {
        if (context.computeOnClient(client -> client.gui.screen() == null)) {
            return;
        }
        input.pressKey(InputConstants.KEY_ESCAPE);
        sync();
        if (context.computeOnClient(client -> client.gui.screen() != null)) {
            context.runOnClient(client -> client.player.closeContainer()); // so one stuck screen fails one playtest only
            sync();
        }
    }

    <T> T onScreen(Function<AbstractContainerScreen<?>, T> action) {
        return context.computeOnClient(client -> {
            if (client.gui.screen() instanceof AbstractContainerScreen<?> screen) {
                return action.apply(screen);
            }
            throw new AssertionError("Expected a container screen but found " + screenName(client));
        });
    }

    void click(int x, int y, int button) {
        click(x, y, button, false, false);
    }

    /** Moves the mouse to a point relative to the panel's top-left corner, and clicks. */
    void clickPanel(int x, int y, int button) {
        int[] corner = corner();
        click(corner[0] + x, corner[1] + y, button);
    }

    void movePanel(int x, int y) {
        int[] corner = corner();
        moveMouse(corner[0] + x, corner[1] + y);
    }

    void moveMouse(int x, int y) {
        double[] window = context.computeOnClient(client -> new double[]{
                (x + 0.5) * client.getWindow().getScreenWidth() / client.getWindow().getGuiScaledWidth(),
                (y + 0.5) * client.getWindow().getScreenHeight() / client.getWindow().getGuiScaledHeight()});
        input.setCursorPos(window[0], window[1]);
        context.waitTick(); // what's hovered is worked out while drawing
    }

    private void click(int x, int y, int button, boolean shift, boolean control) {
        moveMouse(x, y);
        // The game counts double-clicks in real time, but the playtests' ticks run as fast as the computer can.
        while (System.nanoTime() / 1_000_000 - lastClick < CLICK_GAP_MILLIS) {
            context.waitTick();
        }
        if (shift) {
            input.holdShift();
        }
        if (control) {
            input.holdControl();
        }
        // The test API's own clicks never carry modifiers, which slots read from the click itself.
        int modifiers = (shift ? SDLKeycode.SDL_KMOD_LSHIFT : 0) | (control ? SDLKeycode.SDL_KMOD_LCTRL : 0);
        context.runOnClient(client -> {
            mouseButton(client, button, modifiers, InputConstants.PRESS);
            mouseButton(client, button, modifiers, InputConstants.RELEASE);
        });
        lastClick = System.nanoTime() / 1_000_000;
        context.waitTick();
        if (shift) {
            input.releaseShift();
        }
        if (control) {
            input.releaseControl();
        }
        sync();
    }

    private static void mouseButton(Minecraft client, int button, int modifiers, int action) {
        try {
            Method onButton = MouseHandler.class.getDeclaredMethod("onButton", long.class, MouseButtonInfo.class, int.class);
            onButton.setAccessible(true);
            onButton.invoke(client.mouseHandler, client.getWindow().handle(), new MouseButtonInfo(button, modifiers), action);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Could not press the mouse button", e);
        }
    }

    /** Clicks a tab on the left of the panel, counted from the top. */
    void clickTab(int index) {
        int[] centre = onScreen(screen -> {
            AbstractWidget tab = tabs(screen).get(index);
            return new int[]{tab.getX() + tab.getWidth() / 2, tab.getY() + tab.getHeight() / 2};
        });
        click(centre[0], centre[1], LEFT);
    }

    /** Clicks a button or text box by its name's translation key. */
    void clickWidget(String key) {
        String name = Component.translatable(key).getString();
        int[] centre = onScreen(screen -> {
            for (GuiEventListener child : screen.children()) {
                if (child instanceof AbstractWidget widget && widget.isVisible() && widget.getMessage().getString().equals(name)) {
                    return new int[]{widget.getX() + widget.getWidth() / 2, widget.getY() + widget.getHeight() / 2};
                }
            }
            throw new AssertionError("Nothing called \"" + name + "\" on " + screen.getClass().getSimpleName());
        });
        click(centre[0], centre[1], LEFT);
    }

    int panelWidth() {
        return onScreen(screen -> field(screen, "imageWidth"));
    }

    int panelHeight() {
        return onScreen(screen -> field(screen, "imageHeight"));
    }

    boolean isRecipeBookOpen() {
        return onScreen(screen -> Minecraft.getInstance().player.getRecipeBook().isOpen(((RecipeBookMenu) screen.getMenu()).getRecipeBookType()));
    }

    /** The open tab is the one that can't be clicked. */
    boolean isTabOpen(int index) {
        return onScreen(screen -> !tabs(screen).get(index).active);
    }

    private static List<AbstractWidget> tabs(AbstractContainerScreen<?> screen) {
        int left = field(screen, "leftPos") - 22;
        List<AbstractWidget> tabs = new ArrayList<>();
        for (GuiEventListener child : screen.children()) {
            if (child instanceof AbstractWidget widget && widget.getX() == left && widget.getWidth() == 20) {
                tabs.add(widget);
            }
        }
        tabs.sort(Comparator.comparingInt(AbstractWidget::getY));
        return tabs;
    }

    void clickSlot(int menuSlot, int button) {
        int[] centre = slotCentre(menuSlot);
        click(centre[0], centre[1], button);
    }

    void shiftClickSlot(int menuSlot) {
        int[] centre = slotCentre(menuSlot);
        click(centre[0], centre[1], LEFT, true, false);
    }

    /** The menu slot showing an inventory slot (0-8 hotbar, 9-35 the rest). */
    int inventorySlot(int slot) {
        return context.computeOnClient(client -> {
            for (Slot candidate : client.player.containerMenu.slots) {
                if (candidate.container == client.player.getInventory() && candidate.getContainerSlot() == slot) {
                    return candidate.index;
                }
            }
            throw new AssertionError("Inventory slot " + slot + " isn't on this screen");
        });
    }

    private int[] slotCentre(int menuSlot) {
        return onScreen(screen -> {
            Slot slot = screen.getMenu().slots.get(menuSlot);
            return new int[]{field(screen, "leftPos") + slot.x + 8, field(screen, "topPos") + slot.y + 8};
        });
    }

    int[] corner() {
        return onScreen(screen -> new int[]{field(screen, "leftPos"), field(screen, "topPos")});
    }

    /** The panel's position is protected, and only tests need it: not worth an access widener in the mod. */
    private static int field(AbstractContainerScreen<?> screen, String name) {
        try {
            Field field = AbstractContainerScreen.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.getInt(screen);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Could not read " + name, e);
        }
    }

    ItemStack carried() {
        return context.computeOnClient(client -> client.player.containerMenu.getCarried().copy());
    }

    void expectCarried(Item item, int count) {
        waitUntil(client -> {
            ItemStack carried = client.player.containerMenu.getCarried();
            return carried.is(item) && carried.getCount() == count;
        }, count + " " + item + " on the cursor");
    }

    void expectNothingCarried() {
        waitUntil(client -> client.player.containerMenu.getCarried().isEmpty(), "an empty cursor");
    }

    // ---- terminal ---------------------------------------------------------------------------------------------

    /**
     * A controller at (-1, 0, 3) linked to a Lazy Chest at (1, 0, 3) holding these stacks, with the terminal open on All
     * Items.
     */
    void openTerminal(ItemStack... contents) {
        BlockPos controllerPos = at(-1, 0, 3);
        BlockPos chestPos = at(1, 0, 3);
        setBlock(controllerPos, ModRegistry.STORAGE_CONTROLLER);
        setBlock(chestPos, ModRegistry.LAZY_CHEST);
        onServer((level, player) -> {
            LazyChestBlockEntity chest = (LazyChestBlockEntity) level.getBlockEntity(chestPos);
            for (int i = 0; i < contents.length; i++) {
                chest.insertIntoGroup(i, contents[i].copy());
            }
            return ((StorageControllerBlockEntity) level.getBlockEntity(controllerPos)).link(chest);
        });
        useEmptyHandedOn(controllerPos);
        expectScreen(ControllerScreen.class);
        if (!isTabOpen(0)) {
            clickTab(0); // the game remembers the last tab
        }
        for (ItemStack stack : contents) {
            waitUntil(client -> findCell(client, stack.getItem()) != null, stack.getItem() + " in the terminal");
        }
    }

    /** Clicks an item in the terminal's grid. */
    void clickTerminalItem(Item item, int button, boolean shift, boolean control) {
        waitUntil(client -> findCell(client, item) != null, item + " in the terminal");
        int[] cell = context.computeOnClient(client -> findCell(client, item));
        click(cell[0], cell[1], button, shift, control);
    }

    /** Points at an item in the terminal's grid without clicking it. */
    void hoverTerminalItem(Item item) {
        waitUntil(client -> findCell(client, item) != null, item + " in the terminal");
        int[] cell = context.computeOnClient(client -> findCell(client, item));
        moveMouse(cell[0], cell[1]);
    }

    boolean terminalShows(Item item) {
        return context.computeOnClient(client -> findCell(client, item) != null);
    }

    /** The item in a cell of the terminal's grid, counted from the top left. */
    Item terminalItem(int cell) {
        return onScreen(screen -> {
            ItemStack shown = ((ControllerScreen) screen).networkStackAt(
                    field(screen, "leftPos") + 16 + cell % 9 * 18, field(screen, "topPos") + 26 + cell / 9 * 18);
            return shown == null ? Items.AIR : shown.getItem();
        });
    }

    private static int[] findCell(Minecraft client, Item item) {
        if (!(client.gui.screen() instanceof ControllerScreen screen)) {
            throw new AssertionError("Expected the terminal but found " + screenName(client));
        }
        for (int cell = 0; cell < 54; cell++) {
            int x = field(screen, "leftPos") + 16 + cell % 9 * 18;
            int y = field(screen, "topPos") + 26 + cell / 9 * 18;
            ItemStack shown = screen.networkStackAt(x, y);
            if (shown != null && shown.is(item)) {
                return new int[]{x, y};
            }
        }
        return null;
    }

    // ---- checks -----------------------------------------------------------------------------------------------

    /** Everything sent so far has arrived, both ways. */
    void sync() {
        world.getConnection().waitForServerboundPackets();
        world.getConnection().waitForClientboundPackets();
        context.waitTick();
    }

    /** Waits for something on the client. */
    void waitUntil(Predicate<Minecraft> condition, String what) {
        waitFor(() -> context.computeOnClient(condition::test), what);
    }

    /** Waits for something checked from the test itself, e.g. what a chest on the server holds. */
    void waitFor(BooleanSupplier condition, String what) {
        for (int tick = 0; tick < TIMEOUT; tick++) {
            if (condition.getAsBoolean()) {
                return;
            }
            context.waitTick();
        }
        String screen = context.computeOnClient(Playtester::screenName);
        throw new AssertionError("Waited %d ticks for %s (open screen: %s)".formatted(TIMEOUT, what, screen));
    }

    static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    static void checkEqual(Object actual, Object expected, String what) {
        check(expected.equals(actual), what + ": expected " + expected + " but was " + actual);
    }

    /** Takes a screenshot that comes out the same on every run, to compare with the approved one. */
    void screenshot(String name) {
        boolean inWorld = context.computeOnClient(client -> client.gui.screen() == null);
        whenStill(inWorld ? 70 : 25, false, () -> context.takeScreenshot(name));
    }

    /**
     * Runs {@code action} once the picture has settled: pop-ups and chat (unless {@code keepChat}) are cleared, everything
     * that fades or eases (messages over the hotbar, the camera after sneaking) gets {@code ticks} to finish, and the text
     * cursor doesn't blink.
     */
    void whenStill(int ticks, boolean keepChat, Runnable action) {
        EditBox typingIn = context.computeOnClient(client -> client.gui.screen() != null
                && client.gui.screen().getFocused() instanceof EditBox box && box.isFocused() ? box : null);
        if (typingIn != null) {
            context.runOnClient(client -> typingIn.setFocused(false));
        }
        for (int tick = 0; tick < ticks; tick++) {
            context.runOnClient(client -> {
                client.gui.toastManager().clear();
                if (!keepChat) {
                    client.gui.hud.getChat().clearMessages(false);
                }
            });
            context.waitTick();
        }
        action.run();
        if (typingIn != null) {
            context.runOnClient(client -> typingIn.setFocused(true));
        }
    }

    private static String screenName(Minecraft client) {
        Screen screen = client.gui.screen();
        return screen == null ? "none" : screen.getClass().getSimpleName();
    }
}
