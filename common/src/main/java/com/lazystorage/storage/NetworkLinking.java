package com.lazystorage.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Lazy auto-linking (SPEC.md 3.1): a chest or connector placed touching a controller, or touching a member that is
 * already linked, joins that controller (if it's in range).
 */
public final class NetworkLinking {

    private NetworkLinking() {
    }

    /** Call from {@code Block.setPlacedBy} (server side). */
    public static void autoLink(Level level, BlockPos pos, @Nullable LivingEntity placer) {
        if (level.isClientSide || !(level.getBlockEntity(pos) instanceof NetworkMember member)) {
            return;
        }
        StorageControllerBlockEntity controller = findNeighbourController(level, pos);
        // Only the controller's owner auto-links (decision 66): otherwise someone outside a claim could join a
        // chest to a network inside it just by placing it against a linked chest.
        if (controller != null && controller.allowsAutoLink(placer) && controller.link(member) == StorageControllerBlockEntity.LinkResult.LINKED
                && placer instanceof Player player) {
            player.displayClientMessage(Component.translatable("lazystorage.message.auto_linked",
                    controller.network().storages().size()), true);
        }
    }

    @Nullable
    private static StorageControllerBlockEntity findNeighbourController(Level level, BlockPos pos) {
        for (Direction direction : Direction.values()) {
            if (level.getBlockEntity(pos.relative(direction)) instanceof StorageControllerBlockEntity controller) {
                return controller;
            }
        }
        for (Direction direction : Direction.values()) {
            BlockEntity neighbour = level.getBlockEntity(pos.relative(direction));
            if (neighbour instanceof NetworkMember other && other.controllerPos() != null && level.isLoaded(other.controllerPos())
                    && level.getBlockEntity(other.controllerPos()) instanceof StorageControllerBlockEntity controller
                    && controller.isLinked(other.memberPos())) {
                return controller;
            }
        }
        return null;
    }
}
