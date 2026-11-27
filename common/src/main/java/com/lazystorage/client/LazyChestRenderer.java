package com.lazystorage.client;

import com.lazystorage.block.LazyChestBlock;
import com.lazystorage.chest.LazyChestBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;

/** Draws the chest's label on its front face (SPEC.md 3.3). The item-icon display comes later. */
public class LazyChestRenderer implements BlockEntityRenderer<LazyChestBlockEntity> {

    private static final float MAX_TEXT_WIDTH = 0.8f;   // in blocks
    private static final float MAX_SCALE = 1 / 64f;
    private static final float FACE_OFFSET = 0.501f;    // just in front of the face, avoids z-fighting
    private static final float LABEL_HEIGHT = 0.3f;     // label sits in the upper part of the front

    private final Font font;

    public LazyChestRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.getFont();
    }

    @Override
    public void render(LazyChestBlockEntity chest, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        Component label = chest.getCustomName();
        if (label == null || chest.getLevel() == null) {
            return;
        }
        Direction facing = chest.getBlockState().getValue(LazyChestBlock.FACING);
        int width = font.width(label);
        float scale = Math.min(MAX_SCALE, MAX_TEXT_WIDTH / Math.max(1, width));
        // The front face is outside the block, so light it with the block in front rather than the chest itself.
        int light = LevelRenderer.getLightColor(chest.getLevel(), chest.getBlockPos().relative(facing));

        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        // Local +Z becomes the facing direction (SOUTH is the unrotated case).
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        pose.translate(0, LABEL_HEIGHT, FACE_OFFSET);
        pose.scale(scale, -scale, scale);
        font.drawInBatch(label, -width / 2f, -font.lineHeight / 2f, 0xFFFFFFFF, true, pose.last().pose(), buffers,
                Font.DisplayMode.NORMAL, 0, light);
        pose.popPose();
    }
}
