package com.lazystorage.client;

import com.google.common.collect.ImmutableList;
import com.lazystorage.config.ServerConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;

/**
 * The mod's settings screen (decision 59), opened from NeoForge's mods list and Fabric's Mod Menu.
 * <ul>
 *     <li><b>Client</b> settings ({@link ClientConfig}) apply straight away.</li>
 *     <li><b>Server</b> settings ({@link ServerConfig}) are saved to the file when the screen closes and apply the
 *     next time a world loads. They can be edited from the title screen or in singleplayer; on someone else's
 *     server they show the server's values, read-only.</li>
 * </ul>
 */
public class LazyConfigScreen extends Screen {

    private static final int ROW_WIDTH = 310;
    private static final int WIDGET_WIDTH = 90;
    private static final int ERROR_COLOR = 0xFF5555;
    private static final int TEXT_COLOR = 0xE0E0E0;

    @Nullable
    private final Screen parent;
    private HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);
    private final boolean editable;
    /** What the screen shows and edits; written to the file on close (when editable). */
    private ServerConfig.Values draft;
    private ConfigList list;

    public LazyConfigScreen(@Nullable Screen parent) {
        super(Component.translatable("lazystorage.config.title"));
        this.parent = parent;
        Minecraft minecraft = Minecraft.getInstance();
        // On someone else's server, its values are in effect and can't be changed from here.
        this.editable = minecraft.getConnection() == null || minecraft.hasSingleplayerServer();
        this.draft = editable ? ServerConfig.readFile() : ServerConfig.active().copy();
    }

    @Override
    protected void init() {
        layout = new HeaderAndFooterLayout(this); // fresh on every init (resizing calls it again)
        layout.addTitleHeader(title, font);
        list = layout.addToContents(new ConfigList(minecraft, width, layout.getContentHeight(), layout.getHeaderHeight()));
        addEntries();
        LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
        Button reset = footer.addChild(Button.builder(Component.translatable("lazystorage.config.reset"), b -> {
            draft = new ServerConfig.Values();
            rebuildWidgets();
        }).width(150).build());
        reset.active = editable;
        footer.addChild(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).width(150).build());
        layout.visitWidgets(this::addRenderableWidget);
        repositionElements();
    }

    private void addEntries() {
        list.add(new HeaderEntry(Component.translatable("lazystorage.config.client")));
        list.add(new FieldEntry(Component.translatable("lazystorage.config.search_autofocus"),
                Component.translatable("lazystorage.config.search_autofocus.tooltip"),
                CycleButton.booleanBuilder(Component.translatable("lazystorage.config.search_autofocus.typing"),
                                Component.translatable("lazystorage.config.search_autofocus.inventory_key"),
                                ClientConfig.terminalSearchAutofocus())
                        .displayOnlyValue()
                        .create(0, 0, WIDGET_WIDTH, 20, Component.translatable("lazystorage.config.search_autofocus"),
                                (button, value) -> ClientConfig.setTerminalSearchAutofocus(value))));
        list.add(new FieldEntry(Component.translatable("lazystorage.config.deposit_only_stored"),
                Component.translatable("lazystorage.config.deposit_only_stored.tooltip"),
                CycleButton.onOffBuilder(ClientConfig.depositOnlyStored())
                        .displayOnlyValue()
                        .create(0, 0, WIDGET_WIDTH, 20, Component.translatable("lazystorage.config.deposit_only_stored"),
                                (button, value) -> ClientConfig.setDepositOnlyStored(value))));
        list.add(new FieldEntry(Component.translatable("lazystorage.config.sections_collapsed"),
                Component.translatable("lazystorage.config.sections_collapsed.tooltip"),
                CycleButton.booleanBuilder(Component.translatable("lazystorage.config.sections_collapsed.collapsed"),
                                Component.translatable("lazystorage.config.sections_collapsed.expanded"),
                                ClientConfig.sectionsCollapsed())
                        .displayOnlyValue()
                        .create(0, 0, WIDGET_WIDTH, 20, Component.translatable("lazystorage.config.sections_collapsed"),
                                (button, value) -> ClientConfig.setSectionsCollapsed(value))));

        list.add(new HeaderEntry(Component.translatable("lazystorage.config.server")));
        list.add(new NoteEntry(Component.translatable(editable ? "lazystorage.config.server.note"
                : "lazystorage.config.server.read_only").withStyle(ChatFormatting.GRAY)));

        list.add(intField("range", draft.range, true, ServerConfig.MAX_RANGE, v -> draft.range = v));
        for (int i = 0; i < draft.rangeUpgrades.length; i++) {
            int index = i;
            list.add(intField("range_upgrade", draft.rangeUpgrades[i], true, ServerConfig.MAX_RANGE,
                    v -> draft.rangeUpgrades[index] = v, i + 1));
        }
        list.add(intField("max_pearls", draft.maxPearls, false, ServerConfig.MAX_PEARLS_LIMIT, v -> draft.maxPearls = v));
        list.add(intField("rows_per_pearl", draft.rowsPerPearl, false, ServerConfig.MAX_ROWS_PER_PEARL, v -> draft.rowsPerPearl = v));
        String[] tiers = {"iron", "gold", "diamond", "netherite"};
        for (int i = 0; i < draft.stackMultipliers.length; i++) {
            int index = i;
            list.add(intField("multiplier", draft.stackMultipliers[i], false, ServerConfig.MAX_MULTIPLIER,
                    v -> draft.stackMultipliers[index] = v, Component.translatable("lazystorage.config.tier." + tiers[i])));
        }
        list.add(intField("unstackables_per_slot", draft.unstackablesPerSlot, false, ServerConfig.MAX_UNSTACKABLES_PER_SLOT,
                v -> draft.unstackablesPerSlot = v));
        list.add(doubleField("sort_all_millis", draft.sortAllMillisPerTick, v -> draft.sortAllMillisPerTick = v));
    }

    /**
     * A whole-number setting. {@code allowWholeDimension}: -1 is also accepted (ranges: "anywhere in the dimension").
     * The box turns red while its text isn't a valid value; the last valid value is kept.
     */
    private FieldEntry intField(String key, int value, boolean allowWholeDimension, int max, IntConsumer setter, Object... args) {
        int min = 1;
        if (key.equals("max_pearls")) {
            min = 0;
        }
        int lowest = min;
        EditBox box = numberBox(Integer.toString(value));
        box.setResponder(text -> {
            Integer parsed = parseInt(text);
            boolean valid = parsed != null && ((parsed >= lowest && parsed <= max) || (allowWholeDimension && parsed == ServerConfig.WHOLE_DIMENSION));
            box.setTextColor(valid ? TEXT_COLOR : ERROR_COLOR);
            if (valid) {
                setter.accept(parsed);
            }
        });
        Component range = allowWholeDimension
                ? Component.translatable("lazystorage.config.range_limits", lowest, max)
                : Component.translatable("lazystorage.config.limits", lowest, max);
        return field(key, box, range, args);
    }

    private FieldEntry doubleField(String key, double value, DoubleConsumer setter) {
        EditBox box = numberBox(String.format(Locale.ROOT, "%s", value));
        box.setResponder(text -> {
            Double parsed = parseDouble(text);
            boolean valid = parsed != null && parsed >= ServerConfig.MIN_SORT_MILLIS && parsed <= ServerConfig.MAX_SORT_MILLIS;
            box.setTextColor(valid ? TEXT_COLOR : ERROR_COLOR);
            if (valid) {
                setter.accept(parsed);
            }
        });
        return field(key, box, Component.translatable("lazystorage.config.limits", ServerConfig.MIN_SORT_MILLIS, ServerConfig.MAX_SORT_MILLIS));
    }

    private FieldEntry field(String key, EditBox box, Component limits, Object... args) {
        Component label = Component.translatable("lazystorage.config." + key, args);
        box.setTooltip(Tooltip.create(Component.translatable("lazystorage.config." + key + ".tooltip")
                .append("\n").append(limits.copy().withStyle(ChatFormatting.GRAY))));
        return new FieldEntry(label, null, box);
    }

    private EditBox numberBox(String text) {
        EditBox box = new EditBox(font, 0, 0, WIDGET_WIDTH - 2, 18, Component.empty()) {
            @Override
            public void insertText(String input) {
                String before = getValue();
                int cursor = getCursorPosition();
                super.insertText(input);
                if (!getValue().matches("-?[0-9]*\\.?[0-9]*")) { // numbers only (EditBox lost its filter in 1.21.9)
                    setValue(before);
                    setCursorPosition(cursor); // setValue jumps to the end
                    setHighlightPos(cursor);
                }
            }
        };
        box.setMaxLength(9);
        box.setValue(text);
        box.setEditable(editable);
        return box;
    }

    @Nullable
    private static Integer parseInt(String text) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Nullable
    private static Double parseDouble(String text) {
        try {
            return Double.parseDouble(text.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    protected void repositionElements() {
        layout.arrangeElements();
        if (list != null) {
            list.updateSize(width, layout);
        }
    }

    @Override
    public void onClose() {
        if (editable) {
            ServerConfig.writeFile(draft);
        }
        minecraft.gui.setScreen(parent);
    }

    // ---- list -----------------------------------------------------------------------------------------------------

    private class ConfigList extends ContainerObjectSelectionList<ConfigEntry> {

        ConfigList(Minecraft minecraft, int width, int height, int y) {
            super(minecraft, width, height, y, 24);
        }

        void add(ConfigEntry entry) {
            addEntry(entry);
        }

        @Override
        public int getRowWidth() {
            return ROW_WIDTH;
        }

        @Override
        protected int scrollBarX() {
            return width / 2 + ROW_WIDTH / 2 + 6;
        }
    }

    private abstract static class ConfigEntry extends ContainerObjectSelectionList.Entry<ConfigEntry> {
    }

    /** A section title. */
    private class HeaderEntry extends ConfigEntry {
        private final Component text;

        HeaderEntry(Component text) {
            this.text = text.copy().withStyle(ChatFormatting.BOLD, ChatFormatting.YELLOW);
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovering, float partialTick) {
            int top = getContentY();
            int left = getContentX();
            int width = getContentWidth();
            int height = getContentHeight();
            graphics.centeredText(font, text, left + width / 2, top + height - font.lineHeight - 3, 0xFFFFFFFF);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of();
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return narration(text);
        }
    }

    /** A line of grey text, wrapped to the row (shown under the Server header). */
    private class NoteEntry extends ConfigEntry {
        private final Component text;

        NoteEntry(Component text) {
            this.text = text;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovering, float partialTick) {
            int top = getContentY();
            int left = getContentX();
            int width = getContentWidth();
            int height = getContentHeight();
            List<FormattedCharSequence> lines = font.split(text, width);
            int y = top + (height - lines.size() * font.lineHeight) / 2;
            for (FormattedCharSequence line : lines) {
                graphics.text(font, line, left, y, 0xFFFFFFFF, false);
                y += font.lineHeight;
            }
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of();
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return narration(text);
        }
    }

    /** A label on the left, its widget on the right. */
    private class FieldEntry extends ConfigEntry {
        private final Component label;
        private final AbstractWidget widget;

        FieldEntry(Component label, @Nullable Component tooltip, AbstractWidget widget) {
            this.label = label;
            this.widget = widget;
            if (tooltip != null) {
                widget.setTooltip(Tooltip.create(tooltip));
            }
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovering, float partialTick) {
            int top = getContentY();
            int left = getContentX();
            int width = getContentWidth();
            int height = getContentHeight();
            int widgetX = left + width - WIDGET_WIDTH;
            widget.setPosition(widgetX + (WIDGET_WIDTH - widget.getWidth()) / 2, top + (height - widget.getHeight()) / 2 - 1);
            widget.extractRenderState(graphics, mouseX, mouseY, partialTick);
            int color = editable || !(widget instanceof EditBox) ? 0xFFFFFF : 0xA0A0A0;
            graphics.text(font, font.plainSubstrByWidth(label.getString(), widgetX - left - 6), left,
                    top + (height - font.lineHeight) / 2, net.minecraft.util.ARGB.opaque(color));
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(widget);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(widget);
        }
    }

    private static List<? extends NarratableEntry> narration(Component text) {
        return ImmutableList.of(new NarratableEntry() {
            @Override
            public NarrationPriority narrationPriority() {
                return NarrationPriority.HOVERED;
            }

            @Override
            public void updateNarration(NarrationElementOutput output) {
                output.add(NarratedElementType.TITLE, text);
            }
        });
    }
}
