package com.lazystorage.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.lazystorage.LazyStorage;
import com.lazystorage.platform.Services;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/**
 * Gameplay balance settings, stored in {@code config/lazystorage-server.json} (decision 59). Plain JSON, same on both
 * loaders, like {@link com.lazystorage.client.ClientConfig}.
 * <ul>
 *     <li>The file is read when a world or server starts ({@link #loadActive}); the values then stay fixed until the
 *     next start, so loaded chests never see their layout change under them. Edits (the config screen writes the
 *     file) take effect the next time the world loads.</li>
 *     <li>Clients get the server's values when they join ({@link #applySynced}), for tooltips and menus.</li>
 *     <li>Out-of-range values are clamped, and a broken file is replaced by the defaults.</li>
 * </ul>
 * Chests saved under other values are repacked when they load, so changing these never deletes items.
 */
public final class ServerConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = LazyStorage.MOD_ID + "-server.json";

    /** Stack upgrade tiers: none, iron, gold, diamond, netherite. */
    public static final int STACK_TIERS = 5;
    /** Range tiers: none, then one per Range Upgrade. */
    public static final int RANGE_TIERS = 4;
    /** Means "anywhere in the same dimension" in the range settings. */
    public static final int WHOLE_DIMENSION = -1;

    public static final int MAX_PEARLS_LIMIT = 100;
    public static final int MAX_ROWS_PER_PEARL = 3;
    public static final int MAX_MULTIPLIER = 64;
    public static final int MAX_UNSTACKABLES_PER_SLOT = 64;
    public static final int MAX_RANGE = 1_000_000;
    public static final double MIN_SORT_MILLIS = 0.1;
    public static final double MAX_SORT_MILLIS = 50;

    /** The stored values. Field names are the JSON keys; defaults here. */
    public static final class Values {
        /** Link range without upgrades, in blocks ({@link #WHOLE_DIMENSION} = anywhere in the dimension). */
        public int range = 64;
        /** Range with 1, 2 and 3 Range Upgrades. */
        public int[] rangeUpgrades = {128, 256, WHOLE_DIMENSION};
        /** Ender pearls a Lazy Chest can take. */
        public int maxPearls = 24;
        /** Rows of 9 slots each pearl adds. */
        public int rowsPerPearl = 1;
        /** Stack multiplier of the iron, gold, diamond and netherite Stack Upgrades. */
        public int[] stackMultipliers = {2, 4, 8, 16};
        /** How many undamaged unstackable items (tools, armour...) share one slot, before stack upgrades. */
        public int unstackablesPerSlot = 16;
        /** Time Sort All may use per server tick, in milliseconds. */
        public double sortAllMillisPerTick = 3.0;

        public Values copy() {
            Values copy = new Values();
            copy.range = range;
            copy.rangeUpgrades = rangeUpgrades == null ? null : rangeUpgrades.clone(); // null in a hand-edited file
            copy.maxPearls = maxPearls;
            copy.rowsPerPearl = rowsPerPearl;
            copy.stackMultipliers = stackMultipliers == null ? null : stackMultipliers.clone();
            copy.unstackablesPerSlot = unstackablesPerSlot;
            copy.sortAllMillisPerTick = sortAllMillisPerTick;
            return copy;
        }

        /** A copy with every value in range (missing arrays filled from the defaults). */
        public Values validated() {
            Values defaults = new Values();
            Values v = copy();
            v.range = clampRange(range);
            v.rangeUpgrades = fill(rangeUpgrades, defaults.rangeUpgrades);
            for (int i = 0; i < v.rangeUpgrades.length; i++) {
                v.rangeUpgrades[i] = clampRange(v.rangeUpgrades[i]);
            }
            v.maxPearls = clamp(maxPearls, 0, MAX_PEARLS_LIMIT);
            v.rowsPerPearl = clamp(rowsPerPearl, 1, MAX_ROWS_PER_PEARL);
            v.stackMultipliers = fill(stackMultipliers, defaults.stackMultipliers);
            for (int i = 0; i < v.stackMultipliers.length; i++) {
                // Never lower than the tier below: a higher upgrade must never shrink a chest's slots.
                v.stackMultipliers[i] = clamp(v.stackMultipliers[i], i == 0 ? 1 : v.stackMultipliers[i - 1], MAX_MULTIPLIER);
            }
            v.unstackablesPerSlot = clamp(unstackablesPerSlot, 1, MAX_UNSTACKABLES_PER_SLOT);
            v.sortAllMillisPerTick = Double.isFinite(sortAllMillisPerTick)
                    ? Math.max(MIN_SORT_MILLIS, Math.min(MAX_SORT_MILLIS, sortAllMillisPerTick)) : defaults.sortAllMillisPerTick;
            return v;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Values v && range == v.range && Arrays.equals(rangeUpgrades, v.rangeUpgrades)
                    && maxPearls == v.maxPearls && rowsPerPearl == v.rowsPerPearl
                    && Arrays.equals(stackMultipliers, v.stackMultipliers) && unstackablesPerSlot == v.unstackablesPerSlot
                    && sortAllMillisPerTick == v.sortAllMillisPerTick;
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(new double[]{range, Arrays.hashCode(rangeUpgrades), maxPearls, rowsPerPearl,
                    Arrays.hashCode(stackMultipliers), unstackablesPerSlot, sortAllMillisPerTick});
        }

        private static int clampRange(int range) {
            return range < 0 ? WHOLE_DIMENSION : clamp(range, 1, MAX_RANGE);
        }

        private static int[] fill(int[] values, int[] defaults) {
            int[] result = defaults.clone();
            if (values != null) {
                System.arraycopy(values, 0, result, 0, Math.min(values.length, result.length));
            }
            return result;
        }
    }

    public static final StreamCodec<ByteBuf, Values> STREAM_CODEC = StreamCodec.of(
            (buf, v) -> {
                buf.writeInt(v.range);
                ByteBufCodecs.INT.apply(ByteBufCodecs.list()).encode(buf, Arrays.stream(v.rangeUpgrades).boxed().toList());
                buf.writeInt(v.maxPearls);
                buf.writeInt(v.rowsPerPearl);
                ByteBufCodecs.INT.apply(ByteBufCodecs.list()).encode(buf, Arrays.stream(v.stackMultipliers).boxed().toList());
                buf.writeInt(v.unstackablesPerSlot);
                buf.writeDouble(v.sortAllMillisPerTick);
            },
            buf -> {
                Values v = new Values();
                v.range = buf.readInt();
                v.rangeUpgrades = toArray(ByteBufCodecs.INT.apply(ByteBufCodecs.list()).decode(buf));
                v.maxPearls = buf.readInt();
                v.rowsPerPearl = buf.readInt();
                v.stackMultipliers = toArray(ByteBufCodecs.INT.apply(ByteBufCodecs.list()).decode(buf));
                v.unstackablesPerSlot = buf.readInt();
                v.sortAllMillisPerTick = buf.readDouble();
                return v.validated();
            });

    /** The values in effect. Read from the file on first use, and again whenever a world or server starts. */
    private static Values active;

    private ServerConfig() {
    }

    // ---- the values in effect -------------------------------------------------------------------------------------

    public static Values active() {
        if (active == null) {
            active = readFile();
        }
        return active;
    }

    /** Link range of a range tier (0 = no upgrade), in blocks; {@link Integer#MAX_VALUE} for the whole dimension. */
    public static int range(int tier) {
        Values v = active();
        int t = Math.max(0, Math.min(tier, RANGE_TIERS - 1));
        int range = t == 0 ? v.range : v.rangeUpgrades[t - 1];
        return range == WHOLE_DIMENSION ? Integer.MAX_VALUE : range;
    }

    public static int maxPearls() {
        return active().maxPearls;
    }

    public static int slotsPerPearl() {
        return active().rowsPerPearl * 9;
    }

    /** Stack multiplier of a stack upgrade tier (0 = none, 1 = iron ... 4 = netherite). */
    public static int multiplier(int tier) {
        int t = Math.max(0, Math.min(tier, STACK_TIERS - 1));
        return t == 0 ? 1 : active().stackMultipliers[t - 1];
    }

    public static int unstackablesPerSlot() {
        return active().unstackablesPerSlot;
    }

    public static long sortAllBudgetNanos() {
        return Math.round(active().sortAllMillisPerTick * 1_000_000);
    }

    // ---- loading, saving, syncing ---------------------------------------------------------------------------------

    /** A world or server is starting: read the file (writing the defaults if there is none). */
    public static void loadActive() {
        active = readFile();
    }

    /** A client joined a server: use its values. */
    public static void applySynced(Values values) {
        active = values.validated();
    }

    /** GameTests: run with other values in effect. */
    public static void runWith(Values values, Runnable body) {
        Values previous = active();
        active = values.validated();
        try {
            body.run();
        } finally {
            active = previous;
        }
    }

    /** The file's values (what the next start will use). */
    public static Values readFile() {
        Path path = path();
        if (Files.exists(path)) {
            try (Reader reader = Files.newBufferedReader(path)) {
                Values loaded = GSON.fromJson(reader, Values.class);
                if (loaded != null) {
                    return loaded.validated();
                }
            } catch (IOException | RuntimeException e) {
                LazyStorage.LOG.warn("Couldn't read {}, using defaults", path, e);
            }
        }
        Values defaults = new Values();
        writeFile(defaults); // so server owners can find and edit it
        return defaults;
    }

    public static void writeFile(Values values) {
        Path path = path();
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path)) {
                GSON.toJson(values.validated(), writer);
            }
        } catch (IOException e) {
            LazyStorage.LOG.warn("Couldn't write {}", path, e);
        }
    }

    private static Path path() {
        return Services.PLATFORM.configDir().resolve(FILE_NAME);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static int[] toArray(List<Integer> list) {
        return list.stream().mapToInt(Integer::intValue).toArray();
    }
}
