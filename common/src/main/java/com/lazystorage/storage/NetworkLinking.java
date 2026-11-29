package com.lazystorage.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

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
        if (placer instanceof Player) {
            member.setPlacerId(placer.getUUID());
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

    /** Most storages one wand sneak-click links. */
    public static final int MAX_GROUP = 256;

    /** What {@link #linkGroup} did. {@code unlinked} is true when the whole group was already linked, so it was unlinked. */
    public record GroupResult(int changed, int outOfRange, boolean unlinked) {
    }

    /**
     * Wand sneak-click (decision 68): links {@code start} and every Lazy Chest or Connector touching it, and touching
     * those, and so on (a whole wall, up to {@link #MAX_GROUP}). If the whole group is already linked to this
     * controller, unlinks it instead.
     * <p>
     * The spread only passes through storages placed by the clicking player or by whoever placed {@code start}
     * (or of unknown placer), so a wall can't reach into someone else's storage across a claim border; and it never
     * takes a storage linked to another controller unless the clicking player placed it (review fix).
     */
    public static GroupResult linkGroup(StorageControllerBlockEntity controller, Level level, BlockPos start, @Nullable UUID player) {
        List<NetworkMember> group = connectedGroup(level, start, player, controller.getBlockPos());
        boolean allLinked = !group.isEmpty();
        for (NetworkMember member : group) {
            allLinked &= controller.isLinked(member.memberPos()) && controller.getBlockPos().equals(member.controllerPos());
        }
        if (allLinked) {
            for (NetworkMember member : group) {
                controller.unlink(member.memberPos());
            }
            return new GroupResult(group.size(), 0, true);
        }
        int linked = 0;
        int outOfRange = 0;
        for (NetworkMember member : group) {
            boolean already = controller.isLinked(member.memberPos()) && controller.getBlockPos().equals(member.controllerPos());
            if (already) {
                continue; // only count what this click changed
            }
            if (controller.link(member) == StorageControllerBlockEntity.LinkResult.LINKED) {
                linked++;
            } else {
                outOfRange++;
            }
        }
        return new GroupResult(linked, outOfRange, false);
    }

    /** {@code start} and the storages connected to it through faces (see {@link #linkGroup}). */
    public static List<NetworkMember> connectedGroup(Level level, BlockPos start, @Nullable UUID player, BlockPos controllerPos) {
        List<NetworkMember> group = new ArrayList<>();
        if (!(level.getBlockEntity(start) instanceof NetworkMember first)) {
            return group;
        }
        UUID startPlacer = first.placerId();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        seen.add(start.immutable());
        queue.add(start.immutable());
        group.add(first);
        while (!queue.isEmpty() && group.size() < MAX_GROUP) {
            BlockPos pos = queue.poll();
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (group.size() >= MAX_GROUP || !seen.add(next) || !level.isLoaded(next)) {
                    continue;
                }
                if (level.getBlockEntity(next) instanceof NetworkMember member) {
                    UUID placer = member.placerId();
                    boolean mine = placer != null && placer.equals(player);
                    boolean otherNetwork = member.controllerPos() != null && !member.controllerPos().equals(controllerPos);
                    if ((placer == null || mine || placer.equals(startPlacer)) && (!otherNetwork || mine)) {
                        group.add(member);
                        queue.add(next);
                    }
                }
            }
        }
        return group;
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
