package com.warehousesummary.gui;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import javax.annotation.Nullable;

import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import fi.dy.masa.malilib.data.DataDump;
import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiListBase;
import fi.dy.masa.malilib.gui.GuiTextFieldGeneric;
import fi.dy.masa.malilib.gui.MaLiLibIcons;
import fi.dy.masa.malilib.gui.Message.MessageType;
import fi.dy.masa.malilib.gui.button.ButtonBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.button.ButtonOnOff;
import fi.dy.masa.malilib.gui.button.IButtonActionListener;
import fi.dy.masa.malilib.interfaces.IStringConsumerFeedback;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.util.FileUtils;
import fi.dy.masa.malilib.util.InfoUtils;
import fi.dy.masa.malilib.util.StringUtils;
import fi.dy.masa.malilib.util.input.ScanCodes;

import com.warehousesummary.Reference;
import com.warehousesummary.aggregator.WarehouseAggregator;
import com.warehousesummary.aggregator.WarehouseItemEntry;
import com.warehousesummary.aggregator.WarehouseSummaryResult;
import com.warehousesummary.config.Configs;
import com.warehousesummary.data.WarehouseDataManager;
import com.warehousesummary.gui.widgets.WidgetListWarehouseItems;
import com.warehousesummary.gui.widgets.WidgetWarehouseItemEntry;
import com.warehousesummary.render.WarehouseOverlayRenderer;
import com.warehousesummary.selection.ExclusionBox;
import com.warehousesummary.selection.WarehouseRegion;
import com.warehousesummary.tracker.ActiveContainerProber;
import com.warehousesummary.tracker.ContainerFilter;

public class GuiWarehouseSummary extends GuiListBase<WarehouseItemEntry, WidgetWarehouseItemEntry, WidgetListWarehouseItems>
{
    public enum SortCriteria
    {
        NAME,
        WAREHOUSE_COUNT,
        CONTAINER_COUNT,
        PLAYER_INVENTORY
    }

    private static SortCriteria sortCriteria = SortCriteria.WAREHOUSE_COUNT;
    private static boolean sortReverse = false;

    private WarehouseSummaryResult currentResult;
    private String searchText = "";
    @Nullable private GuiTextFieldGeneric searchField;
    @Nullable private ButtonGeneric clearSearchButton;

    public GuiWarehouseSummary()
    {
        super(10, 84);
        this.useTitleHierarchy = false;
        this.refreshSummaryData();
    }

    public String getSearchText()
    {
        return this.searchText;
    }

    public WarehouseSummaryResult getCurrentResult()
    {
        return this.currentResult;
    }

    public SortCriteria getSortCriteria()
    {
        return sortCriteria;
    }

    public boolean getSortReverse()
    {
        return sortReverse;
    }

    public void setSortCriteria(SortCriteria criteria)
    {
        if (sortCriteria == criteria)
        {
            sortReverse = !sortReverse;
        }
        else
        {
            sortCriteria = criteria;
            sortReverse = false;
        }
    }

    public Comparator<WarehouseItemEntry> createEntryComparator()
    {
        return (a, b) -> {
            int cmp;

            switch (sortCriteria)
            {
                case NAME:
                    cmp = a.getDisplayName().compareToIgnoreCase(b.getDisplayName());
                    break;
                case CONTAINER_COUNT:
                    cmp = Integer.compare(b.getContainerCount(), a.getContainerCount());
                    break;
                case PLAYER_INVENTORY:
                    cmp = Long.compare(b.getPlayerInventoryCount(), a.getPlayerInventoryCount());
                    break;
                case WAREHOUSE_COUNT:
                default:
                    cmp = Long.compare(b.getWarehouseCount(), a.getWarehouseCount());
                    break;
            }

            if (cmp == 0)
            {
                cmp = a.getDisplayName().compareToIgnoreCase(b.getDisplayName());
            }

            return sortReverse ? -cmp : cmp;
        };
    }

    public void refreshSummaryData()
    {
        this.currentResult = WarehouseAggregator.summarizeViewingWarehouse(this.mc);
        WidgetWarehouseItemEntry.updateColumnLayout(this.currentResult.getEntries());

        WarehouseRegion viewing = this.currentResult.getWarehouse();
        String warehouseName = viewing != null
                ? viewing.getName()
                : StringUtils.translate("warehouse_summary.gui.label.no_warehouse");

        if (!this.currentResult.isCurrentDimension())
        {
            String dimName = WarehouseDataManager.getDimensionDisplayName(this.currentResult.getDimensionId());
            warehouseName = "[" + dimName + "] " + warehouseName;
        }

        this.title = StringUtils.translate("warehouse_summary.gui.title.warehouse_summary", warehouseName);
    }

    @Override
    protected int getBrowserWidth()
    {
        return this.getScreenWidth() - 20;
    }

    @Override
    protected int getBrowserHeight()
    {
        return this.getScreenHeight() - 114;
    }

    @Override
    protected WidgetListWarehouseItems createListWidget(int listX, int listY)
    {
        return new WidgetListWarehouseItems(listX, listY, this.getBrowserWidth(), this.getBrowserHeight(), this);
    }

    private void ensureTextInputStarted()
    {
        if (this.mc.gui.screen() == this)
        {
            this.mc.textInputManager().startTextInput(this);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubleClick)
    {
        boolean handled = super.mouseClicked(click, doubleClick);
        this.ensureTextInputStarted();
        return handled;
    }

    @Override
    public boolean keyPressed(KeyEvent input)
    {
        boolean handled = super.keyPressed(input);
        this.ensureTextInputStarted();
        return handled;
    }

    @Override
    public void initGui()
    {
        this.refreshSummaryData();
        super.initGui();
        this.createToolbarButtons();
        this.createSearchBar();
        this.ensureTextInputStarted();
    }

    private void createSearchBar()
    {
        int searchY = 64;
        String clearLabel = StringUtils.translate("warehouse_summary.gui.button.clear_search");
        int clearWidth = Math.max(36, this.getStringWidth(clearLabel) + 12);
        int clearX = this.getScreenWidth() - 10 - clearWidth;

        int searchX = 26;
        int searchWidth = Math.max(120, clearX - searchX - 4);

        this.searchField = new GuiTextFieldGeneric(searchX, searchY, searchWidth, 16, this.font);
        this.searchField.setMaxLength(128);
        this.searchField.setHint(Component.translatable("warehouse_summary.gui.search.hint"));
        this.searchField.setValue(this.searchText);
        this.searchField.setResponder(this::onSearchTextChanged);
        this.addTextField(this.searchField, null);

        this.clearSearchButton = new ButtonGeneric(clearX, searchY - 1, clearWidth, 18, clearLabel);
        this.clearSearchButton.setEnabled(!this.searchText.isEmpty());
        this.clearSearchButton.setHoverStrings(StringUtils.translate("warehouse_summary.gui.hover.clear_search"));
        this.addButton(this.clearSearchButton, new ActionListener(ActionType.CLEAR_SEARCH));
    }

    private void onSearchTextChanged(String newText)
    {
        String normalized = newText != null ? newText : "";

        if (!normalized.equals(this.searchText))
        {
            this.searchText = normalized;

            if (this.clearSearchButton != null)
            {
                this.clearSearchButton.setEnabled(!this.searchText.isEmpty());
            }

            WidgetListWarehouseItems list = this.getListWidget();

            if (list != null)
            {
                list.refreshEntries();
                list.resetScrollbarPosition();
            }
        }
    }

    @Override
    public boolean onKeyTyped(KeyEvent input)
    {
        // Ctrl + F focuses the search box and selects all text
        if (input.key() == ScanCodes.SCAN_F && input.hasControlDown() && this.searchField != null)
        {
            this.searchField.setFocused(true);
            this.searchField.moveCursorToEnd(false);
            this.searchField.setHighlightPos(0);
            this.ensureTextInputStarted();
            return true;
        }

        // Escape clears/unfocuses the search field first unless Shift is held
        if (input.key() == ScanCodes.SCAN_ESCAPE && !input.hasShiftDown() && this.searchField != null)
        {
            if (this.searchField.isFocused())
            {
                if (!this.searchText.isEmpty())
                {
                    this.searchField.setValue("");
                }
                this.searchField.setFocused(false);
                return true;
            }
            else if (!this.searchText.isEmpty())
            {
                this.searchField.setValue("");
                return true;
            }
        }

        return super.onKeyTyped(input);
    }

    @Override
    public boolean onCharTyped(CharacterEvent input)
    {
        if (this.searchField != null && !this.searchField.isFocused() && input.isAllowedChatCharacter())
        {
            this.searchField.setFocused(true);
            if (this.searchField.charTyped(input))
            {
                return true;
            }
        }

        return super.onCharTyped(input);
    }

    private void createToolbarButtons()
    {
        WarehouseDataManager manager = WarehouseDataManager.getInstance();
        String viewingDimId = manager.getEffectiveViewingDimensionId();
        boolean isCurrentDim = manager.isViewingCurrentDimension();
        WarehouseRegion viewing = manager.getViewingWarehouse();
        int dimWarehouseCount = manager.getWarehousesForDimension(viewingDimId).size();
        ExclusionBox editingBlacklist = isCurrentDim ? manager.getEditingBlacklist() : null;

        int x = 10;
        int y = 22;

        // Row 1: Warehouse selector (opens dimension-separated list), New, Rename, Delete, Blacklist Regions
        String switchLabel;

        if (viewing != null)
        {
            if (isCurrentDim)
            {
                switchLabel = StringUtils.translate("warehouse_summary.gui.button.switch_warehouse",
                        viewing.getName(), dimWarehouseCount);
            }
            else
            {
                String dimName = WarehouseDataManager.getDimensionDisplayName(viewingDimId);
                switchLabel = StringUtils.translate("warehouse_summary.gui.button.switch_warehouse_other_dim",
                        GuiBase.TXT_GOLD + dimName + GuiBase.TXT_RST, viewing.getName(), dimWarehouseCount);
            }
        }
        else if (!isCurrentDim)
        {
            String dimName = WarehouseDataManager.getDimensionDisplayName(viewingDimId);
            switchLabel = StringUtils.translate("warehouse_summary.gui.button.no_warehouse_other_dim",
                    GuiBase.TXT_GOLD + dimName + GuiBase.TXT_RST);
        }
        else
        {
            switchLabel = StringUtils.translate("warehouse_summary.gui.button.no_warehouse");
        }

        ButtonGeneric switchBtn = new ButtonGeneric(x, y, -1, 20, switchLabel);
        switchBtn.setHoverStrings(buildRegionHoverInfo(viewing, viewingDimId, isCurrentDim));
        this.addButton(switchBtn, new ActionListener(ActionType.OPEN_WAREHOUSE_LIST));
        x += switchBtn.getWidth() + 2;

        ButtonGeneric newBtn = new ButtonGeneric(x, y, -1, 20, StringUtils.translate("warehouse_summary.gui.button.new_warehouse"));
        newBtn.setEnabled(isCurrentDim);
        newBtn.setHoverStrings(isCurrentDim
                ? StringUtils.translate("warehouse_summary.gui.hover.new_warehouse")
                : StringUtils.translate("warehouse_summary.gui.hover.other_dim_readonly"));
        this.addButton(newBtn, new ActionListener(ActionType.NEW_WAREHOUSE));
        x += newBtn.getWidth() + 2;

        ButtonGeneric renameBtn = new ButtonGeneric(x, y, -1, 20, StringUtils.translate("warehouse_summary.gui.button.rename_warehouse"));
        renameBtn.setEnabled(viewing != null);
        renameBtn.setHoverStrings(StringUtils.translate("warehouse_summary.gui.hover.rename_warehouse"));
        this.addButton(renameBtn, new ActionListener(ActionType.RENAME_WAREHOUSE));
        x += renameBtn.getWidth() + 2;

        ButtonGeneric deleteBtn = new ButtonGeneric(x, y, -1, 20, StringUtils.translate("warehouse_summary.gui.button.delete_warehouse"));
        deleteBtn.setEnabled(viewing != null);
        deleteBtn.setHoverStrings(StringUtils.translate("warehouse_summary.gui.hover.delete_warehouse"));
        this.addButton(deleteBtn, new ActionListener(ActionType.DELETE_WAREHOUSE));
        x += deleteBtn.getWidth() + 2;

        int blacklistCount = viewing != null ? viewing.getBlacklistRegions().size() : 0;
        String blacklistLabel = editingBlacklist != null
                ? GuiBase.TXT_RED + StringUtils.translate("warehouse_summary.gui.button.blacklist_editing", editingBlacklist.getName()) + GuiBase.TXT_RST
                : StringUtils.translate("warehouse_summary.gui.button.blacklist_regions", blacklistCount);
        ButtonGeneric blacklistBtn = new ButtonGeneric(x, y, -1, 20, blacklistLabel);
        blacklistBtn.setEnabled(isCurrentDim && viewing != null);
        blacklistBtn.setHoverStrings(isCurrentDim
                ? StringUtils.translate("warehouse_summary.gui.hover.blacklist_regions")
                : StringUtils.translate("warehouse_summary.gui.hover.other_dim_readonly"));
        this.addButton(blacklistBtn, new ActionListener(ActionType.OPEN_BLACKLISTS));

        // Row 2: Unscanned Highlight, Auto Probe, Refresh, Clear Highlights, Clear Cache, Export
        x = 10;
        y = 43;

        boolean unscannedOn = Configs.Toggles.RENDER_UNSCANNED_CONTAINERS.getBooleanValue();
        ButtonOnOff unscannedBtn = new ButtonOnOff(x, y, -1, false,
                "warehouse_summary.gui.button.highlight_unscanned", unscannedOn);
        unscannedBtn.setHoverStrings(StringUtils.translate("warehouse_summary.gui.hover.highlight_unscanned"));
        this.addButton(unscannedBtn, new ActionListener(ActionType.TOGGLE_UNSCANNED));
        x += unscannedBtn.getWidth() + 2;

        boolean autoProbeOn = Configs.Toggles.AUTO_PROBE_NEARBY_CONTAINERS.getBooleanValue();
        ButtonOnOff autoProbeBtn = new ButtonOnOff(x, y, -1, false,
                "warehouse_summary.gui.button.auto_probe", autoProbeOn);
        autoProbeBtn.setHoverStrings(StringUtils.translate("warehouse_summary.gui.hover.auto_probe"));
        this.addButton(autoProbeBtn, new ActionListener(ActionType.TOGGLE_AUTO_PROBE));
        x += autoProbeBtn.getWidth() + 2;

        ButtonGeneric refreshBtn = new ButtonGeneric(x, y, -1, 18, StringUtils.translate("warehouse_summary.gui.button.refresh"));
        this.addButton(refreshBtn, new ActionListener(ActionType.REFRESH));
        x += refreshBtn.getWidth() + 2;

        ButtonGeneric clearHighlightBtn = new ButtonGeneric(x, y, -1, 18, StringUtils.translate("warehouse_summary.gui.button.clear_highlights"));
        clearHighlightBtn.setEnabled(!WarehouseOverlayRenderer.getInstance().getHighlightedTargets().isEmpty());
        this.addButton(clearHighlightBtn, new ActionListener(ActionType.CLEAR_HIGHLIGHTS));
        x += clearHighlightBtn.getWidth() + 2;

        ButtonGeneric clearCacheBtn = new ButtonGeneric(x, y, -1, 18, StringUtils.translate("warehouse_summary.gui.button.clear_cache"));
        clearCacheBtn.setEnabled(isCurrentDim && viewing != null && viewing.isComplete());
        clearCacheBtn.setHoverStrings(isCurrentDim
                ? StringUtils.translate("warehouse_summary.gui.hover.clear_cache")
                : StringUtils.translate("warehouse_summary.gui.hover.other_dim_readonly"));
        this.addButton(clearCacheBtn, new ActionListener(ActionType.CLEAR_CACHE));
        x += clearCacheBtn.getWidth() + 2;

        ButtonGeneric exportBtn = new ButtonGeneric(x, y, -1, 18, StringUtils.translate("warehouse_summary.gui.button.export"));
        exportBtn.setEnabled(!this.currentResult.getEntries().isEmpty());
        exportBtn.setHoverStrings(StringUtils.translate("warehouse_summary.gui.hover.export"));
        this.addButton(exportBtn, new ActionListener(ActionType.EXPORT));

        ButtonGeneric configBtn = new ButtonGeneric(this.getScreenWidth() - 10, this.getScreenHeight() - 24, -1, true,
                StringUtils.translate("warehouse_summary.gui.button.open_configs"));
        this.addButton(configBtn, new ActionListener(ActionType.OPEN_CONFIGS));
    }

    private static String buildRegionHoverInfo(@Nullable WarehouseRegion region, String dimId, boolean isCurrentDim)
    {
        String dimName = WarehouseDataManager.getDimensionDisplayName(dimId);

        if (region == null)
        {
            return StringUtils.translate("warehouse_summary.gui.hover.open_warehouse_list_empty",
                    dimName, Configs.Generic.TOOL_ITEM.getStringValue());
        }

        BlockPos c1 = region.getCorner1();
        BlockPos c2 = region.getCorner2();
        String s1 = c1 != null ? String.format("(%d, %d, %d)", c1.getX(), c1.getY(), c1.getZ()) : "-";
        String s2 = c2 != null ? String.format("(%d, %d, %d)", c2.getX(), c2.getY(), c2.getZ()) : "-";

        if (region.isComplete())
        {
            return StringUtils.translate("warehouse_summary.gui.hover.region_details",
                    dimName, s1, s2, region.getSizeX(), region.getSizeY(), region.getSizeZ(), region.getVolume());
        }

        return StringUtils.translate("warehouse_summary.gui.hover.region_incomplete", dimName, s1, s2);
    }

    @Override
    public void drawContents(GuiContext ctx, int mouseX, int mouseY, float partialTicks)
    {
        super.drawContents(ctx, mouseX, mouseY, partialTicks);

        // Draw search icon beside the always-visible search box
        MaLiLibIcons.SEARCH.renderAt(ctx, 11, 66, 0, false, false);

        int footerY = this.getScreenHeight() - 18;
        WarehouseRegion region = this.currentResult.getWarehouse();

        if (region == null || !region.isComplete())
        {
            String hint = GuiBase.TXT_GOLD + StringUtils.translate("warehouse_summary.gui.label.setup_hint",
                    Configs.Generic.TOOL_ITEM.getStringValue()) + GuiBase.TXT_RST;
            this.drawString(ctx, hint, 12, footerY, 0xFFFFFFFF);
        }
        else if (!this.currentResult.isCurrentDimension())
        {
            String dimName = WarehouseDataManager.getDimensionDisplayName(this.currentResult.getDimensionId());
            int cachedCount = this.currentResult.getCachedContainersInRegion();
            int typesCount = this.currentResult.getEntries().size();
            long totalPieces = this.currentResult.getTotalItemsCount();
            String summaryLine;

            if (!this.searchText.trim().isEmpty() && this.getListWidget() != null)
            {
                int matchedCount = this.getListWidget().getFilteredEntryCount();
                summaryLine = StringUtils.translate("warehouse_summary.gui.label.footer_stats_other_dim_filtered",
                        GuiBase.TXT_GOLD + dimName + GuiBase.TXT_RST,
                        cachedCount,
                        matchedCount,
                        typesCount,
                        String.format("%,d", totalPieces));
            }
            else
            {
                summaryLine = StringUtils.translate("warehouse_summary.gui.label.footer_stats_other_dim",
                        GuiBase.TXT_GOLD + dimName + GuiBase.TXT_RST,
                        cachedCount,
                        typesCount,
                        String.format("%,d", totalPieces));
            }

            this.drawString(ctx, summaryLine, 12, footerY, 0xFFE0E0E0);
        }
        else
        {
            int loadedCount = this.currentResult.getLoadedContainerCount();
            int unscannedCount = this.currentResult.getUnscannedContainers().size();
            int scannedLoaded = Math.max(0, loadedCount - unscannedCount);
            int typesCount = this.currentResult.getEntries().size();
            long totalPieces = this.currentResult.getTotalItemsCount();

            String statusColor = (unscannedCount == 0 && loadedCount > 0) ? GuiBase.TXT_GREEN : GuiBase.TXT_GOLD;
            String summaryLine;

            if (!this.searchText.trim().isEmpty() && this.getListWidget() != null)
            {
                int matchedCount = this.getListWidget().getFilteredEntryCount();
                summaryLine = StringUtils.translate("warehouse_summary.gui.label.footer_stats_filtered",
                        statusColor + scannedLoaded + " / " + loadedCount + GuiBase.TXT_RST,
                        unscannedCount,
                        matchedCount,
                        typesCount,
                        String.format("%,d", totalPieces));
            }
            else
            {
                summaryLine = StringUtils.translate("warehouse_summary.gui.label.footer_stats",
                        statusColor + scannedLoaded + " / " + loadedCount + GuiBase.TXT_RST,
                        unscannedCount,
                        typesCount,
                        String.format("%,d", totalPieces));
            }

            this.drawString(ctx, summaryLine, 12, footerY, 0xFFE0E0E0);
        }
    }

    private void openCreateWarehouseDialog()
    {
        WarehouseDataManager manager = WarehouseDataManager.getInstance();
        String defaultName = StringUtils.translate("warehouse_summary.default_warehouse_name", manager.getWarehouses().size() + 1);

        GuiWarehouseTextInput dialog = new GuiWarehouseTextInput(64, "warehouse_summary.gui.title.create_warehouse", defaultName, this,
                (IStringConsumerFeedback) (name) -> {
                    if (name == null || name.isBlank())
                    {
                        InfoUtils.showGuiOrInGameMessage(MessageType.ERROR, "warehouse_summary.message.name_cannot_be_empty");
                        return false;
                    }

                    WarehouseRegion created = manager.createNewWarehouse(name);
                    InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, "warehouse_summary.message.warehouse_created", created.getName());
                    return true;
                });
        GuiBase.openGui(dialog);
    }

    private void openRenameWarehouseDialog()
    {
        WarehouseDataManager manager = WarehouseDataManager.getInstance();
        String viewingDimId = manager.getEffectiveViewingDimensionId();
        WarehouseRegion viewing = manager.getViewingWarehouse();

        if (viewing == null)
        {
            return;
        }

        GuiWarehouseTextInput dialog = new GuiWarehouseTextInput(64, "warehouse_summary.gui.title.rename_warehouse", viewing.getName(), this,
                (IStringConsumerFeedback) (name) -> {
                    if (name == null || name.isBlank())
                    {
                        InfoUtils.showGuiOrInGameMessage(MessageType.ERROR, "warehouse_summary.message.name_cannot_be_empty");
                        return false;
                    }

                    if (manager.renameWarehouseInDimension(viewingDimId, viewing.getId(), name))
                    {
                        InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, "warehouse_summary.message.warehouse_renamed", name.trim());
                        return true;
                    }

                    return false;
                });
        GuiBase.openGui(dialog);
    }

    private void exportSummaryToFile()
    {
        List<WarehouseItemEntry> list = this.currentResult.getEntries();

        if (list.isEmpty())
        {
            return;
        }

        boolean csv = GuiBase.isShiftDown();
        DataDump dump = new DataDump(4, csv ? DataDump.Format.CSV : DataDump.Format.ASCII);
        dump.setColumnProperties(1, DataDump.Alignment.RIGHT, true);
        dump.setColumnProperties(2, DataDump.Alignment.RIGHT, false);
        dump.setColumnProperties(3, DataDump.Alignment.RIGHT, true);

        dump.addTitle(
                StringUtils.translate("warehouse_summary.gui.column.item"),
                StringUtils.translate("warehouse_summary.gui.column.warehouse_count"),
                StringUtils.translate("warehouse_summary.gui.column.units"),
                StringUtils.translate("warehouse_summary.gui.column.containers")
        );

        String boxUnit = StringUtils.translate("warehouse_summary.unit.box");
        String stackUnit = StringUtils.translate("warehouse_summary.unit.stack");
        String itemUnit = StringUtils.translate("warehouse_summary.unit.item");

        for (WarehouseItemEntry entry : list)
        {
            dump.addData(
                    entry.getDisplayName(),
                    String.valueOf(entry.getWarehouseCount()),
                    entry.formatSurvivalUnits(boxUnit, stackUnit, itemUnit),
                    String.valueOf(entry.getContainerCount())
            );
        }

        Path exportDir = FileUtils.getConfigDirectory().resolve(Reference.MOD_ID).resolve("exports");
        FileUtils.createDirectoriesIfMissing(exportDir);
        Path outFile = DataDump.dumpDataToFile(exportDir, "warehouse_summary", csv ? ".csv" : ".txt", dump.getLines());

        if (outFile != null)
        {
            InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, "warehouse_summary.message.exported", outFile.getFileName().toString());
        }
    }

    private enum ActionType
    {
        OPEN_WAREHOUSE_LIST,
        NEW_WAREHOUSE,
        RENAME_WAREHOUSE,
        DELETE_WAREHOUSE,
        OPEN_BLACKLISTS,
        TOGGLE_UNSCANNED,
        TOGGLE_AUTO_PROBE,
        REFRESH,
        CLEAR_HIGHLIGHTS,
        CLEAR_CACHE,
        CLEAR_SEARCH,
        EXPORT,
        OPEN_CONFIGS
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
            WarehouseDataManager manager = WarehouseDataManager.getInstance();

            switch (this.type)
            {
                case OPEN_WAREHOUSE_LIST:
                    GuiBase.openGui(new GuiWarehouseList(GuiWarehouseSummary.this));
                    break;

                case NEW_WAREHOUSE:
                    GuiWarehouseSummary.this.openCreateWarehouseDialog();
                    break;

                case RENAME_WAREHOUSE:
                    GuiWarehouseSummary.this.openRenameWarehouseDialog();
                    break;

                case DELETE_WAREHOUSE:
                    if (!GuiBase.isShiftDown())
                    {
                        InfoUtils.showGuiOrInGameMessage(MessageType.WARNING, "warehouse_summary.message.hold_shift_to_confirm");
                        return;
                    }
                    WarehouseRegion viewing = manager.getViewingWarehouse();
                    String viewingDim = manager.getEffectiveViewingDimensionId();
                    if (viewing != null && manager.deleteWarehouseInDimension(viewingDim, viewing.getId()))
                    {
                        InfoUtils.showGuiOrInGameMessage(MessageType.INFO, "warehouse_summary.message.warehouse_deleted");
                        GuiWarehouseSummary.this.initGui();
                    }
                    break;

                case OPEN_BLACKLISTS:
                    GuiBase.openGui(new GuiBlacklistRegions(GuiWarehouseSummary.this));
                    break;

                case TOGGLE_UNSCANNED:
                    Configs.Toggles.RENDER_UNSCANNED_CONTAINERS.toggleBooleanValue();
                    Configs.saveToFile();
                    WarehouseOverlayRenderer.getInstance().forceRefreshUnscannedCache();
                    GuiWarehouseSummary.this.initGui();
                    break;

                case TOGGLE_AUTO_PROBE:
                    Configs.Toggles.AUTO_PROBE_NEARBY_CONTAINERS.toggleBooleanValue();
                    Configs.saveToFile();
                    if (Configs.Toggles.AUTO_PROBE_NEARBY_CONTAINERS.getBooleanValue())
                    {
                        ActiveContainerProber.getInstance().requestImmediateSingleplayerScan();
                    }
                    GuiWarehouseSummary.this.initGui();
                    break;

                case REFRESH:
                    ActiveContainerProber.getInstance().requestImmediateSingleplayerScan();
                    WarehouseOverlayRenderer.getInstance().forceRefreshUnscannedCache();
                    GuiWarehouseSummary.this.initGui();
                    break;

                case CLEAR_HIGHLIGHTS:
                    WarehouseOverlayRenderer.getInstance().clearTargetHighlights();
                    GuiWarehouseSummary.this.initGui();
                    break;

                case CLEAR_CACHE:
                    if (!GuiBase.isShiftDown())
                    {
                        InfoUtils.showGuiOrInGameMessage(MessageType.WARNING, "warehouse_summary.message.hold_shift_to_confirm");
                        return;
                    }
                    ContainerFilter.resetSessionState();
                    int removed = manager.clearCacheForActiveWarehouse();
                    InfoUtils.showGuiOrInGameMessage(MessageType.INFO, "warehouse_summary.message.cache_cleared", removed);
                    GuiWarehouseSummary.this.initGui();
                    break;

                case CLEAR_SEARCH:
                    if (GuiWarehouseSummary.this.searchField != null)
                    {
                        GuiWarehouseSummary.this.searchField.setValue("");
                        GuiWarehouseSummary.this.searchField.setFocused(true);
                    }
                    break;

                case EXPORT:
                    GuiWarehouseSummary.this.exportSummaryToFile();
                    break;

                case OPEN_CONFIGS:
                    GuiConfigs configsGui = new GuiConfigs();
                    configsGui.setParent(GuiWarehouseSummary.this);
                    GuiBase.openGui(configsGui);
                    break;
            }
        }
    }
}
