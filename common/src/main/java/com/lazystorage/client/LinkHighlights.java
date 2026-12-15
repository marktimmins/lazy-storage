package com.lazystorage.client;

import com.lazystorage.block.LazyChestBlock;
import com.lazystorage.block.StorageConnectorBlock;
import com.lazystorage.item.LinkingWandItem;
import com.lazystorage.network.LinkHighlightPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Outlines the selected controller (gold) and its linked chests and connectors (cyan) through walls while the player holds a
 * Linking Wand, so the otherwise invisible wireless links can be seen (SPEC.md 3.1).
 * <p>
 * Data comes from {@link LinkHighlightPayload}, refreshed by the server every 10 ticks; the outlines disappear
 * once updates stop arriving (wand put away or cleared). Each loader calls {@link #tick} at the end of every client
 * tick. The outlines are vanilla gizmos drawn "always on top" (through walls); gizmos added during a client tick are
 * drawn every frame until the next tick.
 */
public final class LinkHighlights {

    /** Stop drawing if no update arrived for this many ticks (the server sends every 10). */
    private static final int STALE_TICKS = 30;

    @Nullable
    private static BlockPos controller;
    private static List<BlockPos> links = List.of();
    private static long receivedAt;
    /** Locate (Chest Manager): one block highlighted for {@link #LOCATE_TICKS} ticks. */
    @Nullable
    private static BlockPos located;
    private static long locatedUntil;
    private static final int LOCATE_TICKS = 200;
    private LinkHighlights() {
    }

    public static void update(LinkHighlightPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        controller = payload.controller();
        links = payload.links();
        receivedAt = minecraft.level == null ? 0 : minecraft.level.getGameTime();
    }

    /** Highlights {@code pos} through walls for 10 seconds. */
    public static void locate(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        located = pos;
        locatedUntil = minecraft.level == null ? 0 : minecraft.level.getGameTime() + LOCATE_TICKS;
    }

    public static void tick() {
        tickLocated();
        tickLinks();
    }

    private static void tickLocated() {
        Minecraft minecraft = Minecraft.getInstance();
        if (located == null || minecraft.level == null) {
            return;
        }
        long now = minecraft.level.getGameTime();
        if (now > locatedUntil) {
            located = null;
            return;
        }
        float pulse = 0.6f + 0.4f * (float) Math.sin(now * 0.4);
        box(new AABB(located).inflate(0.004), 1.0f, 0.3f * pulse, 1.0f, 0.9f);
        box(new AABB(located).inflate(0.15), 1.0f, 0.3f, 1.0f, pulse);
    }

    private static void tickLinks() {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (controller == null || player == null || minecraft.level == null
                || minecraft.level.getGameTime() - receivedAt > STALE_TICKS || !holdingWand(player)) {
            return;
        }
        for (BlockPos pos : links) {
            // The server prunes broken chests every refresh; this hides them immediately in the meantime.
            Block block = minecraft.level.getBlockState(pos).getBlock();
            if (!minecraft.level.isLoaded(pos) || block instanceof LazyChestBlock || block instanceof StorageConnectorBlock) {
                box(new AABB(pos).inflate(0.004), 0.35f, 0.85f, 1.0f, 0.9f);
            }
        }
        box(new AABB(controller).inflate(0.004), 1.0f, 0.8f, 0.2f, 0.9f);
    }

    private static boolean holdingWand(Player player) {
        return player.getMainHandItem().getItem() instanceof LinkingWandItem
                || player.getOffhandItem().getItem() instanceof LinkingWandItem;
    }

    private static void box(AABB box, float r, float g, float b, float alpha) {
        Gizmos.cuboid(box, GizmoStyle.stroke(ARGB.colorFromFloat(alpha, r, g, b), 2.0f)).setAlwaysOnTop();
    }
}
