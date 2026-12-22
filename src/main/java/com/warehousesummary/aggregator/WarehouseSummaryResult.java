package com.warehousesummary.aggregator;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;

import com.warehousesummary.selection.WarehouseRegion;

public class WarehouseSummaryResult
{
    @Nullable private final WarehouseRegion warehouse;
    private final String dimensionId;
    private final boolean currentDimension;
    private final List<WarehouseItemEntry> entries;
    private final Set<BlockPos> loadedContainers;
    private final Set<BlockPos> unscannedContainers;
    private final int cachedContainersInRegion;
    private final long totalItemsCount;

    public WarehouseSummaryResult(@Nullable WarehouseRegion warehouse,
                                  String dimensionId,
                                  boolean currentDimension,
                                  List<WarehouseItemEntry> entries,
                                  Set<BlockPos> loadedContainers,
                                  Set<BlockPos> unscannedContainers,
                                  int cachedContainersInRegion,
                                  long totalItemsCount)
    {
        this.warehouse = warehouse;
        this.dimensionId = dimensionId;
        this.currentDimension = currentDimension;
        this.entries = Collections.unmodifiableList(entries);
        this.loadedContainers = Collections.unmodifiableSet(loadedContainers);
        this.unscannedContainers = Collections.unmodifiableSet(unscannedContainers);
        this.cachedContainersInRegion = cachedContainersInRegion;
        this.totalItemsCount = totalItemsCount;
    }

    @Nullable
    public WarehouseRegion getWarehouse()
    {
        return this.warehouse;
    }

    public String getDimensionId()
    {
        return this.dimensionId;
    }

    public boolean isCurrentDimension()
    {
        return this.currentDimension;
    }

    public List<WarehouseItemEntry> getEntries()
    {
        return this.entries;
    }

    public Set<BlockPos> getLoadedContainers()
    {
        return this.loadedContainers;
    }

    public Set<BlockPos> getUnscannedContainers()
    {
        return this.unscannedContainers;
    }

    public int getLoadedContainerCount()
    {
        return this.loadedContainers.size();
    }

    public int getCachedContainersInRegion()
    {
        return this.cachedContainersInRegion;
    }

    public long getTotalItemsCount()
    {
        return this.totalItemsCount;
    }
}
