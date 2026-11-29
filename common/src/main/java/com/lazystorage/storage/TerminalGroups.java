package com.lazystorage.storage;

import com.lazystorage.routing.Categories;
import com.lazystorage.routing.Category;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Builds the sections of the terminal's By Category and By Chest views (SPEC.md 4.4, decision 58). Runs on the
 * server, where the categories' item lists and the storages are.
 */
public final class TerminalGroups {

    /** Key of the By Category section for items no category lists. */
    public static final String OTHER = "other";

    private TerminalGroups() {
    }

    /**
     * One section per category that has any of the items, in the categories' load order (the client sorts them by
     * name). An item that several categories list shows in each of them; items no category lists go under "Other".
     */
    public static List<NetworkGroup> byCategory(List<NetworkEntry> contents) {
        Map<Category, List<NetworkEntry>> sections = new IdentityHashMap<>();
        List<NetworkEntry> other = new ArrayList<>();
        for (NetworkEntry entry : contents) {
            boolean listed = false;
            for (Category category : Categories.all()) {
                if (category.matches(entry.prototype())) {
                    sections.computeIfAbsent(category, c -> new ArrayList<>()).add(entry);
                    listed = true;
                }
            }
            if (!listed) {
                other.add(entry);
            }
        }
        List<NetworkGroup> groups = new ArrayList<>();
        for (Category category : Categories.all()) {
            List<NetworkEntry> entries = sections.get(category);
            if (entries != null) {
                groups.add(new NetworkGroup(category.id().toString(), category.name(), category.icon().copyWithCount(1), Optional.empty(), entries));
            }
        }
        if (!other.isEmpty()) {
            groups.add(new NetworkGroup(OTHER, Component.translatable("lazystorage.gui.group.other"),
                    new ItemStack(Items.BARREL), Optional.empty(), other));
        }
        return groups;
    }

    /**
     * One section per reachable storage, empty ones included (so you can store into them), in link order. Each
     * shows the storage's name and icon as in the Chest Manager, plus a Lazy Chest's front icon.
     */
    public static List<NetworkGroup> byChest(Level level, StorageNetwork network) {
        List<NetworkGroup> groups = new ArrayList<>();
        List<NetworkStorage> storages = network.storages();
        for (int i = 0; i < storages.size(); i++) {
            NetworkStorage storage = storages.get(i);
            BlockPos memberPos = network.memberPos(i);
            MemberInfo info = MemberInfo.of(level, memberPos);
            // A Lazy Chest's front icon if it shows one, otherwise the storage itself (decision 79).
            ItemStack front = storage instanceof LazyChestStorage lazy ? lazy.chest().displayIcon() : ItemStack.EMPTY;
            ItemStack icon = front.isEmpty() ? info.icon() : front.copyWithCount(1);
            groups.add(new NetworkGroup("chest:" + storage.pos().asLong(), info.name(), icon,
                    Optional.of(storage.pos()), StorageNetwork.contentsOf(List.of(storage))));
        }
        return groups;
    }
}
