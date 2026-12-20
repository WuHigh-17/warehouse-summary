package com.warehousesummary.tracker;

import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import fi.dy.masa.malilib.util.GuiUtils;
import fi.dy.masa.malilib.util.InfoUtils;

import com.warehousesummary.WarehouseSummary;
import com.warehousesummary.aggregator.WarehouseAggregator;
import com.warehousesummary.cache.ContainerSnapshot;
import com.warehousesummary.config.Configs;
import com.warehousesummary.data.WarehouseDataManager;
import com.warehousesummary.render.WarehouseOverlayRenderer;
import com.warehousesummary.selection.WarehouseRegion;

/**
 * Serial, throttled, silent container auto-prober when the user enables the toggle.
 * Operates strictly within vanilla reach, pauses when sneaking/using items/in GUI,
 * intercepts OpenScreen + ContainerSetContent silently on the main thread, and
 * immediately closes the container on the server.
 */
public class ActiveContainerProber
{
    private static final ActiveContainerProber INSTANCE = new ActiveContainerProber();
    private static final int RESPONSE_TIMEOUT_TICKS = 15;
    private static final int PLAYER_INVENTORY_SLOTS = 36;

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

    public void reset()
    {
        this.state = State.IDLE;
        this.activeTargetPos = null;
        this.probedContainerId = -1;
        this.stateTicks = 0;
        this.sendingProbeInteraction = false;
    }

    public void onClientTick(Minecraft mc)
    {
        if (!Configs.Toggles.MOD_ENABLED.getBooleanValue() ||
            !Configs.Toggles.AUTO_PROBE_NEARBY_CONTAINERS.getBooleanValue())
        {
            if (this.state != State.IDLE)
            {
                this.abortAndCloseIfNeeded(mc);
            }
            return;
        }

        if (mc.level == null || mc.player == null || mc.gameMode == null || mc.getConnection() == null)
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
        if (mc.player == null || mc.gameMode == null)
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
}
