package com.lazystorage.storage;

import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import com.lazystorage.chest.LazyChestBlockEntity;
import com.lazystorage.registry.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The core of a storage network (SPEC.md 3.1). Holds the positions of the chests and connectors linked to it, in
 * link order, and its Range Upgrade tier. Where items go is decided by {@link StorageNetwork#insertionOrder}.
 * <p>
 * Each member also remembers its controller ({@link NetworkMember#controllerPos()}); a link only counts when both
 * sides agree, so a member re-linked to another controller drops out of this one automatically, even if this
 * controller was unloaded at the time.
 */
public class StorageControllerBlockEntity extends BlockEntity {

    public enum LinkResult { LINKED, OUT_OF_RANGE }

    private final Set<BlockPos> links = new LinkedHashSet<>();
    private int rangeTier;
    /** Merged contents, shared by every open terminal for up to {@link ControllerMenu#REFRESH_TICKS} ticks. */
    @Nullable
    private List<NetworkEntry> contentsCache;
    private int contentsStorageCount;
    private long contentsTick;
    /** A linked Lazy Chest changed since the last rebuild (see {@link #contentsChanged}). */
    private boolean contentsStale;
    /**
     * Who placed the controller (null for controllers placed before this was recorded). Only they auto-link
     * storages by placing them next to the network (decision 66); everyone else uses the Linking Wand, which claim
     * mods protect because it needs right-clicks on both blocks.
     */
    @Nullable
    private java.util.UUID owner;
    /** The running Sort All, if any (not saved: an unloaded controller simply stops sorting). */
    @Nullable
    private SortAllJob sortJob;

    public StorageControllerBlockEntity(BlockPos pos, BlockState state) {
        super(ModRegistry.STORAGE_CONTROLLER_BE, pos, state);
    }

    // ---- range ------------------------------------------------------------------------------------------------

    public int rangeTier() {
        return rangeTier;
    }

    /** Link range in blocks; {@link Integer#MAX_VALUE} means the whole dimension. */
    public int range() {
        return ControllerUpgrades.range(rangeTier);
    }

    public Component rangeLabel() {
        return ControllerUpgrades.rangeLabel(rangeTier);
    }

    /** Applies one Range Upgrade. Returns false when already at the top tier. */
    public boolean upgradeRange() {
        if (rangeTier >= ControllerUpgrades.MAX_RANGE_TIER) {
            return false;
        }
        rangeTier++;
        setChanged();
        return true;
    }

    public boolean inRange(BlockPos pos) {
        return ControllerUpgrades.isUnlimited(rangeTier) || pos.distSqr(worldPosition) <= (double) range() * range();
    }

    public int distanceTo(BlockPos pos) {
        return (int) Math.round(Math.sqrt(pos.distSqr(worldPosition)));
    }

    // ---- links ------------------------------------------------------------------------------------------------

    public boolean isLinked(BlockPos pos) {
        return links.contains(pos);
    }

    public int linkCount() {
        return links.size();
    }

    /** Every linked position, including chests that are currently offline (unloaded). */
    public List<BlockPos> linkedPositions() {
        return List.copyOf(links);
    }

    /** Links a chest or connector, taking it away from any other controller it belonged to. */
    public LinkResult link(NetworkMember member) {
        BlockPos pos = member.memberPos();
        if (!inRange(pos)) {
            return LinkResult.OUT_OF_RANGE;
        }
        BlockPos previous = member.controllerPos();
        if (previous != null && !previous.equals(worldPosition)) {
            if (level != null && level.isLoaded(previous) && level.getBlockEntity(previous) instanceof StorageControllerBlockEntity old) {
                old.links.remove(pos);
                old.setChanged();
            }
            // Its priority was its place in the old network (decision 80): start at the bottom of its role here.
            member.setRules(member.rules().withPriority(0));
        }
        links.add(pos.immutable());
        member.setControllerPos(worldPosition);
        setChanged();
        return LinkResult.LINKED;
    }

    /**
     * Decision 80: every loaded member gets its own priority, matching its place in the Chest Manager (role order
     * Filtered, Overflow, General, Manual; then current priority, highest first; then name). The first gets the
     * highest number. Called when the Chest Manager is shown and after a drag, so new storages join at the bottom of
     * their role and nothing ever ties. Storages in unloaded chunks keep theirs.
     */
    public void normalizePriorities() {
        if (level == null) {
            return;
        }
        List<NetworkMember> members = new ArrayList<>();
        for (BlockPos pos : links) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof NetworkMember member
                    && worldPosition.equals(member.controllerPos())) {
                members.add(member);
            }
        }
        members.sort(MANAGER_ORDER);
        for (int i = 0; i < members.size(); i++) {
            NetworkMember member = members.get(i);
            int priority = members.size() - i;
            if (member.rules().priority() != priority) {
                member.setRules(member.rules().withPriority(priority));
            }
        }
    }

    /** The Chest Manager's order (the client sorts its rows the same way). */
    public static final java.util.Comparator<NetworkMember> MANAGER_ORDER = java.util.Comparator
            .<NetworkMember>comparingInt(m -> m.rules().role().managerRank())
            .thenComparing(java.util.Comparator.<NetworkMember>comparingInt(m -> m.rules().priority()).reversed())
            .thenComparing(m -> m.displayLabel().getString().toLowerCase(java.util.Locale.ROOT))
            .thenComparingLong(m -> m.memberPos().asLong());

    public void unlink(BlockPos pos) {
        if (links.remove(pos)) {
            setChanged();
        }
        if (level != null && level.isLoaded(pos) && level.getBlockEntity(pos) instanceof NetworkMember member
                && worldPosition.equals(member.controllerPos())) {
            member.setControllerPos(null);
            member.setRules(member.rules().withPriority(0)); // its place in this network no longer means anything
        }
    }

    /**
     * The storages reachable right now: linked Lazy Chests, and the inventories linked connectors face.
     * <ul>
     *     <li>Links whose chunk is loaded but no longer hold a member belonging to this controller (broken,
     *     replaced, or re-linked elsewhere) are pruned.</li>
     *     <li>Links in unloaded chunks, and connectors facing no inventory, are kept but skipped: offline, not lost.</li>
     *     <li>Each inventory is counted once, even if several links reach it.</li>
     * </ul>
     */
    public StorageNetwork network() {
        List<NetworkStorage> storages = new ArrayList<>();
        List<BlockPos> members = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        List<BlockPos> stale = new ArrayList<>();
        if (level != null) {
            for (BlockPos pos : links) {
                if (!level.isLoaded(pos)) {
                    continue;
                }
                BlockEntity be = level.getBlockEntity(pos);
                if (!(be instanceof NetworkMember member) || !worldPosition.equals(member.controllerPos())) {
                    stale.add(pos);
                    continue;
                }
                NetworkStorage storage = be instanceof LazyChestBlockEntity chest ? new LazyChestStorage(chest)
                        : be instanceof StorageConnectorBlockEntity connector ? connector.storage() : null;
                if (storage != null && seen.add(storage.pos())) {
                    storages.add(storage);
                    members.add(pos);
                }
            }
        }
        if (!stale.isEmpty()) {
            stale.forEach(links::remove);
            setChanged();
        }
        return new StorageNetwork(storages, members);
    }

    /**
     * The merged contents, rebuilt at most once per {@link ControllerMenu#REFRESH_TICKS} ticks however many players
     * have a terminal open (a rebuild visits every slot of every storage). Terminal actions call
     * {@link #invalidateContents} so their own changes show at once.
     */
    public List<NetworkEntry> cachedContents() {
        long now = level == null ? 0 : level.getGameTime();
        long age = now - contentsTick;
        if (contentsCache == null || age >= ControllerMenu.REFRESH_TICKS || age < 0
                || contentsStale && age >= ControllerMenu.QUICK_REFRESH_TICKS) {
            contentsStale = false;
            StorageNetwork network = network();
            contentsCache = network.contents();
            contentsStorageCount = network.storages().size();
            contentsTick = now;
        }
        return contentsCache;
    }

    /** How many storages {@link #cachedContents} came from. */
    public int cachedStorageCount() {
        cachedContents();
        return contentsStorageCount;
    }

    public void invalidateContents() {
        contentsCache = null;
    }

    /**
     * A linked Lazy Chest's contents changed (a player, hopper or another mod): open terminals refresh within
     * {@link ControllerMenu#QUICK_REFRESH_TICKS} ticks instead of waiting for the next regular check. Other storages
     * (through Connectors) can't tell us, so they are still checked every {@link ControllerMenu#REFRESH_TICKS} ticks.
     */
    public void contentsChanged() {
        contentsStale = true;
    }

    /** True while a {@link #contentsChanged} hasn't been picked up by a rebuild yet. */
    public boolean contentsPending() {
        return contentsStale;
    }

    // ---- Sort All (SPEC.md 6.3) ----------------------------------------------------------------------------------

    /** Starts Sort All. Returns false if one is already running. */
    public boolean startSortAll(@Nullable ServerPlayer player) {
        if (sortJob != null) {
            return false;
        }
        sortJob = new SortAllJob(network(), player == null ? null : player.getUUID());
        return true;
    }

    /** Sort All progress 0-100, or -1 when not sorting. */
    public int sortProgress() {
        return sortJob == null ? -1 : sortJob.progress();
    }

    /** Runs a whole Sort All at once and returns it (GameTests). */
    public SortAllJob sortAllNow() {
        SortAllJob job = new SortAllJob(network(), null);
        // Capped, so a Sort All that never finished would fail its GameTest instead of hanging the server.
        for (int step = 0; !job.tick(this, Long.MAX_VALUE); step++) {
            if (step > 1_000_000) {
                throw new IllegalStateException("Sort All did not finish");
            }
        }
        return job;
    }

    public void serverTick() {
        Smelters.tick(this);
        if (sortJob != null && sortJob.tick(this, com.lazystorage.config.ServerConfig.sortAllBudgetNanos())) {
            SortAllJob done = sortJob;
            sortJob = null;
            if (done.starter() != null && level != null && level.getServer() != null) {
                ServerPlayer player = level.getServer().getPlayerList().getPlayer(done.starter());
                if (player != null) {
                    player.sendSystemMessage(done.report());
                    player.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                            net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP),
                            net.minecraft.sounds.SoundSource.BLOCKS,
                            player.getX(), player.getY(), player.getZ(), 0.3f, 1.6f, player.getRandom().nextLong()));
                }
            }
        }
    }

    // ---- persistence ------------------------------------------------------------------------------------------

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        links.clear();
        for (long packed : input.read("Links", com.mojang.serialization.Codec.LONG_STREAM).map(java.util.stream.LongStream::toArray)
                .orElse(new long[0])) {
            links.add(BlockPos.of(packed));
        }
        rangeTier = Math.max(0, Math.min(input.getIntOr("RangeTier", 0), ControllerUpgrades.MAX_RANGE_TIER));
        owner = input.read("Owner", net.minecraft.core.UUIDUtil.CODEC).orElse(null);
    }

    @Nullable
    public java.util.UUID owner() {
        return owner;
    }

    public void setOwner(@Nullable java.util.UUID owner) {
        this.owner = owner;
        setChanged();
    }

    /** Whether placing a storage next to this network may link it for {@code placer} (decision 66). */
    public boolean allowsAutoLink(@Nullable net.minecraft.world.entity.LivingEntity placer) {
        return owner == null || placer != null && owner.equals(placer.getUUID());
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("Links", com.mojang.serialization.Codec.LONG_STREAM, links.stream().mapToLong(BlockPos::asLong));
        output.putInt("RangeTier", rangeTier);
        output.storeNullable("Owner", net.minecraft.core.UUIDUtil.CODEC, owner);
    }

    /** Upgrades travel with the controller item (links don't: a re-placed controller starts unlinked). */
    @Override
    protected void applyImplicitComponents(DataComponentGetter input) {
        super.applyImplicitComponents(input);
        rangeTier = input.getOrDefault(ModRegistry.CONTROLLER_UPGRADES, ControllerUpgrades.DEFAULT).rangeTier();
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        ControllerUpgrades upgrades = new ControllerUpgrades(rangeTier);
        if (!upgrades.isDefault()) {
            builder.set(ModRegistry.CONTROLLER_UPGRADES, upgrades);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void removeComponentsFromTag(ValueOutput output) {
        super.removeComponentsFromTag(output);
        output.discard("RangeTier");
    }
}
