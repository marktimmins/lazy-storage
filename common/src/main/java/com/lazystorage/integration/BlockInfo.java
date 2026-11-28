package com.lazystorage.integration;

import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.routing.RulesSummary;
import com.lazystorage.routing.StorageRole;
import com.lazystorage.routing.StorageRules;
import com.lazystorage.storage.NetworkMember;
import com.lazystorage.storage.StorageConnectorBlockEntity;
import com.lazystorage.storage.StorageControllerBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * Jade / WTHIT tooltips (SPEC.md 7.3), shared by both overlay plugins and free of their imports. The server writes
 * what the client can't know (contents, rules, links) into a tag; the client turns the tag into lines.
 */
public final class BlockInfo {

    private static final String KEY = "lazystorage";

    private BlockInfo() {
    }

    /** Server side: describes {@code be} into {@code data}. Does nothing for other block entities. */
    public static void write(BlockEntity be, CompoundTag data) {
        CompoundTag tag = new CompoundTag();
        if (be instanceof LazyChestBlockEntity chest) {
            tag.putInt("Used", chest.usedGroups());
            tag.putInt("Slots", chest.visibleSlots());
            tag.putInt("Multiplier", chest.multiplier());
        } else if (be instanceof StorageControllerBlockEntity controller) {
            tag.putInt("Links", controller.linkCount());
            // A number, translated on the client: a dedicated server has no mod language file loaded.
            tag.putInt("Range", controller.range());
        } else if (!(be instanceof StorageConnectorBlockEntity)) {
            return;
        }
        if (be instanceof NetworkMember member) {
            StorageRules rules = member.rules();
            tag.putInt("Role", rules.role().ordinal());
            tag.putBoolean("Blacklist", rules.blacklist());
            tag.putInt("Filters", rules.filters().size());
            tag.putInt("Priority", rules.priority());
            tag.putBoolean("Locked", rules.locked());
            tag.putBoolean("Linked", member.controllerPos() != null);
        }
        data.put(KEY, tag);
    }

    /** Client side: the tooltip lines for the data {@link #write} produced (empty if there is none). */
    public static List<Component> lines(CompoundTag data) {
        List<Component> lines = new ArrayList<>();
        if (!data.contains(KEY)) {
            return lines;
        }
        CompoundTag tag = data.getCompound(KEY);
        if (tag.contains("Slots")) {
            lines.add(Component.translatable("lazystorage.info.slots", tag.getInt("Used"), tag.getInt("Slots")));
            if (tag.getInt("Multiplier") > 1) {
                lines.add(Component.translatable("lazystorage.info.stack", tag.getInt("Multiplier")));
            }
        }
        if (tag.contains("Links")) {
            lines.add(Component.translatable("lazystorage.info.links", tag.getInt("Links")));
            int range = tag.getInt("Range");
            lines.add(Component.translatable("lazystorage.info.range", range == Integer.MAX_VALUE
                    ? Component.translatable("lazystorage.range.unlimited") : Component.translatable("lazystorage.range.blocks", range)));
        }
        if (tag.contains("Role")) {
            StorageRole[] roles = StorageRole.values();
            StorageRole role = roles[Math.clamp(tag.getInt("Role"), 0, roles.length - 1)];
            lines.add(RulesSummary.of(role, tag.getBoolean("Blacklist"), tag.getInt("Filters"), tag.getInt("Priority"),
                    tag.getBoolean("Locked")));
            lines.add(tag.getBoolean("Linked")
                    ? Component.translatable("lazystorage.info.linked").withStyle(ChatFormatting.GRAY)
                    : Component.translatable("lazystorage.info.not_linked").withStyle(ChatFormatting.GOLD));
        }
        return lines;
    }
}
