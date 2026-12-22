package com.warehousesummary.gui;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiListBase;
import fi.dy.masa.malilib.gui.Message.MessageType;
import fi.dy.masa.malilib.gui.button.ButtonBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.button.IButtonActionListener;
import fi.dy.masa.malilib.interfaces.IStringConsumerFeedback;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.util.InfoUtils;
import fi.dy.masa.malilib.util.StringUtils;
import fi.dy.masa.malilib.util.input.ScanCodes;

import com.warehousesummary.data.WarehouseDataManager;
import com.warehousesummary.gui.widgets.WidgetDimensionDropdown;
import com.warehousesummary.gui.widgets.WidgetDimensionDropdown.DimensionOption;
import com.warehousesummary.gui.widgets.WidgetListWarehouses;
import com.warehousesummary.gui.widgets.WidgetWarehouseEntry;
import com.warehousesummary.selection.WarehouseRegion;
import com.warehousesummary.share.WarehouseShareCodec;
import com.warehousesummary.share.WarehouseShareCodec.SharedWarehousePayload;
import com.warehousesummary.share.WarehouseShareManager;

/**
 * Dimension-separated warehouse selector & management screen.
 * Uses a compact dimension dropdown selector (defaulting to Auto mode for the current dimension)
 * alongside New Warehouse and Import Warehouse actions.
 */
public class GuiWarehouseList extends GuiListBase<WarehouseRegion, WidgetWarehouseEntry, WidgetListWarehouses>
{
    private static final int LIST_TOP_Y = 48;

    private boolean filterAuto;
    private String filterDimensionId;
    @Nullable private WidgetDimensionDropdown dimensionDropdown;

    public GuiWarehouseList(@Nullable Screen parent)
    {
        super(10, LIST_TOP_Y);
        this.setParent(parent);
        this.useTitleHierarchy = false;

        WarehouseDataManager manager = WarehouseDataManager.getInstance();
        this.filterAuto = manager.isAutoDimensionView();
        this.filterDimensionId = manager.getEffectiveViewingDimensionId();
        this.updateTitle();
    }

    public boolean isFilterAuto()
    {
        return this.filterAuto;
    }

    public String getEffectiveFilterDimensionId()
    {
        if (this.filterAuto)
        {
            return WarehouseDataManager.getInstance().getCurrentDimensionId();
        }

        return this.filterDimensionId;
    }

    public void switchFilterToDimension(String dimId)
    {
        WarehouseDataManager manager = WarehouseDataManager.getInstance();

        if (dimId.equals(manager.getCurrentDimensionId()))
        {
            this.filterAuto = true;
            this.filterDimensionId = dimId;
        }
        else
        {
            this.filterAuto = false;
            this.filterDimensionId = dimId;
        }
    }

    private void updateTitle()
    {
        String dimName = WarehouseDataManager.getDimensionDisplayName(this.getEffectiveFilterDimensionId());

        if (this.filterAuto)
        {
            this.title = StringUtils.translate("warehouse_summary.gui.title.warehouse_list_auto", dimName);
        }
        else
        {
            this.title = StringUtils.translate("warehouse_summary.gui.title.warehouse_list", dimName);
        }
    }

    @Override
    protected int getBrowserWidth()
    {
        return this.getScreenWidth() - 20;
    }

    @Override
    protected int getBrowserHeight()
    {
        return Math.max(60, this.getScreenHeight() - LIST_TOP_Y - 30);
    }

    @Override
    protected WidgetListWarehouses createListWidget(int listX, int listY)
    {
        return new WidgetListWarehouses(listX, listY, this.getBrowserWidth(), this.getBrowserHeight(), this);
    }

    @Override
    public void initGui()
    {
        this.updateTitle();
        super.initGui();
        this.createTopToolbar();
    }

    private void createTopToolbar()
    {
        WarehouseDataManager manager = WarehouseDataManager.getInstance();
        String currentDimId = manager.getCurrentDimensionId();
        String currentDimName = WarehouseDataManager.getDimensionDisplayName(currentDimId);
        int currentDimCount = manager.getWarehousesForDimension(currentDimId).size();

        List<DimensionOption> options = new ArrayList<>();
        options.add(new DimensionOption(true, currentDimId, currentDimName, currentDimCount));

        int selectedIdx = 0;

        for (String dimId : manager.getAvailableDimensionIds())
        {
            String dimName = WarehouseDataManager.getDimensionDisplayName(dimId);
            int count = manager.getWarehousesForDimension(dimId).size();
            DimensionOption opt = new DimensionOption(false, dimId, dimName, count);

            if (!this.filterAuto && dimId.equals(this.filterDimensionId))
            {
                selectedIdx = options.size();
            }

            options.add(opt);
        }

        int x = 10;
        int y = 22;

        // Compact dimension dropdown selector
        int dropdownWidth = this.computeDropdownWidth(options);
        this.dimensionDropdown = new WidgetDimensionDropdown(x, y, dropdownWidth, 20, options, selectedIdx, this::onDimensionSelected);
        x += dropdownWidth + 6;

        // New warehouse & Import warehouse buttons
        ButtonGeneric createBtn = new ButtonGeneric(x, y, -1, 20,
                StringUtils.translate("warehouse_summary.gui.button.new_warehouse_full"));
        createBtn.setHoverStrings(StringUtils.translate("warehouse_summary.gui.hover.new_warehouse_in_dim",
                WarehouseDataManager.getDimensionDisplayName(this.getEffectiveFilterDimensionId())));
        this.addButton(createBtn, new ActionListener(ActionType.NEW_WAREHOUSE));
        x += createBtn.getWidth() + 4;

        ButtonGeneric importBtn = new ButtonGeneric(x, y, -1, 20,
                StringUtils.translate("warehouse_summary.gui.button.import_warehouse_full"));
        importBtn.setHoverStrings(StringUtils.translate("warehouse_summary.gui.hover.import_warehouse"));
        this.addButton(importBtn, new ActionListener(ActionType.IMPORT_WAREHOUSE));

        ButtonGeneric backBtn = new ButtonGeneric(this.getScreenWidth() - 10, this.getScreenHeight() - 24, -1, true,
                StringUtils.translate("warehouse_summary.gui.button.back"));
        this.addButton(backBtn, new ActionListener(ActionType.BACK));
    }

    private int computeDropdownWidth(List<DimensionOption> options)
    {
        int maxWidth = 150;

        for (DimensionOption opt : options)
        {
            int headerW = this.getStringWidth(opt.getHeaderLabel()) + 28;
            int rowW = this.getStringWidth(opt.getRowName()) + this.getStringWidth(String.valueOf(opt.warehouseCount())) + 34;
            maxWidth = Math.max(maxWidth, Math.max(headerW, rowW));
        }

        return Math.min(230, maxWidth);
    }

    private void onDimensionSelected(DimensionOption option)
    {
        this.filterAuto = option.auto();
        this.filterDimensionId = option.dimensionId();

        if (option.auto())
        {
            WarehouseDataManager.getInstance().setAutoDimensionView();
        }

        this.initGui();
    }

    @Override
    public boolean onMouseClicked(MouseButtonEvent click, boolean doubleClick)
    {
        if (this.dimensionDropdown != null &&
            this.dimensionDropdown.onMouseClicked((int) click.x(), (int) click.y(), click.button()))
        {
            return true;
        }

        return super.onMouseClicked(click, doubleClick);
    }

    @Override
    public boolean onMouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount)
    {
        if (this.dimensionDropdown != null &&
            this.dimensionDropdown.onMouseScrolled(mouseX, mouseY, verticalAmount))
        {
            return true;
        }

        return super.onMouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean onKeyTyped(KeyEvent input)
    {
        if (input.key() == ScanCodes.SCAN_ESCAPE && this.dimensionDropdown != null && this.dimensionDropdown.isOpen())
        {
            this.dimensionDropdown.close();
            return true;
        }

        return super.onKeyTyped(input);
    }

    @Override
    public void drawContents(GuiContext ctx, int mouseX, int mouseY, float partialTicks)
    {
        // Pass offscreen mouse coords to underlying list when dropdown overlay is open to avoid stray hover highlights
        boolean dropdownOpen = this.dimensionDropdown != null && this.dimensionDropdown.isOpen();
        int listMouseX = dropdownOpen ? -1 : mouseX;
        int listMouseY = dropdownOpen ? -1 : mouseY;

        super.drawContents(ctx, listMouseX, listMouseY, partialTicks);

        if (this.dimensionDropdown != null)
        {
            this.dimensionDropdown.renderHeader(ctx, mouseX, mouseY);
            this.dimensionDropdown.renderOverlay(ctx, mouseX, mouseY);
        }
    }

    public void selectWarehouseAndReturn(WarehouseRegion region)
    {
        WarehouseDataManager manager = WarehouseDataManager.getInstance();
        String dimId = this.getEffectiveFilterDimensionId();
        manager.selectWarehouseForViewing(dimId, region.getId(), this.filterAuto);

        Screen parent = this.getParent();

        if (parent != null)
        {
            GuiBase.openGui(parent);
        }
        else
        {
            GuiBase.openGui(new GuiWarehouseSummary());
        }
    }

    public void shareWarehouse(WarehouseRegion region)
    {
        String dimLocation = WarehouseDataManager.toDimensionLocation(this.getEffectiveFilterDimensionId());
        WarehouseShareManager.shareWarehouse(this.mc, region, dimLocation, GuiBase.isShiftDown());
    }

    public void openCreateWarehouseDialog()
    {
        WarehouseDataManager manager = WarehouseDataManager.getInstance();
        String targetDim = this.getEffectiveFilterDimensionId();
        int nextNum = manager.getWarehousesForDimension(targetDim).size() + 1;
        String defaultName = StringUtils.translate("warehouse_summary.default_warehouse_name", nextNum);

        GuiWarehouseTextInput dialog = new GuiWarehouseTextInput(64, "warehouse_summary.gui.title.create_warehouse", defaultName, this,
                (IStringConsumerFeedback) (name) -> {
                    if (name == null || name.isBlank())
                    {
                        InfoUtils.showGuiOrInGameMessage(MessageType.ERROR, "warehouse_summary.message.name_cannot_be_empty");
                        return false;
                    }

                    WarehouseRegion created = manager.createNewWarehouseInDimension(targetDim, name);
                    InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, "warehouse_summary.message.warehouse_created", created.getName());
                    return true;
                });
        GuiBase.openGui(dialog);
    }

    public void openRenameWarehouseDialog(WarehouseRegion region)
    {
        WarehouseDataManager manager = WarehouseDataManager.getInstance();
        String targetDim = this.getEffectiveFilterDimensionId();

        GuiWarehouseTextInput dialog = new GuiWarehouseTextInput(64, "warehouse_summary.gui.title.rename_warehouse", region.getName(), this,
                (IStringConsumerFeedback) (name) -> {
                    if (name == null || name.isBlank())
                    {
                        InfoUtils.showGuiOrInGameMessage(MessageType.ERROR, "warehouse_summary.message.name_cannot_be_empty");
                        return false;
                    }

                    if (manager.renameWarehouseInDimension(targetDim, region.getId(), name))
                    {
                        InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, "warehouse_summary.message.warehouse_renamed", name.trim());
                        return true;
                    }

                    return false;
                });
        GuiBase.openGui(dialog);
    }

    public void openImportWarehouseDialog()
    {
        String clipboard = this.mc.keyboardHandler.getClipboard();
        String initial = (clipboard != null && WarehouseShareCodec.extractAndDecode(clipboard) != null)
                ? clipboard.trim()
                : "";

        GuiWarehouseTextInput dialog = new GuiWarehouseTextInput(8192, "warehouse_summary.gui.title.import_warehouse", initial, this,
                (IStringConsumerFeedback) (rawText) -> {
                    SharedWarehousePayload payload = WarehouseShareCodec.extractAndDecode(rawText);

                    if (payload == null)
                    {
                        InfoUtils.showGuiOrInGameMessage(MessageType.ERROR, "warehouse_summary.message.import_invalid_code");
                        return false;
                    }

                    GuiBase.openGui(new GuiWarehouseImportConfirm(payload, GuiWarehouseList.this));
                    // Return false so GuiTextInputBase does not immediately overwrite our confirmation dialog
                    return false;
                });
        GuiBase.openGui(dialog);
    }

    private enum ActionType
    {
        NEW_WAREHOUSE,
        IMPORT_WAREHOUSE,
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
                case NEW_WAREHOUSE:
                    GuiWarehouseList.this.openCreateWarehouseDialog();
                    break;

                case IMPORT_WAREHOUSE:
                    GuiWarehouseList.this.openImportWarehouseDialog();
                    break;

                case BACK:
                    GuiWarehouseList.this.closeGui(true);
                    break;
            }
        }
    }
}
