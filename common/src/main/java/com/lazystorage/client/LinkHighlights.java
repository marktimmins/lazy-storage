package com.lazystorage.client;

import com.lazystorage.block.LazyChestBlock;
import com.lazystorage.block.StorageConnectorBlock;
import net.minecraft.world.level.block.Block;
import com.lazystorage.item.LinkingWandItem;
import com.mojang.blaze3d.systems.RenderSystem;
import com.lazystorage.network.LinkHighlightPayload;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Outlines the selected controller (gold) and its linked chests and connectors (cyan) through walls while the player holds a
 * Linking Wand, so the otherwise invisible wireless links can be seen (SPEC.md 3.1).
 * <p>
 * Data comes from {@link LinkHighlightPayload}, refreshed by the server every 10 ticks; the outlines disappear
 * once updates stop arriving (wand put away or cleared). Each loader calls {@link #render} from its world-render
 * event, at a point where positions are camera-relative and the view rotation is already applied.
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
    /**
     * Our own buffers, drawn at once, rather than the game's shared ones: shader mods (Iris / Oculus) replace those
     * with buffers that draw later, after our depth-test switch is over, so the outlines vanished behind walls.
     */
    private static final MultiBufferSource.BufferSource BUFFERS =
            MultiBufferSource.immediate(new ByteBufferBuilder(RenderType.TRANSIENT_BUFFER_SIZE));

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

    public static void render(Vec3 camera) {
        renderLocated(camera);
        renderLinks(camera);
    }

    private static void renderLocated(Vec3 camera) {
        Minecraft minecraft = Minecraft.getInstance();
        if (located == null || minecraft.level == null) {
            return;
        }
        long now = minecraft.level.getGameTime();
        if (now > locatedUntil) {
            located = null;
            return;
        }
        MultiBufferSource.BufferSource buffers = BUFFERS;
        VertexConsumer lines = buffers.getBuffer(LazyRenderTypes.LINES_THROUGH_WALLS);
        PoseStack pose = new PoseStack();
        float pulse = 0.6f + 0.4f * (float) Math.sin(now * 0.4);
        box(pose, lines, located, camera, 1.0f, 0.3f * pulse, 1.0f);
        AABB outer = new AABB(located).inflate(0.15).move(-camera.x, -camera.y, -camera.z);
        LevelRenderer.renderLineBox(pose, lines, outer, 1.0f, 0.3f, 1.0f, pulse);
        RenderSystem.disableDepthTest();
        buffers.endBatch(LazyRenderTypes.LINES_THROUGH_WALLS);
        RenderSystem.enableDepthTest();
    }

    private static void renderLinks(Vec3 camera) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (controller == null || player == null || minecraft.level == null
                || minecraft.level.getGameTime() - receivedAt > STALE_TICKS || !holdingWand(player)) {
            return;
        }
        MultiBufferSource.BufferSource buffers = BUFFERS;
        VertexConsumer lines = buffers.getBuffer(LazyRenderTypes.LINES_THROUGH_WALLS);
        PoseStack pose = new PoseStack();
        for (BlockPos pos : links) {
            // The server prunes broken chests every refresh; this hides them immediately in the meantime.
            Block block = minecraft.level.getBlockState(pos).getBlock();
            if (!minecraft.level.isLoaded(pos) || block instanceof LazyChestBlock || block instanceof StorageConnectorBlock) {
                box(pose, lines, pos, camera, 0.35f, 0.85f, 1.0f);
            }
        }
        box(pose, lines, controller, camera, 1.0f, 0.8f, 0.2f);
        // The render type's "no depth test" state is a no-op in vanilla (it assumes depth testing is already off),
        // and it's on at this point in world rendering, so switch it off just for this draw.
        RenderSystem.disableDepthTest();
        buffers.endBatch(LazyRenderTypes.LINES_THROUGH_WALLS);
        RenderSystem.enableDepthTest();
    }

    private static boolean holdingWand(Player player) {
        return player.getMainHandItem().getItem() instanceof LinkingWandItem
                || player.getOffhandItem().getItem() instanceof LinkingWandItem;
    }

    private static void box(PoseStack pose, VertexConsumer lines, BlockPos pos, Vec3 camera, float r, float g, float b) {
        AABB box = new AABB(pos).inflate(0.004).move(-camera.x, -camera.y, -camera.z);
        LevelRenderer.renderLineBox(pose, lines, box, r, g, b, 0.9f);
    }
}
