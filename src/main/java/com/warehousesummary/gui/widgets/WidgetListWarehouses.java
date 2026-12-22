package com.warehousesummary.gui.widgets;

import java.util.Collection;
import javax.annotation.Nullable;

import fi.dy.masa.malilib.gui.widgets.WidgetListBase;

import com.warehousesummary.data.WarehouseDataManager;
import com.warehousesummary.gui.GuiWarehouseList;
import com.warehousesummary.selection.WarehouseRegion;

public class WidgetListWarehouses extends WidgetListBase<WarehouseRegion, WidgetWarehouseEntry>
{
    private final GuiWarehouseList parentGui;

    public WidgetListWarehouses(int x, int y, int width, int height, GuiWarehouseList parentGui)
    {
        super(x, y, width, height, null);
        this.parentGui = parentGui;
        this.browserEntryHeight = 26;
    }

    public GuiWarehouseList getParentGui()
    {
        return this.parentGui;
    }

    @Override
    protected Collection<WarehouseRegion> getAllEntries()
    {
        String dimId = this.parentGui.getEffectiveFilterDimensionId();
        return WarehouseDataManager.getInstance().getWarehousesForDimension(dimId);
    }

    @Override
    protected WidgetWarehouseEntry createListEntryWidget(int x, int y, int listIndex, boolean isOdd,
                                                         @Nullable WarehouseRegion entry)
    {
        return new WidgetWarehouseEntry(x, y, this.browserEntryWidth, this.getBrowserEntryHeightFor(entry),
                isOdd, entry, listIndex, this);
    }
}
