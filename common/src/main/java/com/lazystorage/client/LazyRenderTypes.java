package com.lazystorage.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

import java.util.OptionalDouble;

/**
 * Custom render types. Extends {@link RenderType} only to reach its protected render-state constants; it is never
 * instantiated.
 */
public final class LazyRenderTypes extends RenderType {

    /** Vanilla's {@code lines()} without depth testing or depth writes: visible through walls, 2px wide. */
    public static final RenderType LINES_THROUGH_WALLS = create("lazystorage_lines_through_walls",
            DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 1536,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_LINES_SHADER)
                    .setLineState(new LineStateShard(OptionalDouble.of(2.0)))
                    .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setOutputState(MAIN_TARGET) // not the item-entity target, which Fabulous graphics depth-composites
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .createCompositeState(false));

    private LazyRenderTypes() {
        super("unused", DefaultVertexFormat.POSITION, VertexFormat.Mode.LINES, 0, false, false, () -> {
        }, () -> {
        });
    }
}
