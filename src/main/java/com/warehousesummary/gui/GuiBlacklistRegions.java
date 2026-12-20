package com.warehousesummary.gui;

import javax.annotation.Nullable;

import net.minecraft.client.gui.screens.Screen;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiListBase;
import fi.dy.masa.malilib.gui.GuiTextInput;
import fi.dy.masa.malilib.gui.Message.MessageType;
import fi.dy.masa.malilib.gui.button.ButtonBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.button.IButtonActionListener;
import fi.dy.masa.malilib.interfaces.IStringConsumerFeedback;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.util.InfoUtils;
import fi.dy.masa.malilib.util.StringUtils;

import com.warehousesummary.config.Configs;
import com.warehousesummary.data.WarehouseDataManager;
import com.warehousesummary.gui.widgets.WidgetBlacklistRegionEntry;
import com.warehousesummary.gui.widgets.WidgetListBlacklistRegions;
import com.warehousesummary.selection.ExclusionBox;
import com.warehousesummary.selection.WarehouseRegion;

public class GuiBlacklistRegions extends GuiListBase<ExclusionBox, WidgetBlacklistRegionEntry, WidgetListBlacklistRegions>
{
    public GuiBlacklistRegions(@Nullable Screen parent)
    {
        super(10, 50);
        this.setParent(parent);
        this.useTitleHierarchy = false;
        this.updateTitle();
    }

    private void updateTitle()
    {
        WarehouseRegion active = WarehouseDataManager.getInstance().getActiveWarehouse();
        String name = active != null
                ? active.getName()
                : StringUtils.translate("warehouse_summary.gui.label.no_warehouse");
        this.title = StringUtils.translate("warehouse_summary.gui.title.blacklist_regions", name);
    }

    @Override
    protected int getBrowserWidth()
    {
        return this.getScreenWidth() - 20;
    }

    @Override
    protected int getBrowserHeight()
    {
        return this.getScreenHeight() - 84;
    }

    @Override
    protected WidgetListBlacklistRegions createListWidget(int listX, int listY)
    {
        return new WidgetListBlacklistRegions(listX, listY, this.getBrowserWidth(), this.getBrowserHeight(), this);
    }

    @Override
    public void initGui()
    {
        this.updateTitle();
        super.initGui();

        WarehouseDataManager manager = WarehouseDataManager.getInstance();
        WarehouseRegion active = manager.getActiveWarehouse();
        ExclusionBox editing = manager.getEditingBlacklist();

        int x = 10;
        int y = 24;

        ButtonGeneric createBtn = new ButtonGeneric(x, y, -1, 20, StringUtils.translate("warehouse_summary.gui.button.add_blacklist"));
        createBtn.setEnabled(active != null);
        createBtn.setHoverStrings(StringUtils.translate("warehouse_summary.gui.hover.add_blacklist",
                Configs.Generic.TOOL_ITEM.getStringValue()));
        this.addButton(createBtn, new ActionListener(ActionType.ADD_BLACKLIST));
        x += createBtn.getWidth() + 4;

        ButtonGeneric editWarehouseBtn = new ButtonGeneric(x, y, -1, 20, StringUtils.translate("warehouse_summary.gui.button.edit_warehouse_main"));
        editWarehouseBtn.setEnabled(editing != null);
        editWarehouseBtn.setHoverStrings(StringUtils.translate("warehouse_summary.gui.hover.edit_warehouse_main"));
        this.addButton(editWarehouseBtn, new ActionListener(ActionType.EDIT_WAREHOUSE_MAIN));

        ButtonGeneric backBtn = new ButtonGeneric(this.getScreenWidth() - 10, this.getScreenHeight() - 24, -1, true,
                StringUtils.translate("warehouse_summary.gui.button.back"));
        this.addButton(backBtn, new ActionListener(ActionType.BACK));
    }

    @Override
    public void drawContents(GuiContext ctx, int mouseX, int mouseY, float partialTicks)
    {
        super.drawContents(ctx, mouseX, mouseY, partialTicks);

        ExclusionBox editing = WarehouseDataManager.getInstance().getEditingBlacklist();
        String modeHint;

        if (editing != null)
        {
            modeHint = GuiBase.TXT_RED + StringUtils.translate("warehouse_summary.gui.label.blacklist_mode_active",
                    editing.getName(), Configs.Generic.TOOL_ITEM.getStringValue()) + GuiBase.TXT_RST;
        }
        else
        {
            modeHint = GuiBase.TXT_GRAY + StringUtils.translate("warehouse_summary.gui.label.blacklist_mode_warehouse",
                    Configs.Generic.TOOL_ITEM.getStringValue()) + GuiBase.TXT_RST;
        }

        this.drawString(ctx, modeHint, 12, this.getScreenHeight() - 18, 0xFFFFFFFF);
    }

    public void openCreateBlacklistDialog()
    {
        WarehouseDataManager manager = WarehouseDataManager.getInstance();
        WarehouseRegion active = manager.getActiveWarehouse();

        if (active == null)
        {
            return;
        }

        String defaultName = StringUtils.translate("warehouse_summary.default_blacklist_name", active.getBlacklistRegions().size() + 1);
        GuiTextInput dialog = new GuiTextInput(64, "warehouse_summary.gui.title.create_blacklist", defaultName, this,
                (IStringConsumerFeedback) (name) -> {
                    if (name == null || name.isBlank())
                    {
                        InfoUtils.showGuiOrInGameMessage(MessageType.ERROR, "warehouse_summary.message.name_cannot_be_empty");
                        return false;
                    }

                    ExclusionBox created = manager.createBlacklistInActiveWarehouse(name, true);

                    if (created != null)
                    {
                        InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, "warehouse_summary.message.blacklist_created_editing",
                                created.getName(), Configs.Generic.TOOL_ITEM.getStringValue());
                        return true;
                    }

                    return false;
                });
        GuiBase.openGui(dialog);
    }

    public void openRenameBlacklistDialog(ExclusionBox box)
    {
        WarehouseDataManager manager = WarehouseDataManager.getInstance();
        GuiTextInput dialog = new GuiTextInput(64, "warehouse_summary.gui.title.rename_blacklist", box.getName(), this,
                (IStringConsumerFeedback) (name) -> {
                    if (name == null || name.isBlank())
                    {
                        InfoUtils.showGuiOrInGameMessage(MessageType.ERROR, "warehouse_summary.message.name_cannot_be_empty");
                        return false;
                    }

                    if (manager.renameBlacklistInActiveWarehouse(box.getId(), name))
                    {
                        InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, "warehouse_summary.message.blacklist_renamed", name.trim());
                        return true;
                    }

                    return false;
                });
        GuiBase.openGui(dialog);
    }

    private enum ActionType
    {
        ADD_BLACKLIST,
        EDIT_WAREHOUSE_MAIN,
        BACK
    }

    private class ActionListener implements IButtonActionListener
    {
        private final ActionType type;

        private ActionListener(ActionType type)
        {
            this.type = type;
        }

        @Override
        public void actionPerformedWithButton(ButtonBase button, int mouseButton)
        {
            switch (this.type)
            {
                case ADD_BLACKLIST:
                    GuiBlacklistRegions.this.openCreateBlacklistDialog();
                    break;

                case EDIT_WAREHOUSE_MAIN:
                    WarehouseDataManager.getInstance().stopEditingBlacklist();
                    InfoUtils.showGuiOrInGameMessage(MessageType.INFO, "warehouse_summary.message.switched_to_warehouse_edit");
                    GuiBlacklistRegions.this.initGui();
                    break;

                case BACK:
                    GuiBlacklistRegions.this.closeGui(true);
                    break;
            }
        }
    }
}
