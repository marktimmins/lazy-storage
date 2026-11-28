package com.lazystorage.client;

import com.lazystorage.LazyStorage;
import com.lazystorage.block.LazyChestBlock;
import com.lazystorage.chest.LazyChestBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;

/**
 * Draws the chest's label and front icon on its front face (SPEC.md 3.3). The label sits in the upper part of the
 * front; the icon sits in an iron frame in the middle, covering the latch (decision 56).
 */
public class LazyChestRenderer implements BlockEntityRenderer<LazyChestBlockEntity> {

    private static final float MAX_TEXT_WIDTH = 0.8f;   // in blocks
    private static final float MAX_SCALE = 1 / 64f;
    private static final float FACE_OFFSET = 0.501f;    // just in front of the face, avoids z-fighting
    private static final float LABEL_HEIGHT = 0.33f;    // label sits in the upper part of the front, above the frame
    private static final ResourceLocation FRAME = LazyStorage.id("textures/block/lazy_chest_icon_frame.png");
    /** The frame is 8 block pixels wide, centred on the face; its texture is the top-left 8x8 of a 16x16 PNG. */
    private static final float FRAME_HALF = 0.25f;
    private static final float FRAME_UV = 0.5f;
    private static final float FRAME_OFFSET = 0.502f;
    /** The item fills the frame's 6-pixel backdrop. */
    private static final float ICON_SIZE = 0.375f;
    private static final float ICON_OFFSET = 0.506f;
    /** Flattened onto the face, like a picture of the item. */
    private static final float ICON_DEPTH = 0.002f;

    private final Font font;
    private final ItemRenderer itemRenderer;

    public LazyChestRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.getFont();
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(LazyChestBlockEntity chest, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        Component label = chest.shownLabel();
        ItemStack icon = chest.displayIcon();
        if ((label == null && icon.isEmpty()) || chest.getLevel() == null) {
            return;
        }
        Direction facing = chest.getBlockState().getValue(LazyChestBlock.FACING);
        // The front face is outside the block, so light it with the block in front rather than the chest itself.
        int light = LevelRenderer.getLightColor(chest.getLevel(), chest.getBlockPos().relative(facing));

        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        // Local +Z becomes the facing direction (SOUTH is the unrotated case).
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        if (label != null) {
            renderLabel(label, pose, buffers, light);
        }
        if (!icon.isEmpty()) {
            renderFrame(pose, buffers, light);
            renderIcon(chest, icon, pose, buffers, light);
        }
        pose.popPose();
    }

    private void renderLabel(Component label, PoseStack pose, MultiBufferSource buffers, int light) {
        int width = font.width(label);
        float scale = Math.min(MAX_SCALE, MAX_TEXT_WIDTH / Math.max(1, width));
        pose.pushPose();
        pose.translate(0, LABEL_HEIGHT, FACE_OFFSET);
        pose.scale(scale, -scale, scale);
        font.drawInBatch(label, -width / 2f, -font.lineHeight / 2f, 0xFFFFFFFF, true, pose.last().pose(), buffers,
                Font.DisplayMode.NORMAL, 0, light);
        pose.popPose();
    }

    private static void renderFrame(PoseStack pose, MultiBufferSource buffers, int light) {
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(FRAME));
        PoseStack.Pose last = pose.last();
        float h = FRAME_HALF;
        float z = FRAME_OFFSET;
        // Counter-clockwise seen from the front (+Z); texture v runs down.
        vertex(consumer, last, -h, -h, z, 0, FRAME_UV, light);
        vertex(consumer, last, h, -h, z, FRAME_UV, FRAME_UV, light);
        vertex(consumer, last, h, h, z, FRAME_UV, 0, light);
        vertex(consumer, last, -h, h, z, 0, 0, light);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z, float u, float v, int light) {
        consumer.addVertex(pose, x, y, z).setColor(0xFFFFFFFF).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(pose, 0, 0, 1);
    }

    private void renderIcon(LazyChestBlockEntity chest, ItemStack icon, PoseStack pose, MultiBufferSource buffers, int light) {
        // Block models use the inventory (GUI) view, the tilted cube; flat items use the item frame (FIXED) view.
        boolean block = itemRenderer.getModel(icon, chest.getLevel(), null, 0).isGui3d();
        pose.pushPose();
        pose.translate(0, 0, ICON_OFFSET);
        if (!block) {
            // FIXED turns the model to face -Z; turn it back to face out of the chest. GUI already faces +Z.
            pose.mulPose(Axis.YP.rotationDegrees(180));
        }
        Matrix3f normal = new Matrix3f(pose.last().normal());
        pose.scale(ICON_SIZE, ICON_SIZE, ICON_DEPTH);
        // Keep the unflattened normals, so a cube's top and sides still shade differently.
        pose.last().normal().set(normal);
        itemRenderer.renderStatic(icon, block ? ItemDisplayContext.GUI : ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buffers,
                chest.getLevel(), (int) chest.getBlockPos().asLong());
        pose.popPose();
    }
}
