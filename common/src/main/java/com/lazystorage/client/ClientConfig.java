package com.lazystorage.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.lazystorage.LazyStorage;
import com.lazystorage.platform.Services;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Per-player client settings, stored in {@code config/lazystorage-client.json}. Loader-independent (plain JSON via
 * the Gson that ships with Minecraft), so both loaders share one file format. Unknown or missing fields fall back
 * to the defaults below; a broken file is replaced with defaults.
 * <p>
 * Settings can also be changed in-game where they apply (e.g. the terminal's search-mode toggle).
 */
public final class ClientConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = LazyStorage.MOD_ID + "-client.json";
    private static Values values;

    /** The stored values. Field names are the JSON keys; keep defaults here. */
    private static final class Values {
        /**
         * true: the terminal's search box is selected on open, so you can type immediately (Esc closes).
         * false: the search box only takes typing after you click it, so the inventory key (E) closes the terminal.
         */
        boolean terminalSearchAutofocus = true;
        /** The terminal's Deposit button stores only item types the network already holds (SPEC.md 4.3). */
        boolean depositOnlyStored = false;
        /** The By Category / By Chest sections start collapsed (true) or expanded (false, the default). */
        boolean sectionsCollapsed = false;
    }

    private ClientConfig() {
    }

    public static boolean terminalSearchAutofocus() {
        return values().terminalSearchAutofocus;
    }

    public static boolean depositOnlyStored() {
        return values().depositOnlyStored;
    }

    public static void setDepositOnlyStored(boolean value) {
        values().depositOnlyStored = value;
        save();
    }

    public static boolean sectionsCollapsed() {
        return values().sectionsCollapsed;
    }

    public static void setSectionsCollapsed(boolean value) {
        values().sectionsCollapsed = value;
        save();
        ControllerScreen.resetSections();
    }

    public static void setTerminalSearchAutofocus(boolean value) {
        values().terminalSearchAutofocus = value;
        save();
    }

    private static Values values() {
        if (values == null) {
            values = load();
        }
        return values;
    }

    private static Path path() {
        return Services.PLATFORM.configDir().resolve(FILE_NAME);
    }

    private static Values load() {
        Path path = path();
        if (Files.exists(path)) {
            try (Reader reader = Files.newBufferedReader(path)) {
                Values loaded = GSON.fromJson(reader, Values.class);
                if (loaded != null) {
                    return loaded;
                }
            } catch (IOException | RuntimeException e) {
                LazyStorage.LOG.warn("Couldn't read {}, using defaults", path, e);
            }
        }
        Values defaults = new Values();
        values = defaults;
        save(); // write the defaults so players can find and edit the file
        return defaults;
    }

    private static void save() {
        Path path = path();
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path)) {
                GSON.toJson(values, writer);
            }
        } catch (IOException e) {
            LazyStorage.LOG.warn("Couldn't save {}", path, e);
        }
    }
}
