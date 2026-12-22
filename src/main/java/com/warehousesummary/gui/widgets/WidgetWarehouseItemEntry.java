package com.warehousesummary.gui.widgets;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;

import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.MaLiLibIcons;
import fi.dy.masa.malilib.gui.Message.MessageType;
import fi.dy.masa.malilib.gui.button.ButtonBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.button.IButtonActionListener;
import fi.dy.masa.malilib.gui.widgets.WidgetListEntrySortable;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.render.RenderUtils;
import fi.dy.masa.malilib.util.InfoUtils;
import fi.dy.masa.malilib.util.StringUtils;

import com.warehousesummary.aggregator.WarehouseItemEntry;
import com.warehousesummary.config.Configs;
import com.warehousesummary.gui.GuiWarehouseSummary.SortCriteria;
import com.warehousesummary.render.WarehouseOverlayRenderer;

public class WidgetWarehouseItemEntry extends WidgetListEntrySortable<WarehouseItemEntry>
{
    private static final String[] HEADERS = new String[] {
            "warehouse_summary.gui.column.item",
            "warehouse_summary.gui.column.warehouse_count",
            "warehouse_summary.gui.column.containers",
            "warehouse_summary.gui.column.player_inventory"
    };

    private static int maxNameWidth = 110;
    private static int maxCountWidth = 110;
    private static int maxContainerWidth = 70;
    private static int maxPlayerInvWidth = 70;

    private final WidgetListWarehouseItems listWidget;
    @Nullable private final WarehouseItemEntry entry;
    @Nullable private final ButtonGeneric locateButton;
    @Nullable private final String header1;
    @Nullable private final String header2;
    @Nullable private final String header3;
    @Nullable private final String header4;
    private final boolean isOdd;
    private final String boxUnit;
    private final String stackUnit;
    private final String itemUnit;

    public WidgetWarehouseItemEntry(int x, int y, int width, int height, boolean isOdd,
                                    @Nullable WarehouseItemEntry entry, int listIndex,
                                    WidgetListWarehouseItems listWidget)
    {
        super(x, y, width, height, entry, listIndex);

        this.columnCount = 4;
        this.entry = entry;
        this.isOdd = isOdd;
        this.listWidget = listWidget;
        this.boxUnit = StringUtils.translate("warehouse_summary.unit.box");
        this.stackUnit = StringUtils.translate("warehouse_summary.unit.stack");
        this.itemUnit = StringUtils.translate("warehouse_summary.unit.item");

        if (this.entry != null)
        {
            this.header1 = null;
            this.header2 = null;
            this.header3 = null;
            this.header4 = null;

            boolean canLocate = this.listWidget.getParentGui().getCurrentResult().isCurrentDimension();
            int btnY = y + 1;
            int rowRight = x + width - 2;
            ButtonGeneric locateBtn = new ButtonGeneric(rowRight, btnY, -1, true,
                    StringUtils.translate("warehouse_summary.gui.button.locate_containers"));
            locateBtn.setEnabled(canLocate);
            locateBtn.setHoverStrings(canLocate
                    ? StringUtils.translate("warehouse_summary.gui.hover.locate_containers")
                    : StringUtils.translate("warehouse_summary.gui.hover.locate_other_dimension"));
            this.addButton(locateBtn, new LocateButtonListener(this.entry));
            this.locateButton = locateBtn;
        }
        else
        {
            this.locateButton = null;
            this.header1 = GuiBase.TXT_BOLD + StringUtils.translate(HEADERS[0]) + GuiBase.TXT_RST;
            this.header2 = GuiBase.TXT_BOLD + StringUtils.translate(HEADERS[1]) + GuiBase.TXT_RST;
            this.header3 = GuiBase.TXT_BOLD + StringUtils.translate(HEADERS[2]) + GuiBase.TXT_RST;
            this.header4 = GuiBase.TXT_BOLD + StringUtils.translate(HEADERS[3]) + GuiBase.TXT_RST;
        }
    }

    public static void updateColumnLayout(List<WarehouseItemEntry> entries)
    {
        String boxUnit = StringUtils.translate("warehouse_summary.unit.box");
        String stackUnit = StringUtils.translate("warehouse_summary.unit.stack");
        String itemUnit = StringUtils.translate("warehouse_summary.unit.item");

        maxNameWidth = StringUtils.getStringWidth(GuiBase.TXT_BOLD + StringUtils.translate(HEADERS[0]) + GuiBase.TXT_RST);
        maxCountWidth = StringUtils.getStringWidth(GuiBase.TXT_BOLD + StringUtils.translate(HEADERS[1]) + GuiBase.TXT_RST);
        maxContainerWidth = StringUtils.getStringWidth(GuiBase.TXT_BOLD + StringUtils.translate(HEADERS[2]) + GuiBase.TXT_RST);
        maxPlayerInvWidth = StringUtils.getStringWidth(GuiBase.TXT_BOLD + StringUtils.translate(HEADERS[3]) + GuiBase.TXT_RST);

        for (WarehouseItemEntry e : entries)
        {
            maxNameWidth = Math.max(maxNameWidth, StringUtils.getStringWidth(e.getDisplayName()));
            String countDisplay = formatCountWithUnits(e, boxUnit, stackUnit, itemUnit);
            maxCountWidth = Math.max(maxCountWidth, StringUtils.getStringWidth(countDisplay));
            maxContainerWidth = Math.max(maxContainerWidth, StringUtils.getStringWidth(String.valueOf(e.getContainerCount())));
            maxPlayerInvWidth = Math.max(maxPlayerInvWidth, StringUtils.getStringWidth(String.valueOf(e.getPlayerInventoryCount())));
        }
    }

    private static String formatCountWithUnits(WarehouseItemEntry entry, String boxUnit, String stackUnit, String itemUnit)
    {
        long count = entry.getWarehouseCount();
        int maxStack = entry.getMaxStackSize();

        if (maxStack > 1 && count >= maxStack)
        {
            return String.format("%,d", count) + "  " + GuiBase.TXT_GRAY + "("
                    + entry.formatSurvivalUnits(boxUnit, stackUnit, itemUnit) + ")" + GuiBase.TXT_RST;
        }

        return String.format("%,d", count);
    }

    @Override
    protected int getColumnPosX(int column)
    {
        int x0 = this.x + 4;
        int x1 = x0 + Math.min(200, maxNameWidth + 44);
        int x2 = x1 + maxCountWidth + 30;
        int x3 = x2 + maxContainerWidth + 30;
        int x4 = x3 + maxPlayerInvWidth + 30;

        switch (column)
        {
            case 0:  return x0;
            case 1:  return x1;
            case 2:  return x2;
            case 3:  return x3;
            case 4:  return x4;
            default: return x0;
        }
    }

    @Override
    protected int getCurrentSortColumn()
    {
        switch (this.listWidget.getParentGui().getSortCriteria())
        {
            case NAME:             return 0;
            case WAREHOUSE_COUNT:  return 1;
            case CONTAINER_COUNT:  return 2;
            case PLAYER_INVENTORY: return 3;
            default:               return 1;
        }
    }

    @Override
    protected boolean getSortInReverse()
    {
        return this.listWidget.getParentGui().getSortReverse();
    }

    @Override
    protected boolean onMouseClickedImpl(MouseButtonEvent click, boolean doubleClick)
    {
        if (super.onMouseClickedImpl(click, doubleClick))
        {
            return true;
        }

        if (this.entry != null)
        {
            return false;
        }

        int column = this.getMouseOverColumn((int) click.x(), (int) click.y());

        switch (column)
        {
            case 0:
                this.listWidget.getParentGui().setSortCriteria(SortCriteria.NAME);
                break;
            case 1:
                this.listWidget.getParentGui().setSortCriteria(SortCriteria.WAREHOUSE_COUNT);
                break;
            case 2:
                this.listWidget.getParentGui().setSortCriteria(SortCriteria.CONTAINER_COUNT);
                break;
            case 3:
                this.listWidget.getParentGui().setSortCriteria(SortCriteria.PLAYER_INVENTORY);
                break;
            default:
                return false;
        }

        this.listWidget.refreshEntries();
        return true;
    }

    @Override
    public void render(GuiContext ctx, int mouseX, int mouseY, boolean selected)
    {
        if (this.header1 == null && (selected || this.isMouseOver(mouseX, mouseY)))
        {
            RenderUtils.drawRect(ctx, this.x, this.y, this.width, this.height, 0xA0707070);
        }
        else if (this.isOdd)
        {
            RenderUtils.drawRect(ctx, this.x, this.y, this.width, this.height, 0xA0101010);
        }
        else
        {
            RenderUtils.drawRect(ctx, this.x, this.y, this.width, this.height, 0xA0303030);
        }

        int x0 = this.getColumnPosX(0);
        int x1 = this.getColumnPosX(1);
        int x2 = this.getColumnPosX(2);
        int x3 = this.getColumnPosX(3);
        int textY = this.y + 7;
        int white = 0xFFFFFFFF;

        if (this.header1 != null)
        {
            this.drawString(ctx, x0, textY, white, this.header1);
            this.drawString(ctx, x1, textY, white, this.header2);
            this.drawString(ctx, x2, textY, white, this.header3);
            this.drawString(ctx, x3, textY, white, this.header4);
            this.renderColumnHeader(ctx, mouseX, mouseY, MaLiLibIcons.ARROW_DOWN, MaLiLibIcons.ARROW_UP);
        }
        else if (this.entry != null)
        {
            int itemY = this.y + 3;
            RenderUtils.drawRect(ctx, x0, itemY, 16, 16, 0x20FFFFFF);
            ctx.renderItem(this.entry.getDisplayStack(), x0, itemY);

            this.drawString(ctx, x0 + 20, textY, white, this.entry.getDisplayName());

            String countStr = formatCountWithUnits(this.entry, this.boxUnit, this.stackUnit, this.itemUnit);
            this.drawString(ctx, x1, textY, 0xFF60FF80, countStr);

            this.drawString(ctx, x2, textY, 0xFFE0E0E0, String.valueOf(this.entry.getContainerCount()));

            long invCount = this.entry.getPlayerInventoryCount();
            int invColor = invCount > 0 ? 0xFF80D0FF : 0xFF888888;
            this.drawString(ctx, x3, textY, invColor, String.valueOf(invCount));

            super.render(ctx, mouseX, mouseY, selected);
        }
    }

    @Override
    public void postRenderHovered(GuiContext ctx, int mouseX, int mouseY, boolean selected)
    {
        super.postRenderHovered(ctx, mouseX, mouseY, selected);

        if (this.entry == null)
        {
            return;
        }

        // Skip row hover card if hovering over the locate button inside the row
        if (this.locateButton != null && this.locateButton.isMouseOver(mouseX, mouseY))
        {
            return;
        }

        List<String> lines = new ArrayList<>();
        lines.add(GuiBase.TXT_BOLD + this.entry.getDisplayName() + GuiBase.TXT_RST
                + "  " + GuiBase.TXT_DARK_GRAY + "(" + this.entry.getItemId() + ")" + GuiBase.TXT_RST);
        lines.add(StringUtils.translate("warehouse_summary.gui.hover.entry_total",
                String.format("%,d", this.entry.getWarehouseCount()),
                this.entry.formatSurvivalUnits(this.boxUnit, this.stackUnit, this.itemUnit)));
        lines.add(StringUtils.translate("warehouse_summary.gui.hover.entry_inventory",
                String.format("%,d", this.entry.getPlayerInventoryCount())));
        lines.add(StringUtils.translate("warehouse_summary.gui.hover.entry_containers",
                this.entry.getContainerCount()));

        int shown = 0;

        for (BlockPos pos : this.entry.getContainerPositions())
        {
            if (shown >= 5)
            {
                lines.add(GuiBase.TXT_GRAY + "  ... +" + (this.entry.getContainerCount() - shown) + GuiBase.TXT_RST);
                break;
            }

            lines.add(GuiBase.TXT_GRAY + String.format("  - (%d, %d, %d)", pos.getX(), pos.getY(), pos.getZ()) + GuiBase.TXT_RST);
            ++shown;
        }

        RenderUtils.drawHoverText(ctx, mouseX, mouseY, lines);
    }

    private record LocateButtonListener(WarehouseItemEntry entry) implements IButtonActionListener
    {
        @Override
        public void actionPerformedWithButton(ButtonBase button, int mouseButton)
        {
            Configs.Toggles.RENDER_TARGET_HIGHLIGHTS.setBooleanValue(true);
            WarehouseOverlayRenderer.getInstance().highlightTargetContainers(this.entry.getContainerPositions());
            InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS,
                    "warehouse_summary.message.containers_highlighted",
                    this.entry.getContainerCount(),
                    this.entry.getDisplayName(),
                    Configs.Generic.HIGHLIGHT_DURATION_SECONDS.getIntegerValue());
        }
    }
}
