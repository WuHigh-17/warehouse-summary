package com.warehousesummary.gui.widgets;

import javax.annotation.Nullable;

import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.Message.MessageType;
import fi.dy.masa.malilib.gui.button.ButtonBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.button.IButtonActionListener;
import fi.dy.masa.malilib.gui.widgets.WidgetListEntryBase;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.render.RenderUtils;
import fi.dy.masa.malilib.util.InfoUtils;
import fi.dy.masa.malilib.util.StringUtils;

import com.warehousesummary.data.WarehouseDataManager;
import com.warehousesummary.selection.WarehouseRegion;

public class WidgetWarehouseEntry extends WidgetListEntryBase<WarehouseRegion>
{
    private final WidgetListWarehouses listWidget;
    private final boolean isOdd;

    public WidgetWarehouseEntry(int x, int y, int width, int height, boolean isOdd,
                                @Nullable WarehouseRegion entry, int listIndex,
                                WidgetListWarehouses listWidget)
    {
        super(x, y, width, height, entry, listIndex);
        this.listWidget = listWidget;
        this.isOdd = isOdd;

        if (entry != null)
        {
            int btnY = y + 3;
            int rightX = x + width - 2;

            ButtonGeneric deleteBtn = new ButtonGeneric(rightX, btnY, -1, true,
                    StringUtils.translate("warehouse_summary.gui.button.delete_short"));
            deleteBtn.setHoverStrings(StringUtils.translate("warehouse_summary.gui.hover.delete_warehouse"));
            this.addButton(deleteBtn, new EntryButtonListener(ActionType.DELETE, entry));
            rightX = deleteBtn.getX() - 2;

            ButtonGeneric renameBtn = new ButtonGeneric(rightX, btnY, -1, true,
                    StringUtils.translate("warehouse_summary.gui.button.rename_warehouse"));
            this.addButton(renameBtn, new EntryButtonListener(ActionType.RENAME, entry));
            rightX = renameBtn.getX() - 2;

            ButtonGeneric shareBtn = new ButtonGeneric(rightX, btnY, -1, true,
                    StringUtils.translate("warehouse_summary.gui.button.share_warehouse"));
            shareBtn.setEnabled(entry.isComplete());
            shareBtn.setHoverStrings(StringUtils.translate("warehouse_summary.gui.hover.share_warehouse"));
            this.addButton(shareBtn, new EntryButtonListener(ActionType.SHARE, entry));
            rightX = shareBtn.getX() - 2;

            boolean isViewing = this.isCurrentlyViewing(entry);
            String selectLabel = isViewing
                    ? StringUtils.translate("warehouse_summary.gui.button.view_warehouse")
                    : StringUtils.translate("warehouse_summary.gui.button.select_warehouse");
            ButtonGeneric selectBtn = new ButtonGeneric(rightX, btnY, -1, true, selectLabel);
            selectBtn.setHoverStrings(StringUtils.translate("warehouse_summary.gui.hover.select_warehouse"));
            this.addButton(selectBtn, new EntryButtonListener(ActionType.SELECT, entry));
        }
    }

    private boolean isCurrentlyViewing(WarehouseRegion entry)
    {
        WarehouseDataManager manager = WarehouseDataManager.getInstance();
        String filterDim = this.listWidget.getParentGui().getEffectiveFilterDimensionId();

        if (!filterDim.equals(manager.getEffectiveViewingDimensionId()))
        {
            return false;
        }

        WarehouseRegion viewing = manager.getViewingWarehouse();
        return viewing != null && viewing.getId().equals(entry.getId());
    }

    @Override
    protected boolean onMouseClickedImpl(MouseButtonEvent click, boolean doubleClick)
    {
        if (super.onMouseClickedImpl(click, doubleClick))
        {
            return true;
        }

        if (doubleClick && this.entry != null)
        {
            this.listWidget.getParentGui().selectWarehouseAndReturn(this.entry);
            return true;
        }

        return false;
    }

    @Override
    public void render(GuiContext ctx, int mouseX, int mouseY, boolean selected)
    {
        boolean viewing = this.entry != null && this.isCurrentlyViewing(this.entry);

        if (selected || this.isMouseOver(mouseX, mouseY))
        {
            RenderUtils.drawRect(ctx, this.x, this.y, this.width, this.height, 0xA0707070);
        }
        else if (viewing)
        {
            RenderUtils.drawRect(ctx, this.x, this.y, this.width, this.height, 0x80205030);
        }
        else if (this.isOdd)
        {
            RenderUtils.drawRect(ctx, this.x, this.y, this.width, this.height, 0xA0101010);
        }
        else
        {
            RenderUtils.drawRect(ctx, this.x, this.y, this.width, this.height, 0xA0303030);
        }

        WarehouseRegion entry = this.getEntry();

        if (entry != null)
        {
            WarehouseDataManager manager = WarehouseDataManager.getInstance();
            String filterDim = this.listWidget.getParentGui().getEffectiveFilterDimensionId();
            int cachedCount = manager.countCachedContainersInRegion(filterDim, entry);

            String prefix = viewing
                    ? GuiBase.TXT_GREEN + "[" + StringUtils.translate("warehouse_summary.gui.label.active_tag") + "] " + GuiBase.TXT_RST
                    : "";
            String nameLine = prefix + GuiBase.TXT_BOLD + entry.getName() + GuiBase.TXT_RST;

            BlockPos c1 = entry.getCorner1();
            BlockPos c2 = entry.getCorner2();
            String detailLine;

            if (entry.isComplete() && c1 != null && c2 != null)
            {
                detailLine = GuiBase.TXT_GRAY + StringUtils.translate("warehouse_summary.gui.label.warehouse_entry_details",
                        c1.getX(), c1.getY(), c1.getZ(),
                        c2.getX(), c2.getY(), c2.getZ(),
                        entry.getSizeX(), entry.getSizeY(), entry.getSizeZ(),
                        entry.getBlacklistRegions().size(),
                        cachedCount) + GuiBase.TXT_RST;
            }
            else
            {
                detailLine = GuiBase.TXT_GOLD + StringUtils.translate("warehouse_summary.gui.label.warehouse_unselected") + GuiBase.TXT_RST;
            }

            this.drawString(ctx, this.x + 6, this.y + 3, 0xFFFFFFFF, nameLine);
            this.drawString(ctx, this.x + 6, this.y + 14, 0xFFE0E0E0, detailLine);
        }

        super.render(ctx, mouseX, mouseY, selected);
    }

    private enum ActionType
    {
        SELECT,
        SHARE,
        RENAME,
        DELETE
    }

    private class EntryButtonListener implements IButtonActionListener
    {
        private final ActionType type;
        private final WarehouseRegion entry;

        private EntryButtonListener(ActionType type, WarehouseRegion entry)
        {
            this.type = type;
            this.entry = entry;
        }

        @Override
        public void actionPerformedWithButton(ButtonBase button, int mouseButton)
        {
            WarehouseDataManager manager = WarehouseDataManager.getInstance();
            String targetDim = WidgetWarehouseEntry.this.listWidget.getParentGui().getEffectiveFilterDimensionId();

            switch (this.type)
            {
                case SELECT:
                    WidgetWarehouseEntry.this.listWidget.getParentGui().selectWarehouseAndReturn(this.entry);
                    break;

                case SHARE:
                    WidgetWarehouseEntry.this.listWidget.getParentGui().shareWarehouse(this.entry);
                    break;

                case RENAME:
                    WidgetWarehouseEntry.this.listWidget.getParentGui().openRenameWarehouseDialog(this.entry);
                    break;

                case DELETE:
                    if (!GuiBase.isShiftDown())
                    {
                        InfoUtils.showGuiOrInGameMessage(MessageType.WARNING, "warehouse_summary.message.hold_shift_to_confirm");
                        return;
                    }

                    if (manager.deleteWarehouseInDimension(targetDim, this.entry.getId()))
                    {
                        InfoUtils.showGuiOrInGameMessage(MessageType.INFO, "warehouse_summary.message.warehouse_deleted");
                        WidgetWarehouseEntry.this.listWidget.getParentGui().initGui();
                    }
                    break;
            }
        }
    }
}
