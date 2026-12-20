package com.warehousesummary.gui.widgets;

import java.util.Collection;
import java.util.Collections;
import javax.annotation.Nullable;

import fi.dy.masa.malilib.gui.widgets.WidgetListBase;

import com.warehousesummary.data.WarehouseDataManager;
import com.warehousesummary.gui.GuiBlacklistRegions;
import com.warehousesummary.selection.ExclusionBox;
import com.warehousesummary.selection.WarehouseRegion;

public class WidgetListBlacklistRegions extends WidgetListBase<ExclusionBox, WidgetBlacklistRegionEntry>
{
    private final GuiBlacklistRegions parentGui;

    public WidgetListBlacklistRegions(int x, int y, int width, int height, GuiBlacklistRegions parentGui)
    {
        super(x, y, width, height, null);
        this.parentGui = parentGui;
        this.browserEntryHeight = 24;
    }

    public GuiBlacklistRegions getParentGui()
    {
        return this.parentGui;
    }

    @Override
    protected Collection<ExclusionBox> getAllEntries()
    {
        WarehouseRegion active = WarehouseDataManager.getInstance().getActiveWarehouse();
        return active != null ? active.getBlacklistRegions() : Collections.emptyList();
    }

    @Override
    protected WidgetBlacklistRegionEntry createListEntryWidget(int x, int y, int listIndex, boolean isOdd,
                                                               @Nullable ExclusionBox entry)
    {
        return new WidgetBlacklistRegionEntry(x, y, this.browserEntryWidth, this.getBrowserEntryHeightFor(entry),
                isOdd, entry, listIndex, this);
    }
}
