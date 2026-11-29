package com.lazystorage.storage;

import com.lazystorage.routing.StorageRules;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * A block entity that can be linked to a Storage Controller (Lazy Chests and Storage Connectors).
 * The link is two-sided: the controller stores the member's position and the member stores the controller's.
 * <p>
 * Don't give this interface methods with Minecraft's names (e.g. {@code getBlockPos()}) for block entities to
 * satisfy by inheritance: on Fabric, Minecraft's names are remapped in the released jar but ours aren't, so the
 * inherited method no longer matches and the game throws {@code AbstractMethodError}. Implement each method
 * explicitly instead.
 */
public interface NetworkMember {

    /** The member's own position (the block entity's {@code getBlockPos()}). */
    BlockPos memberPos();

    @Nullable
    BlockPos controllerPos();

    void setControllerPos(@Nullable BlockPos pos);

    /** The player who placed it, or null if unknown (placed before this was recorded, or not by a player). */
    @Nullable
    java.util.UUID placerId();

    void setPlacerId(@Nullable java.util.UUID placerId);

    /** Routing settings (SPEC.md 5.1). */
    StorageRules rules();

    void setRules(StorageRules rules);

    /** The player-given name, or null. */
    @Nullable
    Component label();

    void setLabel(@Nullable Component label);

    /** The auto name (decision 57) when it applies, else the label, else a default name such as "Lazy Chest" or "Connector: Barrel". */
    Component displayLabel();
}
