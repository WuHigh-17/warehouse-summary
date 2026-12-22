package com.warehousesummary.aggregator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import com.warehousesummary.cache.CachedItemRecord;
import com.warehousesummary.cache.CachedItemRecord.SourceType;
import com.warehousesummary.cache.ContainerSnapshot;
import com.warehousesummary.config.Configs;
import com.warehousesummary.data.WarehouseDataManager;
import com.warehousesummary.selection.WarehouseRegion;
import com.warehousesummary.tracker.ContainerFilter;

public class WarehouseAggregator
{
    public static WarehouseSummaryResult summarizeActiveWarehouse(Minecraft mc)
    {
        return summarizeViewingWarehouse(mc);
    }

    public static WarehouseSummaryResult summarizeViewingWarehouse(Minecraft mc)
    {
        WarehouseDataManager dataManager = WarehouseDataManager.getInstance();
        String viewingDimId = dataManager.getEffectiveViewingDimensionId();
        boolean isCurrentDim = dataManager.isViewingCurrentDimension();
        WarehouseRegion region = dataManager.getViewingWarehouse();
        ClientLevel level = mc.level;

        if (region == null || !region.isComplete() || level == null)
        {
            return new WarehouseSummaryResult(region, viewingDimId, isCurrentDim, Collections.emptyList(),
                    Collections.emptySet(), Collections.emptySet(), 0, 0L);
        }

        Set<BlockPos> loadedContainers;
        Map<BlockPos, ContainerSnapshot> allCached;

        if (isCurrentDim)
        {
            loadedContainers = scanLoadedContainersInRegion(level, region);
            allCached = dataManager.getAllCachedSnapshots();

            // Safe cache pruning: only prune when real loaded containers exist in the region (prevents
            // wiping the cache on relogin/lobby/unloaded chunks) and only within 16 blocks of the player.
            if (Configs.Generic.AUTO_CLEAN_INVALID_CACHE.getBooleanValue() &&
                !loadedContainers.isEmpty() &&
                mc.player != null)
            {
                BlockPos playerPos = mc.player.blockPosition();
                List<BlockPos> stalePositions = new ArrayList<>();

                for (BlockPos cachedPos : allCached.keySet())
                {
                    if (!region.contains(cachedPos) || region.isPosBlacklisted(cachedPos))
                    {
                        continue;
                    }

                    if (playerPos.distSqr(cachedPos) > 16.0 * 16.0)
                    {
                        continue;
                    }

                    int cx = SectionPos.blockToSectionCoord(cachedPos.getX());
                    int cz = SectionPos.blockToSectionCoord(cachedPos.getZ());

                    if (level.getChunkSource().getChunkNow(cx, cz) != null && !ContainerFilter.isSupportedContainer(level, cachedPos))
                    {
                        stalePositions.add(cachedPos);
                    }
                }

                if (!stalePositions.isEmpty())
                {
                    dataManager.removeContainerSnapshots(stalePositions, true);
                    allCached = dataManager.getAllCachedSnapshots();
                }
            }
        }
        else
        {
            // Cross-dimension preview: summarize from saved snapshots of the target dimension without touching current world
            loadedContainers = Collections.emptySet();
            allCached = dataManager.getCachedSnapshotsForDimension(viewingDimId);
        }

        Set<BlockPos> unscanned = new LinkedHashSet<>();

        for (BlockPos pos : loadedContainers)
        {
            if (!allCached.containsKey(pos))
            {
                unscanned.add(pos);
            }
        }

        boolean includeShulkers = Configs.Generic.SCAN_SHULKER_BOXES.getBooleanValue();
        boolean includeBundles = Configs.Generic.SCAN_BUNDLES.getBooleanValue();

        Map<String, Long> itemCounts = new HashMap<>();
        Map<String, Set<BlockPos>> itemLocations = new HashMap<>();
        int cachedCountInRegion = 0;

        for (Map.Entry<BlockPos, ContainerSnapshot> entry : allCached.entrySet())
        {
            BlockPos pos = entry.getKey();

            if (!region.contains(pos) || region.isPosBlacklisted(pos))
            {
                continue;
            }

            ++cachedCountInRegion;
            ContainerSnapshot snapshot = entry.getValue();

            for (CachedItemRecord record : snapshot.getItems())
            {
                if (record.source() == SourceType.SHULKER_BOX && !includeShulkers)
                {
                    continue;
                }

                if (record.source() == SourceType.BUNDLE && !includeBundles)
                {
                    continue;
                }

                itemCounts.merge(record.itemId(), record.count(), Long::sum);
                itemLocations.computeIfAbsent(record.itemId(), k -> new LinkedHashSet<>()).add(pos);
            }
        }

        Map<String, Long> playerCounts = countPlayerInventory(mc.player);
        List<WarehouseItemEntry> entries = new ArrayList<>(itemCounts.size());
        long grandTotal = 0L;

        for (Map.Entry<String, Long> itemEntry : itemCounts.entrySet())
        {
            String itemId = itemEntry.getKey();
            long count = itemEntry.getValue();

            if (count <= 0L)
            {
                continue;
            }

            Identifier rl = Identifier.tryParse(itemId);

            if (rl == null)
            {
                continue;
            }

            Item item = BuiltInRegistries.ITEM.getValue(rl);

            if (item == null)
            {
                continue;
            }

            ItemStack displayStack = new ItemStack(item);

            if (displayStack.isEmpty())
            {
                continue;
            }

            long playerHave = playerCounts.getOrDefault(itemId, 0L);
            Set<BlockPos> locations = itemLocations.getOrDefault(itemId, Collections.emptySet());

            entries.add(new WarehouseItemEntry(itemId, displayStack, count, playerHave, locations));
            grandTotal += count;
        }

        return new WarehouseSummaryResult(region, viewingDimId, isCurrentDim, entries, loadedContainers, unscanned, cachedCountInRegion, grandTotal);
    }

    public static Set<BlockPos> scanLoadedContainersInRegion(ClientLevel level, WarehouseRegion region)
    {
        if (!region.isComplete())
        {
            return Collections.emptySet();
        }

        Set<BlockPos> found = new LinkedHashSet<>();
        int minChunkX = SectionPos.blockToSectionCoord(region.getMinX());
        int maxChunkX = SectionPos.blockToSectionCoord(region.getMaxX());
        int minChunkZ = SectionPos.blockToSectionCoord(region.getMinZ());
        int maxChunkZ = SectionPos.blockToSectionCoord(region.getMaxZ());

        for (int cx = minChunkX; cx <= maxChunkX; ++cx)
        {
            for (int cz = minChunkZ; cz <= maxChunkZ; ++cz)
            {
                if (!level.hasChunk(cx, cz))
                {
                    continue;
                }

                LevelChunk chunk = level.getChunk(cx, cz);

                for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet())
                {
                    BlockPos pos = entry.getKey();
                    BlockEntity be = entry.getValue();

                    if (region.contains(pos) && ContainerFilter.isOpenableWarehouseContainer(level, pos, be))
                    {
                        found.add(pos.immutable());
                    }
                }
            }
        }

        return found;
    }

    private static Map<String, Long> countPlayerInventory(LocalPlayer player)
    {
        if (player == null)
        {
            return Collections.emptyMap();
        }

        Map<String, Long> counts = new HashMap<>();
        int size = player.getInventory().getContainerSize();

        for (int i = 0; i < size; ++i)
        {
            ItemStack stack = player.getInventory().getItem(i);

            if (!stack.isEmpty())
            {
                Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());

                if (id != null)
                {
                    counts.merge(id.toString(), (long) stack.getCount(), Long::sum);
                }
            }
        }

        return counts;
    }
}
