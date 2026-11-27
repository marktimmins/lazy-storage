package com.lazystorage.storage;

import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * A block entity that can be linked to a Storage Controller (Lazy Chests and Storage Connectors).
 * The link is two-sided: the controller stores the member's position and the member stores the controller's.
 * Implementations are block entities, which already provide {@code getBlockPos()}.
 */
public interface NetworkMember {

    BlockPos getBlockPos();

    @Nullable
    BlockPos controllerPos();

    void setControllerPos(@Nullable BlockPos pos);
}
