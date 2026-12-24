package com.lazystorage.item;

import com.lazystorage.network.LinkHighlightPayload;
import com.lazystorage.platform.Services;
import com.lazystorage.registry.ModRegistry;
import com.lazystorage.storage.NetworkLinking;
import com.lazystorage.storage.NetworkMember;
import com.lazystorage.storage.StorageControllerBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;

/**
 * Links chests to a Storage Controller wirelessly (SPEC.md 3.1).
 * <ol>
 *     <li>Right-click a controller: the wand remembers it (and glows).</li>
 *     <li>Right-click Lazy Chests or Storage Connectors: each click links or unlinks it.</li>
 *     <li>Sneak + right-click one: links it and every storage touching it (a whole wall), or unlinks them all if
 *     they're all linked already ({@link NetworkLinking#linkGroup}).</li>
 *     <li>Sneak + right-click the air: forget the controller.</li>
 * </ol>
 * While held, the selected controller and its linked chests are outlined through walls.
 */
public class LinkingWandItem extends Item {

    private static final int HIGHLIGHT_INTERVAL = 10;

    public LinkingWandItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        ItemStack wand = context.getItemInHand();
        BlockEntity target = level.getBlockEntity(pos);

        if (target instanceof StorageControllerBlockEntity controller) {
            if (!level.isClientSide()) {
                wand.set(ModRegistry.LINKED_CONTROLLER, GlobalPos.of(level.dimension(), pos.immutable()));
                message(player, Component.translatable("lazystorage.wand.selected", controller.network().storages().size(), controller.rangeLabel()));
                level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.2f);
            }
            return InteractionResult.SUCCESS;
        }

        if (target instanceof NetworkMember member) {
            if (!level.isClientSide()) {
                linkOrUnlink(level, pos, player, wand, member, player != null && player.isSecondaryUseActive());
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    private static void linkOrUnlink(Level level, BlockPos pos, Player player, ItemStack wand, NetworkMember member, boolean group) {
        GlobalPos selected = wand.get(ModRegistry.LINKED_CONTROLLER);
        if (selected == null) {
            message(player, Component.translatable("lazystorage.wand.no_controller"));
            return;
        }
        if (!selected.dimension().equals(level.dimension())) {
            message(player, Component.translatable("lazystorage.wand.other_dimension"));
            return;
        }
        if (!level.isLoaded(selected.pos()) || !(level.getBlockEntity(selected.pos()) instanceof StorageControllerBlockEntity controller)) {
            message(player, Component.translatable("lazystorage.wand.controller_missing"));
            return;
        }
        if (group) {
            NetworkLinking.GroupResult result = NetworkLinking.linkGroup(controller, level, pos, player == null ? null : player.getUUID());
            int size = controller.network().storages().size();
            if (result.unlinked()) {
                message(player, Component.translatable("lazystorage.wand.unlinked_group", result.changed(), size));
                level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK.breakSound().orElseThrow().value(), SoundSource.PLAYERS, 1.0f, 0.8f);
            } else if (result.changed() == 0) {
                message(player, Component.translatable("lazystorage.wand.out_of_range", controller.distanceTo(pos), controller.rangeLabel()));
            } else {
                message(player, result.outOfRange() > 0
                        ? Component.translatable("lazystorage.wand.linked_group_some", result.changed(), result.outOfRange(), size)
                        : Component.translatable("lazystorage.wand.linked_group", result.changed(), size));
                level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.6f);
            }
            return;
        }
        if (controller.isLinked(pos) && selected.pos().equals(member.controllerPos())) {
            controller.unlink(pos);
            message(player, Component.translatable("lazystorage.wand.unlinked", controller.network().storages().size()));
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK.breakSound().orElseThrow().value(), SoundSource.PLAYERS, 1.0f, 0.8f);
            return;
        }
        if (controller.link(member) == StorageControllerBlockEntity.LinkResult.OUT_OF_RANGE) {
            message(player, Component.translatable("lazystorage.wand.out_of_range", controller.distanceTo(pos), controller.rangeLabel()));
            return;
        }
        message(player, Component.translatable("lazystorage.wand.linked", controller.network().storages().size()));
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.6f);
    }

    /**
     * While held (either hand) with a controller selected, sends that controller's links to the player every
     * {@link #HIGHLIGHT_INTERVAL} ticks so the client can outline them.
     */
    @Override
    public void inventoryTick(ItemStack wand, net.minecraft.server.level.ServerLevel level, Entity entity,
                              net.minecraft.world.entity.@org.jspecify.annotations.Nullable EquipmentSlot slot) {
        if (!(entity instanceof ServerPlayer player) || level.getGameTime() % HIGHLIGHT_INTERVAL != 0
                || (player.getMainHandItem() != wand && player.getOffhandItem() != wand)) {
            return;
        }
        GlobalPos target = wand.get(ModRegistry.LINKED_CONTROLLER);
        if (target == null || !target.dimension().equals(level.dimension()) || !level.isLoaded(target.pos())
                || !(level.getBlockEntity(target.pos()) instanceof StorageControllerBlockEntity controller)) {
            return;
        }
        controller.network(); // prunes links to chests that were broken or replaced
        Services.PLATFORM.sendToPlayer(player, new LinkHighlightPayload(target.pos(), controller.linkedPositions()));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack wand = player.getItemInHand(hand);
        if (player.isShiftKeyDown() && wand.has(ModRegistry.LINKED_CONTROLLER)) {
            if (!level.isClientSide()) {
                wand.remove(ModRegistry.LINKED_CONTROLLER);
                message(player, Component.translatable("lazystorage.wand.cleared"));
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return stack.has(ModRegistry.LINKED_CONTROLLER);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display,
                                java.util.function.Consumer<Component> tooltip, TooltipFlag flag) {
        GlobalPos selected = stack.get(ModRegistry.LINKED_CONTROLLER);
        if (selected == null) {
            tooltip.accept(Component.translatable("lazystorage.wand.tooltip.unset").withStyle(ChatFormatting.GRAY));
        } else {
            BlockPos p = selected.pos();
            tooltip.accept(Component.translatable("lazystorage.wand.tooltip.set", p.getX(), p.getY(), p.getZ()).withStyle(ChatFormatting.AQUA));
            tooltip.accept(Component.translatable("lazystorage.wand.tooltip.howto").withStyle(ChatFormatting.GRAY));
        }
    }

    private static void message(Player player, Component text) {
        if (player != null) {
            player.sendOverlayMessage(text);
        }
    }
}
