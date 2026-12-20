package com.warehousesummary.aggregator;

import java.util.Collections;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

public class WarehouseItemEntry
{
    public static final long ITEMS_PER_SHULKER_BOX_64 = 27L * 64L;

    private final String itemId;
    private final ItemStack displayStack;
    private final long warehouseCount;
    private final long playerInventoryCount;
    private final Set<BlockPos> containerPositions;

    public WarehouseItemEntry(String itemId, ItemStack displayStack, long warehouseCount,
                              long playerInventoryCount, Set<BlockPos> containerPositions)
    {
        this.itemId = itemId;
        this.displayStack = displayStack;
        this.warehouseCount = warehouseCount;
        this.playerInventoryCount = playerInventoryCount;
        this.containerPositions = Collections.unmodifiableSet(containerPositions);
    }

    public String getItemId()
    {
        return this.itemId;
    }

    public ItemStack getDisplayStack()
    {
        return this.displayStack;
    }

    public String getDisplayName()
    {
        return this.displayStack.getHoverName().getString();
    }

    public long getWarehouseCount()
    {
        return this.warehouseCount;
    }

    public long getPlayerInventoryCount()
    {
        return this.playerInventoryCount;
    }

    public Set<BlockPos> getContainerPositions()
    {
        return this.containerPositions;
    }

    public int getContainerCount()
    {
        return this.containerPositions.size();
    }

    public int getMaxStackSize()
    {
        return Math.max(1, this.displayStack.getMaxStackSize());
    }

    public String formatSurvivalUnits(String boxUnit, String stackUnit, String itemUnit)
    {
        int maxStack = this.getMaxStackSize();
        long itemsPerBox = 27L * (long) maxStack;
        long remaining = this.warehouseCount;

        StringBuilder sb = new StringBuilder();

        if (remaining >= itemsPerBox)
        {
            long boxes = remaining / itemsPerBox;
            remaining %= itemsPerBox;
            sb.append(boxes).append(boxUnit);
        }

        if (maxStack > 1 && (remaining >= maxStack || sb.length() > 0))
        {
            long stacks = remaining / maxStack;
            remaining %= maxStack;

            if (sb.length() > 0)
            {
                sb.append(" ");
            }

            sb.append(stacks).append(stackUnit);
        }

        if (remaining > 0 || sb.length() == 0)
        {
            if (sb.length() > 0)
            {
                sb.append(" ");
            }

            sb.append(remaining).append(itemUnit);
        }

        return sb.toString();
    }
}
