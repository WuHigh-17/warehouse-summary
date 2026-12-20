package com.warehousesummary.gui.widgets;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import com.google.common.collect.ImmutableList;

import fi.dy.masa.malilib.gui.widgets.WidgetListBase;
import fi.dy.masa.malilib.render.GuiContext;

import com.warehousesummary.aggregator.WarehouseItemEntry;
import com.warehousesummary.gui.GuiWarehouseSummary;

public class WidgetListWarehouseItems extends WidgetListBase<WarehouseItemEntry, WidgetWarehouseItemEntry>
{
    private static int lastScrollbarPosition;

    private final GuiWarehouseSummary parentGui;
    private boolean scrollbarRestored;

    public WidgetListWarehouseItems(int x, int y, int width, int height, GuiWarehouseSummary parentGui)
    {
        super(x, y, width, height, null);

        this.parentGui = parentGui;
        this.browserEntryHeight = 22;
        this.shouldSortList = true;
    }

    public GuiWarehouseSummary getParentGui()
    {
        return this.parentGui;
    }

    public int getFilteredEntryCount()
    {
        return this.listContents.size();
    }

    @Override
    protected boolean hasFilter()
    {
        return !this.getFilterText().isEmpty();
    }

    @Override
    protected String getFilterText()
    {
        String text = this.parentGui.getSearchText();
        return text != null ? text.trim().toLowerCase(Locale.ROOT) : "";
    }

    @Override
    protected boolean entryMatchesFilter(WarehouseItemEntry entry, String filterText)
    {
        if (filterText.isEmpty())
        {
            return true;
        }

        String displayName = entry.getDisplayName().toLowerCase(Locale.ROOT);
        String itemId = entry.getItemId().toLowerCase(Locale.ROOT);

        // Support '|' for OR clauses and whitespace for multi-keyword AND matching
        for (String orClause : filterText.split("\\|"))
        {
            String trimmedClause = orClause.trim();

            if (trimmedClause.isEmpty())
            {
                continue;
            }

            String[] tokens = trimmedClause.split("\\s+");
            boolean allMatched = true;

            for (String token : tokens)
            {
                if (!token.isEmpty() && !displayName.contains(token) && !itemId.contains(token))
                {
                    allMatched = false;
                    break;
                }
            }

            if (allMatched)
            {
                return true;
            }
        }

        return false;
    }

    @Override
    public void drawContents(GuiContext ctx, int mouseX, int mouseY, float partialTicks)
    {
        super.drawContents(ctx, mouseX, mouseY, partialTicks);
        lastScrollbarPosition = this.scrollBar.getValue();
    }

    @Override
    protected void offsetSelectionOrScrollbar(int amount, boolean changeSelection)
    {
        super.offsetSelectionOrScrollbar(amount, changeSelection);
        lastScrollbarPosition = this.scrollBar.getValue();
    }

    @Override
    protected WidgetWarehouseItemEntry createHeaderWidget(int x, int y, int listIndexStart, int usableHeight, int usedHeight)
    {
        int height = this.browserEntryHeight;

        if ((usedHeight + height) > usableHeight)
        {
            return null;
        }

        return this.createListEntryWidget(x, y, listIndexStart, true, null);
    }

    @Override
    protected Collection<WarehouseItemEntry> getAllEntries()
    {
        return this.parentGui.getCurrentResult().getEntries();
    }

    @Override
    protected Comparator<WarehouseItemEntry> getComparator()
    {
        return this.parentGui.createEntryComparator();
    }

    @Override
    protected List<String> getEntryStringsForFilter(WarehouseItemEntry entry)
    {
        return ImmutableList.of(
                entry.getDisplayName().toLowerCase(Locale.ROOT),
                entry.getItemId().toLowerCase(Locale.ROOT)
        );
    }

    @Override
    protected void refreshBrowserEntries()
    {
        super.refreshBrowserEntries();

        if (!this.scrollbarRestored && lastScrollbarPosition <= this.scrollBar.getMaxValue())
        {
            this.scrollBar.setValue(lastScrollbarPosition);
            this.scrollbarRestored = true;
            this.reCreateListEntryWidgets();
        }
    }

    @Override
    protected WidgetWarehouseItemEntry createListEntryWidget(int x, int y, int listIndex, boolean isOdd,
                                                             @Nullable WarehouseItemEntry entry)
    {
        return new WidgetWarehouseItemEntry(x, y, this.browserEntryWidth, this.getBrowserEntryHeightFor(entry),
                isOdd, entry, listIndex, this);
    }
}
