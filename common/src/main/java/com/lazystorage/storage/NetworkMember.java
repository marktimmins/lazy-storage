package com.lazystorage.storage;

import com.lazystorage.routing.StorageRules;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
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

    /** Routing settings (SPEC.md 5.1). */
    StorageRules rules();

    void setRules(StorageRules rules);

    /** The player-given name, or null. */
    @Nullable
    Component label();

    void setLabel(@Nullable Component label);

    /** The label, or a default name such as "Lazy Chest" or "Connector: Barrel". */
    Component displayLabel();
}
