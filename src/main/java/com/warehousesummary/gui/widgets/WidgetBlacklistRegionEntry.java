package com.warehousesummary.gui.widgets;

import javax.annotation.Nullable;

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

import com.warehousesummary.config.Configs;
import com.warehousesummary.data.WarehouseDataManager;
import com.warehousesummary.selection.ExclusionBox;

public class WidgetBlacklistRegionEntry extends WidgetListEntryBase<ExclusionBox>
{
    private final WidgetListBlacklistRegions listWidget;
    private final boolean isOdd;

    public WidgetBlacklistRegionEntry(int x, int y, int width, int height, boolean isOdd,
                                      @Nullable ExclusionBox entry, int listIndex,
                                      WidgetListBlacklistRegions listWidget)
    {
        super(x, y, width, height, entry, listIndex);
        this.listWidget = listWidget;
        this.isOdd = isOdd;

        if (entry != null)
        {
            int btnY = y + 2;
            int rightX = x + width - 2;

            ButtonGeneric deleteBtn = new ButtonGeneric(rightX, btnY, -1, true,
                    StringUtils.translate("warehouse_summary.gui.button.delete_short"));
            this.addButton(deleteBtn, new EntryButtonListener(ActionType.DELETE, entry));
            rightX = deleteBtn.getX() - 2;

            ButtonGeneric renameBtn = new ButtonGeneric(rightX, btnY, -1, true,
                    StringUtils.translate("warehouse_summary.gui.button.rename_warehouse"));
            this.addButton(renameBtn, new EntryButtonListener(ActionType.RENAME, entry));
            rightX = renameBtn.getX() - 2;

            ExclusionBox editing = WarehouseDataManager.getInstance().getEditingBlacklist();
            boolean isEditingThis = editing != null && editing.getId().equals(entry.getId());
            String editLabel = isEditingThis
                    ? StringUtils.translate("warehouse_summary.gui.button.stop_edit_blacklist")
                    : StringUtils.translate("warehouse_summary.gui.button.edit_blacklist_area");

            ButtonGeneric editBtn = new ButtonGeneric(rightX, btnY, -1, true, editLabel);
            editBtn.setHoverStrings(StringUtils.translate("warehouse_summary.gui.hover.edit_blacklist_area",
                    Configs.Generic.TOOL_ITEM.getStringValue()));
            this.addButton(editBtn, new EntryButtonListener(ActionType.TOGGLE_EDIT, entry));
        }
    }

    @Override
    public void render(GuiContext ctx, int mouseX, int mouseY, boolean selected)
    {
        if (selected || this.isMouseOver(mouseX, mouseY))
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

        ExclusionBox entry = this.getEntry();

        if (entry != null)
        {
            ExclusionBox editing = WarehouseDataManager.getInstance().getEditingBlacklist();
            boolean isEditingThis = editing != null && editing.getId().equals(entry.getId());

            String prefix = isEditingThis
                    ? GuiBase.TXT_GREEN + "[" + StringUtils.translate("warehouse_summary.gui.label.editing_tag") + "] " + GuiBase.TXT_RST
                    : "";
            String nameLine = prefix + GuiBase.TXT_BOLD + entry.getName() + GuiBase.TXT_RST;

            BlockPos c1 = entry.getCorner1();
            BlockPos c2 = entry.getCorner2();
            String coordSummary;

            if (entry.isComplete())
            {
                coordSummary = GuiBase.TXT_GRAY + String.format("(%d,%d,%d) ~ (%d,%d,%d) [%dx%dx%d]",
                        c1.getX(), c1.getY(), c1.getZ(),
                        c2.getX(), c2.getY(), c2.getZ(),
                        entry.getSizeX(), entry.getSizeY(), entry.getSizeZ()) + GuiBase.TXT_RST;
            }
            else
            {
                coordSummary = GuiBase.TXT_GOLD + StringUtils.translate("warehouse_summary.gui.label.blacklist_unselected") + GuiBase.TXT_RST;
            }

            this.drawString(ctx, this.x + 6, this.y + 3, 0xFFFFFFFF, nameLine);
            this.drawString(ctx, this.x + 6, this.y + 13, 0xFFE0E0E0, coordSummary);
        }

        super.render(ctx, mouseX, mouseY, selected);
    }

    private enum ActionType
    {
        TOGGLE_EDIT,
        RENAME,
        DELETE
    }

    private class EntryButtonListener implements IButtonActionListener
    {
        private final ActionType type;
        private final ExclusionBox entry;

        private EntryButtonListener(ActionType type, ExclusionBox entry)
        {
            this.type = type;
            this.entry = entry;
        }

        @Override
        public void actionPerformedWithButton(ButtonBase button, int mouseButton)
        {
            WarehouseDataManager manager = WarehouseDataManager.getInstance();

            switch (this.type)
            {
                case TOGGLE_EDIT:
                    ExclusionBox current = manager.getEditingBlacklist();
                    if (current != null && current.getId().equals(this.entry.getId()))
                    {
                        manager.stopEditingBlacklist();
                        InfoUtils.showGuiOrInGameMessage(MessageType.INFO, "warehouse_summary.message.switched_to_warehouse_edit");
                        WidgetBlacklistRegionEntry.this.listWidget.getParentGui().initGui();
                    }
                    else
                    {
                        manager.setEditingBlacklistId(this.entry.getId());
                        InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, "warehouse_summary.message.editing_blacklist_now",
                                this.entry.getName(), Configs.Generic.TOOL_ITEM.getStringValue());
                        // Close screens so the player can immediately box-select in the world
                        GuiBase.openGui(null);
                    }
                    break;

                case RENAME:
                    WidgetBlacklistRegionEntry.this.listWidget.getParentGui().openRenameBlacklistDialog(this.entry);
                    break;

                case DELETE:
                    if (manager.deleteBlacklistInActiveWarehouse(this.entry.getId()))
                    {
                        InfoUtils.showGuiOrInGameMessage(MessageType.INFO, "warehouse_summary.message.blacklist_deleted", this.entry.getName());
                        WidgetBlacklistRegionEntry.this.listWidget.getParentGui().initGui();
                    }
                    break;
            }
        }
    }
}
