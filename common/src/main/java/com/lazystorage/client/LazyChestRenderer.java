package com.lazystorage.client;

import com.lazystorage.LazyStorage;
import com.lazystorage.block.LazyChestBlock;
import com.lazystorage.chest.LazyChestBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;

/**
 * Draws the chest's label and front icon on its front face (SPEC.md 3.3). The label sits in the upper part of the
 * front; the icon sits in an iron frame in the middle, covering the latch (decision 56).
 */
public class LazyChestRenderer implements BlockEntityRenderer<LazyChestBlockEntity, LazyChestRenderer.State> {

    private static final float MAX_TEXT_WIDTH = 0.8f;   // in blocks
    private static final float MAX_SCALE = 1 / 64f;
    private static final float FACE_OFFSET = 0.501f;    // just in front of the face, avoids z-fighting
    private static final float LABEL_HEIGHT = 0.33f;    // label sits in the upper part of the front, above the frame
    private static final Identifier FRAME = LazyStorage.id("textures/block/lazy_chest_icon_frame.png");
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
    private final ItemModelResolver itemModels;

    public LazyChestRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.font();
        this.itemModels = context.itemModelResolver();
    }

    /** What one frame draws, taken from the chest on the render thread's extract step. */
    public static class State extends BlockEntityRenderState {
        Direction facing = Direction.SOUTH;
        @Nullable
        Component label;
        final ItemStackRenderState icon = new ItemStackRenderState();
        boolean hasIcon;
        /** Block models use the inventory (GUI) view, the tilted cube; flat items use the item frame (FIXED) view. */
        boolean blockIcon;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(LazyChestBlockEntity chest, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(chest, state, partialTick, camera, breakProgress);
        state.facing = chest.getBlockState().getValue(LazyChestBlock.FACING);
        state.label = chest.shownLabel();
        ItemStack icon = chest.displayIcon();
        state.hasIcon = !icon.isEmpty() && chest.getLevel() != null;
        state.icon.clear();
        if (chest.getLevel() != null) {
            // The front face is outside the block, so light it with the block in front rather than the chest itself.
            state.lightCoords = LightCoordsUtil.getLightCoords(chest.getLevel(), chest.getBlockPos().relative(state.facing));
        }
        if (state.hasIcon) {
            int seed = (int) chest.getBlockPos().asLong();
            itemModels.updateForTopItem(state.icon, icon, ItemDisplayContext.GUI, chest.getLevel(), null, seed);
            state.blockIcon = state.icon.usesBlockLight();
            if (!state.blockIcon) {
                itemModels.updateForTopItem(state.icon, icon, ItemDisplayContext.FIXED, chest.getLevel(), null, seed);
            }
        }
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.label == null && !state.hasIcon) {
            return;
        }
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        // Local +Z becomes the facing direction (SOUTH is the unrotated case).
        pose.rotateDegrees(Axis.YP, -state.facing.toYRot());
        if (state.label != null) {
            submitLabel(state.label, pose, collector, state.lightCoords);
        }
        if (state.hasIcon) {
            submitFrame(pose, collector, state.lightCoords);
            submitIcon(state, pose, collector);
        }
        pose.popPose();
    }

    private void submitLabel(Component label, PoseStack pose, SubmitNodeCollector collector, int light) {
        int width = font.width(label);
        float scale = Math.min(MAX_SCALE, MAX_TEXT_WIDTH / Math.max(1, width));
        pose.pushPose();
        pose.translate(0, LABEL_HEIGHT, FACE_OFFSET);
        pose.scale(scale, -scale, scale);
        collector.submitText(pose, -width / 2f, -font.lineHeight / 2f, label.getVisualOrderText(), true,
                Font.DisplayMode.NORMAL, light, 0xFFFFFFFF, 0, 0);
        pose.popPose();
    }

    private static void submitFrame(PoseStack pose, SubmitNodeCollector collector, int light) {
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(FRAME), (last, consumer) -> {
            float h = FRAME_HALF;
            float z = FRAME_OFFSET;
            // Counter-clockwise seen from the front (+Z); texture v runs down.
            vertex(consumer, last, -h, -h, z, 0, FRAME_UV, light);
            vertex(consumer, last, h, -h, z, FRAME_UV, FRAME_UV, light);
            vertex(consumer, last, h, h, z, FRAME_UV, 0, light);
            vertex(consumer, last, -h, h, z, 0, 0, light);
        });
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z, float u, float v, int light) {
        consumer.addVertex(pose, x, y, z).setColor(0xFFFFFFFF).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(pose, 0, 0, 1);
    }

    private static void submitIcon(State state, PoseStack pose, SubmitNodeCollector collector) {
        pose.pushPose();
        pose.translate(0, 0, ICON_OFFSET);
        if (!state.blockIcon) {
            // FIXED turns the model to face -Z; turn it back to face out of the chest. GUI already faces +Z.
            pose.rotateDegrees(Axis.YP, 180);
        }
        Matrix3f normal = new Matrix3f(pose.last().normal());
        pose.scale(ICON_SIZE, ICON_SIZE, ICON_DEPTH);
        // Keep the unflattened normals, so a cube's top and sides still shade differently.
        pose.last().normal().set(normal);
        state.icon.submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }
}
