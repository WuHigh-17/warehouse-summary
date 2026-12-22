package com.warehousesummary.tracker;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

import fi.dy.masa.malilib.util.GuiUtils;
import fi.dy.masa.malilib.util.InventoryUtils;

import com.warehousesummary.WarehouseSummary;
import com.warehousesummary.cache.CachedItemRecord;
import com.warehousesummary.cache.CachedItemRecord.SourceType;
import com.warehousesummary.cache.ContainerSnapshot;
import com.warehousesummary.data.WarehouseDataManager;

public class ContainerInteractionTracker
{
    private static final ContainerInteractionTracker INSTANCE = new ContainerInteractionTracker();
    private static final long INTERACTION_TIMEOUT_MS = 5000L;
    private static final int MAX_NESTED_DEPTH = 3;

    @Nullable private BlockPos pendingInteractedPos;
    private long pendingInteractionTimeMs;

    @Nullable private BlockPos boundContainerPos;
    private int boundContainerId = -1;
    private int syncTickCounter;

    private ContainerInteractionTracker()
    {
    }

    public static ContainerInteractionTracker getInstance()
    {
        return INSTANCE;
    }

    public void reset()
    {
        this.pendingInteractedPos = null;
        this.pendingInteractionTimeMs = 0L;
        this.boundContainerPos = null;
        this.boundContainerId = -1;
        this.syncTickCounter = 0;
    }

    public void recordBlockInteraction(ClientLevel level, BlockPos pos)
    {
        if (WarehouseDataManager.isTrackableContainer(level, pos))
        {
            ActiveContainerProber.getInstance().clearSuppressedPos(level, pos);
            this.pendingInteractedPos = pos.immutable();
            this.pendingInteractionTimeMs = System.currentTimeMillis();
            WarehouseSummary.debugLog("Recorded container interaction at {}", this.pendingInteractedPos);
        }
    }

    public void onClientTick(Minecraft mc)
    {
        if (mc.level == null || mc.player == null)
        {
            return;
        }

        Screen currentScreen = GuiUtils.getCurrentScreen();

        if (currentScreen instanceof AbstractContainerScreen<?> containerScreen &&
            !(containerScreen instanceof InventoryScreen) &&
            !(containerScreen instanceof CreativeModeInventoryScreen))
        {
            AbstractContainerMenu menu = containerScreen.getMenu();

            if (this.boundContainerId != menu.containerId)
            {
                long now = System.currentTimeMillis();

                if (this.pendingInteractedPos != null && (now - this.pendingInteractionTimeMs) <= INTERACTION_TIMEOUT_MS)
                {
                    this.boundContainerPos = this.pendingInteractedPos;
                    this.boundContainerId = menu.containerId;
                    this.pendingInteractedPos = null;
                    this.syncTickCounter = 0;
                    WarehouseSummary.debugLog("Bound containerId {} to BlockPos {}", this.boundContainerId, this.boundContainerPos);
                }
            }

            if (this.boundContainerPos != null && this.boundContainerId == menu.containerId)
            {
                ++this.syncTickCounter;

                if (this.syncTickCounter >= 10)
                {
                    this.syncTickCounter = 0;
                    this.captureMenuSnapshot(mc.level, this.boundContainerPos, menu, false);
                }
            }
        }
        else if (this.boundContainerId != -1)
        {
            this.boundContainerPos = null;
            this.boundContainerId = -1;
            this.syncTickCounter = 0;
        }
    }

    public void onContainerScreenClosing(Minecraft mc, AbstractContainerScreen<?> screen)
    {
        if (mc.level == null ||
            screen instanceof InventoryScreen ||
            screen instanceof CreativeModeInventoryScreen)
        {
            return;
        }

        AbstractContainerMenu menu = screen.getMenu();

        if (this.boundContainerPos != null && this.boundContainerId == menu.containerId)
        {
            this.captureMenuSnapshot(mc.level, this.boundContainerPos, menu, true);
            this.boundContainerPos = null;
            this.boundContainerId = -1;
            this.syncTickCounter = 0;
        }
    }

    private void captureMenuSnapshot(ClientLevel level, BlockPos targetPos, AbstractContainerMenu menu, boolean saveToDisk)
    {
        if (!WarehouseDataManager.isTrackableContainer(level, targetPos))
        {
            return;
        }

        List<ItemStack> containerStacks = new ArrayList<>();

        for (Slot slot : menu.slots)
        {
            if (!(slot.container instanceof Inventory))
            {
                containerStacks.add(slot.getItem());
            }
        }

        if (containerStacks.isEmpty())
        {
            return;
        }

        saveContainerStacks(level, targetPos, containerStacks, saveToDisk);
    }

    public static void saveContainerStacks(ClientLevel level, BlockPos targetPos,
                                           List<ItemStack> containerStacks, boolean saveToDisk)
    {
        if (level == null || targetPos == null || !ContainerFilter.isSupportedContainer(level, targetPos))
        {
            return;
        }

        ContainerFilter.markOpenSuccess(level, targetPos);

        BlockState state = level.getBlockState(targetPos);
        String blockId = getBlockRegistryId(state);
        long now = System.currentTimeMillis();

        // Normalize double chests into two single-block 27-slot snapshots so scanning from either side never double counts
        if (state.getBlock() instanceof ChestBlock &&
            state.getValue(ChestBlock.TYPE) != ChestType.SINGLE &&
            containerStacks.size() == 54)
        {
            ChestType chestType = state.getValue(ChestBlock.TYPE);
            Direction connectedDir = ChestBlock.getConnectedDirection(state);
            BlockPos connectedPos = targetPos.relative(connectedDir);

            // In vanilla ChestBlock.DOUBLE_COMBINER, ChestType.RIGHT is container1 (slots 0..26) and LEFT is container2 (27..53)
            BlockPos firstPos = (chestType == ChestType.RIGHT) ? targetPos : connectedPos;
            BlockPos secondPos = (chestType == ChestType.RIGHT) ? connectedPos : targetPos;

            List<CachedItemRecord> firstHalfRecords = extractRecordsFromStacks(containerStacks.subList(0, 27));
            List<CachedItemRecord> secondHalfRecords = extractRecordsFromStacks(containerStacks.subList(27, 54));

            WarehouseDataManager manager = WarehouseDataManager.getInstance();
            boolean firstBlacklisted = manager.isPosInActiveBlacklist(firstPos);
            boolean secondBlacklisted = manager.isPosInActiveBlacklist(secondPos);

            if (!firstBlacklisted)
            {
                manager.putContainerSnapshot(new ContainerSnapshot(firstPos, blockId, now, firstHalfRecords),
                        secondBlacklisted && saveToDisk);
            }

            if (!secondBlacklisted)
            {
                manager.putContainerSnapshot(new ContainerSnapshot(secondPos, blockId, now, secondHalfRecords), saveToDisk);
            }
            return;
        }

        WarehouseDataManager manager = WarehouseDataManager.getInstance();

        if (manager.isPosInActiveBlacklist(targetPos))
        {
            return;
        }

        List<CachedItemRecord> records = extractRecordsFromStacks(containerStacks);
        manager.putContainerSnapshot(new ContainerSnapshot(targetPos, blockId, now, records), saveToDisk);
    }

    private static String getBlockRegistryId(BlockState state)
    {
        Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return id != null ? id.toString() : "minecraft:chest";
    }

    public static List<CachedItemRecord> extractRecordsFromStacks(List<ItemStack> stacks)
    {
        Map<RecordKey, Long> accumulator = new LinkedHashMap<>();

        for (ItemStack stack : stacks)
        {
            accumulateStack(stack, 1L, SourceType.DIRECT, 0, accumulator);
        }

        List<CachedItemRecord> result = new ArrayList<>(accumulator.size());

        for (Map.Entry<RecordKey, Long> entry : accumulator.entrySet())
        {
            if (entry.getValue() > 0L)
            {
                result.add(new CachedItemRecord(entry.getKey().itemId(), entry.getValue(), entry.getKey().source()));
            }
        }

        return result;
    }

    private static void accumulateStack(ItemStack stack, long multiplier, SourceType currentSource,
                                        int depth, Map<RecordKey, Long> accumulator)
    {
        if (stack == null || stack.isEmpty() || multiplier <= 0L)
        {
            return;
        }

        Identifier itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());

        if (itemId == null)
        {
            return;
        }

        long totalCount = (long) stack.getCount() * multiplier;
        accumulator.merge(new RecordKey(itemId.toString(), currentSource), totalCount, Long::sum);

        if (depth >= MAX_NESTED_DEPTH)
        {
            return;
        }

        // Inspect Shulker Box / ItemContainerContents via MaLiLib InventoryUtils
        if (InventoryUtils.shulkerBoxHasItems(stack))
        {
            SourceType nestedSource = (currentSource == SourceType.DIRECT) ? SourceType.SHULKER_BOX : currentSource;

            for (ItemStack nested : InventoryUtils.getStoredItems(stack))
            {
                accumulateStack(nested, totalCount, nestedSource, depth + 1, accumulator);
            }
        }

        // Inspect BundleContents via MaLiLib InventoryUtils
        if (InventoryUtils.bundleHasItems(stack))
        {
            SourceType nestedSource = (currentSource == SourceType.DIRECT) ? SourceType.BUNDLE : currentSource;

            for (ItemStack nested : InventoryUtils.getBundleItems(stack))
            {
                accumulateStack(nested, totalCount, nestedSource, depth + 1, accumulator);
            }
        }
    }

    private record RecordKey(String itemId, SourceType source)
    {
    }
}
