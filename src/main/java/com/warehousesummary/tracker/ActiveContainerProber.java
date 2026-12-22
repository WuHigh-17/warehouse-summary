package com.warehousesummary.tracker;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import fi.dy.masa.malilib.util.GuiUtils;
import fi.dy.masa.malilib.util.InfoUtils;

import com.warehousesummary.WarehouseSummary;
import com.warehousesummary.aggregator.WarehouseAggregator;
import com.warehousesummary.cache.CachedItemRecord;
import com.warehousesummary.cache.ContainerSnapshot;
import com.warehousesummary.config.Configs;
import com.warehousesummary.data.WarehouseDataManager;
import com.warehousesummary.render.WarehouseOverlayRenderer;
import com.warehousesummary.selection.WarehouseRegion;

/**
 * Container auto-prober when the user enables the toggle.
 * - Multiplayer / fallback mode: serial, throttled, silent packet probing within vanilla reach,
 *   with optional suppression of container opening animations and open/close sounds.
 * - Singleplayer enhanced mode: periodic, thread-safe direct read of all loaded openable
 *   containers in the active warehouse region via the IntegratedServer.
 */
public class ActiveContainerProber
{
    private static final ActiveContainerProber INSTANCE = new ActiveContainerProber();
    private static final int RESPONSE_TIMEOUT_TICKS = 15;
    private static final int PLAYER_INVENTORY_SLOTS = 36;
    private static final int BLOCK_EVENT_SET_OPEN_COUNT = 1;
    private static final long ANIMATION_SUPPRESS_BEFORE_CLOSE_MS = 2500L;
    private static final long ANIMATION_SUPPRESS_AFTER_CLOSE_MS = 1200L;
    private static final double SOUND_SUPPRESS_MAX_DIST_SQ = 1.0;

    private enum State
    {
        IDLE,
        WAITING_OPEN,
        WAITING_CONTENT,
        COOLDOWN
    }

    private State state = State.IDLE;
    @Nullable private BlockPos activeTargetPos;
    private int probedContainerId = -1;
    private int stateTicks;
    private boolean sendingProbeInteraction;

    // Animation & sound suppression window for probed containers (includes double-chest twin pos)
    private final Map<BlockPos, Long> suppressedAnimationUntilMs = new HashMap<>();

    // Singleplayer direct periodic probe state
    private long lastSingleplayerScanMs;
    private boolean singleplayerScanInFlight;
    private boolean singleplayerImmediateScanRequested;
    @Nullable private String lastSingleplayerWarehouseId;
    private long scanGeneration;

    private ActiveContainerProber()
    {
    }

    public static ActiveContainerProber getInstance()
    {
        return INSTANCE;
    }

    public boolean isSendingProbeInteraction()
    {
        return this.sendingProbeInteraction;
    }

    public void requestImmediateSingleplayerScan()
    {
        this.singleplayerImmediateScanRequested = true;
    }

    public void reset()
    {
        this.state = State.IDLE;
        this.activeTargetPos = null;
        this.probedContainerId = -1;
        this.stateTicks = 0;
        this.sendingProbeInteraction = false;
        this.suppressedAnimationUntilMs.clear();
        this.lastSingleplayerScanMs = 0L;
        this.singleplayerScanInFlight = false;
        this.singleplayerImmediateScanRequested = false;
        this.lastSingleplayerWarehouseId = null;
        ++this.scanGeneration;
    }

    public boolean isSingleplayerDirectProbeActive(Minecraft mc)
    {
        return Configs.Generic.SINGLEPLAYER_DIRECT_PROBE.getBooleanValue() &&
               mc.hasSingleplayerServer() &&
               mc.getSingleplayerServer() != null;
    }

    public void onClientTick(Minecraft mc)
    {
        this.pruneExpiredSuppressions(System.currentTimeMillis());

        if (!Configs.Toggles.MOD_ENABLED.getBooleanValue() ||
            !Configs.Toggles.AUTO_PROBE_NEARBY_CONTAINERS.getBooleanValue())
        {
            if (this.state != State.IDLE)
            {
                this.abortAndCloseIfNeeded(mc);
            }

            this.lastSingleplayerScanMs = 0L;
            this.lastSingleplayerWarehouseId = null;
            this.singleplayerImmediateScanRequested = false;
            return;
        }

        if (mc.level == null || mc.player == null)
        {
            this.reset();
            return;
        }

        if (this.isSingleplayerDirectProbeActive(mc))
        {
            if (this.state != State.IDLE)
            {
                this.abortAndCloseIfNeeded(mc);
            }

            this.tickSingleplayerDirectProbe(mc);
            return;
        }

        if (mc.gameMode == null || mc.getConnection() == null)
        {
            this.reset();
            return;
        }

        // Pause cleanly if player opened any GUI, is sneaking, using an item, or in spectator
        if (GuiUtils.getCurrentScreen() != null ||
            mc.player.isShiftKeyDown() ||
            mc.player.isUsingItem() ||
            mc.player.isSpectator())
        {
            if (this.state == State.WAITING_OPEN || this.state == State.WAITING_CONTENT)
            {
                this.abortAndCloseIfNeeded(mc);
            }
            return;
        }

        switch (this.state)
        {
            case COOLDOWN:
                ++this.stateTicks;
                if (this.stateTicks >= Math.max(1, Configs.Generic.PROBE_INTERVAL_TICKS.getIntegerValue()))
                {
                    this.state = State.IDLE;
                    this.stateTicks = 0;
                }
                break;

            case WAITING_OPEN:
            case WAITING_CONTENT:
                ++this.stateTicks;
                if (this.stateTicks >= RESPONSE_TIMEOUT_TICKS)
                {
                    BlockPos failedPos = this.activeTargetPos;
                    this.abortAndCloseIfNeeded(mc);

                    if (failedPos != null)
                    {
                        ContainerFilter.recordProbeFailure(mc.level, failedPos);
                        WarehouseOverlayRenderer.getInstance().forceRefreshUnscannedCache();
                    }

                    this.enterCooldown();
                }
                break;

            case IDLE:
                BlockPos target = this.findNextTarget(mc);

                if (target != null)
                {
                    this.sendProbeInteract(mc, target);
                }
                break;
        }
    }

    // -------------------------------------------------------------------------
    // Singleplayer Direct Full-Region Periodic Probing
    // -------------------------------------------------------------------------

    private void tickSingleplayerDirectProbe(Minecraft mc)
    {
        if (this.singleplayerScanInFlight || mc.level == null)
        {
            return;
        }

        WarehouseRegion active = WarehouseDataManager.getInstance().getActiveWarehouse();

        if (active == null || !active.isComplete())
        {
            this.lastSingleplayerWarehouseId = null;
            return;
        }

        long now = System.currentTimeMillis();
        long intervalMs = Math.max(1, Configs.Generic.SINGLEPLAYER_PROBE_INTERVAL_SECONDS.getIntegerValue()) * 1000L;
        boolean warehouseChanged = !active.getId().equals(this.lastSingleplayerWarehouseId);

        if (!warehouseChanged &&
            !this.singleplayerImmediateScanRequested &&
            this.lastSingleplayerScanMs > 0L &&
            (now - this.lastSingleplayerScanMs) < intervalMs)
        {
            return;
        }

        IntegratedServer server = mc.getSingleplayerServer();

        if (server == null || server.isStopped())
        {
            return;
        }

        this.lastSingleplayerScanMs = now;
        this.lastSingleplayerWarehouseId = active.getId();
        this.singleplayerImmediateScanRequested = false;

        // Reuse the exact same container filter rules on the client thread (type, ignored blocks, blacklist, physical openability)
        Set<BlockPos> candidateSet = WarehouseAggregator.scanLoadedContainersInRegion(mc.level, active);

        if (candidateSet.isEmpty())
        {
            return;
        }

        List<BlockPos> targets = new ArrayList<>(candidateSet);
        ResourceKey<Level> dimensionKey = mc.level.dimension();
        String warehouseName = active.getName();
        long generation = this.scanGeneration;

        this.singleplayerScanInFlight = true;

        server.execute(() -> {
            List<ScannedContainerData> scanned = new ArrayList<>(targets.size());

            try
            {
                ServerLevel serverLevel = server.getLevel(dimensionKey);

                if (serverLevel != null)
                {
                    for (BlockPos pos : targets)
                    {
                        if (server.isStopped())
                        {
                            return;
                        }

                        if (!serverLevel.hasChunkAt(pos))
                        {
                            continue;
                        }

                        BlockEntity be = serverLevel.getBlockEntity(pos);

                        if (!(be instanceof BaseContainerBlockEntity container))
                        {
                            continue;
                        }

                        // Skip ungenerated natural loot containers so we never prematurely unpack loot tables
                        if (be instanceof RandomizableContainerBlockEntity randomizable && randomizable.getLootTable() != null)
                        {
                            continue;
                        }

                        BlockState state = serverLevel.getBlockState(pos);
                        Identifier blockKey = BuiltInRegistries.BLOCK.getKey(state.getBlock());
                        String blockId = blockKey != null ? blockKey.toString() : "minecraft:chest";

                        int size = container.getContainerSize();
                        List<ItemStack> stacks = new ArrayList<>(size);

                        for (int i = 0; i < size; ++i)
                        {
                            stacks.add(container.getItem(i));
                        }

                        List<CachedItemRecord> records = ContainerInteractionTracker.extractRecordsFromStacks(stacks);
                        scanned.add(new ScannedContainerData(pos, blockId, records));
                    }
                }
            }
            catch (Throwable t)
            {
                WarehouseSummary.LOGGER.error("Singleplayer direct container scan failed", t);
                mc.execute(() -> {
                    if (generation == this.scanGeneration)
                    {
                        this.singleplayerScanInFlight = false;
                    }
                });
                return;
            }

            mc.execute(() -> this.applySingleplayerScanResults(mc, generation, dimensionKey, warehouseName, targets.size(), scanned));
        });
    }

    private void applySingleplayerScanResults(Minecraft mc,
                                              long generation,
                                              ResourceKey<Level> dimensionKey,
                                              String warehouseName,
                                              int totalTargets,
                                              List<ScannedContainerData> scanned)
    {
        if (generation != this.scanGeneration)
        {
            return;
        }

        this.singleplayerScanInFlight = false;

        if (mc.level == null ||
            !mc.level.dimension().equals(dimensionKey) ||
            !Configs.Toggles.MOD_ENABLED.getBooleanValue() ||
            !Configs.Toggles.AUTO_PROBE_NEARBY_CONTAINERS.getBooleanValue() ||
            !this.isSingleplayerDirectProbeActive(mc))
        {
            return;
        }

        WarehouseDataManager manager = WarehouseDataManager.getInstance();
        long now = System.currentTimeMillis();
        int changedCount = 0;
        int newlyRecordedCount = 0;

        for (ScannedContainerData data : scanned)
        {
            if (manager.isPosInActiveBlacklist(data.pos()))
            {
                continue;
            }

            ContainerSnapshot existing = manager.getSnapshot(data.pos());
            boolean isNew = (existing == null);
            boolean contentChanged = isNew ||
                                     !existing.getBlockId().equals(data.blockId()) ||
                                     !existing.getItems().equals(data.records());

            if (contentChanged)
            {
                ++changedCount;

                if (isNew)
                {
                    ++newlyRecordedCount;
                }
            }

            manager.putContainerSnapshot(new ContainerSnapshot(data.pos(), data.blockId(), now, data.records()), false);
        }

        if (changedCount > 0)
        {
            manager.saveCurrentDimensionData();
            WarehouseOverlayRenderer.getInstance().forceRefreshUnscannedCache();

            WarehouseSummary.debugLog("Singleplayer direct scan updated {} container(s) ({} newly recorded) out of {} in '{}'",
                    changedCount, newlyRecordedCount, totalTargets, warehouseName);

            if (newlyRecordedCount > 0)
            {
                InfoUtils.printActionbarMessage("warehouse_summary.message.singleplayer_probe_updated",
                        warehouseName, String.valueOf(scanned.size()), String.valueOf(totalTargets));
            }
        }
    }

    // -------------------------------------------------------------------------
    // Probe Container Animation & Sound Suppression
    // -------------------------------------------------------------------------

    private boolean isAnimationSuppressionEnabled()
    {
        return Configs.Toggles.MOD_ENABLED.getBooleanValue() &&
               Configs.Visuals.SUPPRESS_PROBE_CONTAINER_ANIMATION.getBooleanValue();
    }

    private void registerSuppressedPos(@Nullable ClientLevel level, @Nullable BlockPos pos, long durationMs)
    {
        if (pos == null || durationMs <= 0L)
        {
            return;
        }

        long expireAt = System.currentTimeMillis() + durationMs;
        BlockPos immutable = pos.immutable();
        this.suppressedAnimationUntilMs.merge(immutable, expireAt, Math::max);

        BlockPos connected = ContainerFilter.getConnectedDoubleChestPos(level, immutable);

        if (connected != null)
        {
            this.suppressedAnimationUntilMs.merge(connected, expireAt, Math::max);
        }
    }

    public void clearSuppressedPos(@Nullable ClientLevel level, @Nullable BlockPos pos)
    {
        if (pos == null || this.suppressedAnimationUntilMs.isEmpty())
        {
            return;
        }

        this.suppressedAnimationUntilMs.remove(pos);
        BlockPos connected = ContainerFilter.getConnectedDoubleChestPos(level, pos);

        if (connected != null)
        {
            this.suppressedAnimationUntilMs.remove(connected);
        }
    }

    private boolean isPosAnimationSuppressed(@Nullable BlockPos pos)
    {
        if (pos == null || this.suppressedAnimationUntilMs.isEmpty())
        {
            return false;
        }

        long now = System.currentTimeMillis();
        Long expireAt = this.suppressedAnimationUntilMs.get(pos);

        if (expireAt == null)
        {
            return false;
        }

        if (expireAt < now)
        {
            this.suppressedAnimationUntilMs.remove(pos);
            return false;
        }

        return true;
    }

    private void pruneExpiredSuppressions(long now)
    {
        if (this.suppressedAnimationUntilMs.isEmpty())
        {
            return;
        }

        Iterator<Map.Entry<BlockPos, Long>> it = this.suppressedAnimationUntilMs.entrySet().iterator();

        while (it.hasNext())
        {
            if (it.next().getValue() < now)
            {
                it.remove();
            }
        }
    }

    /**
     * Suppresses chest / trapped chest / copper chest / shulker box opening and closing animations
     * for containers currently being scanned by Auto Probe.
     */
    public boolean shouldSuppressBlockEvent(ClientboundBlockEventPacket packet)
    {
        if (!this.isAnimationSuppressionEnabled() || packet.getB0() != BLOCK_EVENT_SET_OPEN_COUNT)
        {
            return false;
        }

        return this.isPosAnimationSuppressed(packet.getPos());
    }

    /**
     * Suppresses barrel OPEN=true block state transitions for containers currently being scanned by Auto Probe.
     */
    public boolean shouldSuppressBlockStateUpdate(ClientLevel level, BlockPos pos, BlockState newState)
    {
        if (!this.isAnimationSuppressionEnabled() || !this.isPosAnimationSuppressed(pos))
        {
            return false;
        }

        if (!(newState.getBlock() instanceof BarrelBlock) || !newState.getValue(BarrelBlock.OPEN))
        {
            return false;
        }

        BlockState current = level.getBlockState(pos);

        return current.getBlock() == newState.getBlock() &&
               !current.getValue(BarrelBlock.OPEN) &&
               current.getValue(BarrelBlock.FACING) == newState.getValue(BarrelBlock.FACING);
    }

    /**
     * Suppresses container open/close block sounds originating from containers in the active probe suppression window.
     */
    public boolean shouldSuppressSoundEvent(ClientboundSoundPacket packet)
    {
        if (!this.isAnimationSuppressionEnabled() ||
            packet.getSource() != SoundSource.BLOCKS ||
            this.suppressedAnimationUntilMs.isEmpty())
        {
            return false;
        }

        SoundEvent sound = packet.getSound().value();

        if (sound == null || !isContainerOpenCloseSound(sound))
        {
            return false;
        }

        long now = System.currentTimeMillis();
        double sx = packet.getX();
        double sy = packet.getY();
        double sz = packet.getZ();

        Iterator<Map.Entry<BlockPos, Long>> it = this.suppressedAnimationUntilMs.entrySet().iterator();

        while (it.hasNext())
        {
            Map.Entry<BlockPos, Long> entry = it.next();

            if (entry.getValue() < now)
            {
                it.remove();
                continue;
            }

            BlockPos pos = entry.getKey();
            double dx = sx - (pos.getX() + 0.5);
            double dy = sy - (pos.getY() + 0.5);
            double dz = sz - (pos.getZ() + 0.5);

            if ((dx * dx + dy * dy + dz * dz) <= SOUND_SUPPRESS_MAX_DIST_SQ)
            {
                return true;
            }
        }

        return false;
    }

    private static boolean isContainerOpenCloseSound(SoundEvent sound)
    {
        Identifier location = sound.location();

        if (location == null)
        {
            return false;
        }

        String path = location.getPath().toLowerCase(Locale.ROOT);

        if (path.contains("ender_chest"))
        {
            return false;
        }

        boolean isContainer = path.contains("chest") || path.contains("barrel") || path.contains("shulker_box");
        boolean isOpenClose = path.endsWith(".open") || path.endsWith(".close") || path.endsWith(".locked");

        return isContainer && isOpenClose;
    }

    // -------------------------------------------------------------------------
    // Multiplayer / Fallback Serial Packet Probing
    // -------------------------------------------------------------------------

    /**
     * Called on the main client thread from MixinClientPacketListener#handleOpenScreen.
     * Returns true if this screen open belongs to our active probe and should be cancelled silently.
     */
    public boolean onOpenScreenPacket(ClientboundOpenScreenPacket packet)
    {
        if (this.state != State.WAITING_OPEN || this.activeTargetPos == null)
        {
            return false;
        }

        this.probedContainerId = packet.getContainerId();
        this.state = State.WAITING_CONTENT;
        this.stateTicks = 0;
        WarehouseSummary.debugLog("Auto-probe intercepted OpenScreen (containerId={}) for {}", this.probedContainerId, this.activeTargetPos);
        return true;
    }

    /**
     * Called on the main client thread from MixinClientPacketListener#handleContainerContent.
     * Returns true if this content packet belongs to our active probe and was consumed silently.
     */
    public boolean onContainerContentPacket(Minecraft mc, ClientboundContainerSetContentPacket packet)
    {
        if (this.state != State.WAITING_CONTENT || this.activeTargetPos == null)
        {
            return false;
        }

        if (packet.containerId() != this.probedContainerId)
        {
            return false;
        }

        BlockPos targetPos = this.activeTargetPos;
        int containerId = this.probedContainerId;

        if (mc.level != null)
        {
            List<ItemStack> allItems = packet.items();
            List<ItemStack> containerStacks = allItems.size() > PLAYER_INVENTORY_SLOTS
                    ? allItems.subList(0, allItems.size() - PLAYER_INVENTORY_SLOTS)
                    : allItems;

            ContainerInteractionTracker.saveContainerStacks(mc.level, targetPos, containerStacks, true);
            WarehouseOverlayRenderer.getInstance().forceRefreshUnscannedCache();
            this.notifyProbeProgress(mc);
        }

        ClientPacketListener conn = mc.getConnection();

        if (conn != null && containerId >= 0)
        {
            this.registerSuppressedPos(mc.level, targetPos, ANIMATION_SUPPRESS_AFTER_CLOSE_MS);
            conn.send(new ServerboundContainerClosePacket(containerId));
        }

        WarehouseSummary.debugLog("Auto-probe recorded {} and closed containerId={}", targetPos, containerId);
        this.enterCooldown();
        return true;
    }

    private void notifyProbeProgress(Minecraft mc)
    {
        WarehouseRegion active = WarehouseDataManager.getInstance().getActiveWarehouse();

        if (mc.level == null || active == null || !active.isComplete())
        {
            return;
        }

        Set<BlockPos> loaded = WarehouseAggregator.scanLoadedContainersInRegion(mc.level, active);
        Map<BlockPos, ContainerSnapshot> cached = WarehouseDataManager.getInstance().getAllCachedSnapshots();
        int total = loaded.size();
        int recorded = 0;

        for (BlockPos pos : loaded)
        {
            if (cached.containsKey(pos))
            {
                ++recorded;
            }
        }

        InfoUtils.printActionbarMessage("warehouse_summary.message.auto_probe_progress",
                active.getName(), String.valueOf(recorded), String.valueOf(total));
    }

    @Nullable
    private BlockPos findNextTarget(Minecraft mc)
    {
        WarehouseRegion active = WarehouseDataManager.getInstance().getActiveWarehouse();

        if (active == null || !active.isComplete() || mc.level == null || mc.player == null)
        {
            return null;
        }

        double reach = Math.max(1.0, Math.min(4.5, mc.player.blockInteractionRange() - 0.1));
        double reachSq = reach * reach;
        Vec3 eyePos = mc.player.getEyePosition();

        int refreshMinutes = Configs.Generic.PROBE_REFRESH_MINUTES.getIntegerValue();
        long refreshThresholdMs = refreshMinutes > 0 ? (long) refreshMinutes * 60_000L : 0L;
        long now = System.currentTimeMillis();
        boolean requireLos = Configs.Generic.PROBE_REQUIRE_LINE_OF_SIGHT.getBooleanValue();

        Set<BlockPos> loadedContainers = WarehouseAggregator.scanLoadedContainersInRegion(mc.level, active);
        Map<BlockPos, ContainerSnapshot> cached = WarehouseDataManager.getInstance().getAllCachedSnapshots();

        BlockPos bestPos = null;
        double bestDistSq = Double.MAX_VALUE;

        for (BlockPos pos : loadedContainers)
        {
            if (!ContainerFilter.isEligibleForAutoProbe(mc.level, pos))
            {
                continue;
            }

            ContainerSnapshot snapshot = cached.get(pos);

            if (snapshot != null)
            {
                if (refreshThresholdMs <= 0L || (now - snapshot.getUpdatedAtMillis()) < refreshThresholdMs)
                {
                    continue;
                }
            }

            Vec3 center = Vec3.atCenterOf(pos);
            double distSq = eyePos.distanceToSqr(center);

            if (distSq > reachSq || distSq >= bestDistSq)
            {
                continue;
            }

            if (requireLos && !this.hasClearLineOfSight(mc, eyePos, pos, center))
            {
                continue;
            }

            bestDistSq = distSq;
            bestPos = pos;
        }

        return bestPos;
    }

    private boolean hasClearLineOfSight(Minecraft mc, Vec3 eyePos, BlockPos targetPos, Vec3 targetCenter)
    {
        if (mc.level == null || mc.player == null)
        {
            return false;
        }

        BlockHitResult hit = mc.level.clip(new ClipContext(
                eyePos, targetCenter, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));

        if (hit.getType() != HitResult.Type.BLOCK)
        {
            return true;
        }

        BlockPos hitPos = hit.getBlockPos();

        if (hitPos.equals(targetPos))
        {
            return true;
        }

        BlockPos connected = ContainerFilter.getConnectedDoubleChestPos(mc.level, targetPos);
        return connected != null && hitPos.equals(connected);
    }

    private void sendProbeInteract(Minecraft mc, BlockPos targetPos)
    {
        if (mc.player == null || mc.gameMode == null || mc.level == null)
        {
            return;
        }

        Vec3 eyePos = mc.player.getEyePosition();
        Vec3 center = Vec3.atCenterOf(targetPos);
        Direction face = getClosestFaceTowardEye(eyePos, center);
        Vec3 hitVec = new Vec3(
                center.x + face.getStepX() * 0.5,
                center.y + face.getStepY() * 0.5,
                center.z + face.getStepZ() * 0.5
        );
        BlockHitResult hitResult = new BlockHitResult(hitVec, face, targetPos, false);

        this.activeTargetPos = targetPos.immutable();
        this.probedContainerId = -1;
        this.state = State.WAITING_OPEN;
        this.stateTicks = 0;

        this.registerSuppressedPos(mc.level, this.activeTargetPos, ANIMATION_SUPPRESS_BEFORE_CLOSE_MS);
        this.sendingProbeInteraction = true;

        try
        {
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hitResult);
        }
        finally
        {
            this.sendingProbeInteraction = false;
        }

        WarehouseSummary.debugLog("Auto-probe sent useItemOn for {}", this.activeTargetPos);
    }

    private static Direction getClosestFaceTowardEye(Vec3 eyePos, Vec3 center)
    {
        double dx = eyePos.x - center.x;
        double dy = eyePos.y - center.y;
        double dz = eyePos.z - center.z;
        double ax = Math.abs(dx);
        double ay = Math.abs(dy);
        double az = Math.abs(dz);

        if (ax >= ay && ax >= az)
        {
            return dx >= 0 ? Direction.EAST : Direction.WEST;
        }
        else if (ay >= ax && ay >= az)
        {
            return dy >= 0 ? Direction.UP : Direction.DOWN;
        }
        else
        {
            return dz >= 0 ? Direction.SOUTH : Direction.NORTH;
        }
    }

    private void abortAndCloseIfNeeded(Minecraft mc)
    {
        if (this.activeTargetPos != null)
        {
            this.registerSuppressedPos(mc.level, this.activeTargetPos, ANIMATION_SUPPRESS_AFTER_CLOSE_MS);
        }

        if (this.probedContainerId >= 0 && mc.getConnection() != null)
        {
            mc.getConnection().send(new ServerboundContainerClosePacket(this.probedContainerId));
        }

        this.activeTargetPos = null;
        this.probedContainerId = -1;
        this.state = State.IDLE;
        this.stateTicks = 0;
    }

    private void enterCooldown()
    {
        this.activeTargetPos = null;
        this.probedContainerId = -1;
        this.state = State.COOLDOWN;
        this.stateTicks = 0;
    }

    private record ScannedContainerData(BlockPos pos, String blockId, List<CachedItemRecord> records)
    {
    }
}
