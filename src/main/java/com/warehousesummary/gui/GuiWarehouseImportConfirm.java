package com.warehousesummary.gui;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiDialogBase;
import fi.dy.masa.malilib.gui.Message.MessageType;
import fi.dy.masa.malilib.gui.button.ButtonBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.button.IButtonActionListener;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.render.RenderUtils;
import fi.dy.masa.malilib.util.InfoUtils;
import fi.dy.masa.malilib.util.StringUtils;
import fi.dy.masa.malilib.util.input.ScanCodes;

import com.warehousesummary.data.WarehouseDataManager;
import com.warehousesummary.selection.WarehouseRegion;
import com.warehousesummary.share.WarehouseShareCodec.SharedBlacklistEntry;
import com.warehousesummary.share.WarehouseShareCodec.SharedWarehousePayload;
import com.warehousesummary.share.WarehouseShareManager;

/**
 * Confirmation dialog shown when importing a shared warehouse region from chat or clipboard.
 * Prompts the user to choose between Overwrite and Save as New when a same-name warehouse exists.
 */
public class GuiWarehouseImportConfirm extends GuiDialogBase
{
    private final SharedWarehousePayload payload;
    private final String targetDimensionId;
    private final boolean hasSameNameConflict;
    private final List<String> infoLines = new ArrayList<>();

    public GuiWarehouseImportConfirm(SharedWarehousePayload payload, @Nullable Screen parent)
    {
        this.payload = payload;
        this.targetDimensionId = WarehouseDataManager.toDimensionStorageId(payload.dimensionLocation());
        this.setParent(parent);
        this.title = StringUtils.translate("warehouse_summary.gui.title.import_confirm");
        this.useTitleHierarchy = false;

        WarehouseRegion existing = WarehouseDataManager.getInstance()
                .findWarehouseByNameInDimension(this.targetDimensionId, payload.name());
        this.hasSameNameConflict = (existing != null);

        this.buildInfoLines();

        int maxLineWidth = this.getStringWidth(this.title) + 20;

        for (String line : this.infoLines)
        {
            maxLineWidth = Math.max(maxLineWidth, this.getStringWidth(line) + 24);
        }

        int buttonsWidth = 20;

        if (this.hasSameNameConflict)
        {
            buttonsWidth += this.getStringWidth(StringUtils.translate("warehouse_summary.gui.button.import_overwrite")) + 14;
            buttonsWidth += this.getStringWidth(StringUtils.translate("warehouse_summary.gui.button.import_save_new")) + 14;
            buttonsWidth += this.getStringWidth(StringUtils.translate("warehouse_summary.gui.button.cancel")) + 14;
            buttonsWidth += 8;
        }
        else
        {
            buttonsWidth += this.getStringWidth(StringUtils.translate("warehouse_summary.gui.button.import_confirm")) + 14;
            buttonsWidth += this.getStringWidth(StringUtils.translate("warehouse_summary.gui.button.cancel")) + 14;
            buttonsWidth += 4;
        }

        int width = Math.max(260, Math.min(480, Math.max(maxLineWidth, buttonsWidth)));
        int height = 34 + this.infoLines.size() * 12 + 32;

        this.setWidthAndHeight(width, height);
        this.centerOnScreen();
    }

    private void buildInfoLines()
    {
        this.infoLines.clear();
        this.infoLines.add(StringUtils.translate("warehouse_summary.gui.import.line_name",
                GuiBase.TXT_WHITE + this.payload.name() + GuiBase.TXT_RST));

        String currentDim = WarehouseShareManager.getCurrentDimensionLocation(this.mc);
        String targetDimName = WarehouseDataManager.getDimensionDisplayName(this.targetDimensionId);
        String currentDimName = WarehouseDataManager.getDimensionDisplayName(WarehouseDataManager.toDimensionStorageId(currentDim));
        boolean sameDim = currentDim.equals(this.payload.dimensionLocation());

        if (sameDim)
        {
            this.infoLines.add(StringUtils.translate("warehouse_summary.gui.import.line_dimension",
                    GuiBase.TXT_AQUA + targetDimName + GuiBase.TXT_RST));
        }
        else
        {
            this.infoLines.add(GuiBase.TXT_GOLD + StringUtils.translate("warehouse_summary.gui.import.line_dimension_auto_target",
                    targetDimName, currentDimName) + GuiBase.TXT_RST);
        }

        this.infoLines.add(StringUtils.translate("warehouse_summary.gui.import.line_corners",
                formatPos(this.payload.corner1()), formatPos(this.payload.corner2())));

        this.infoLines.add(StringUtils.translate("warehouse_summary.gui.import.line_size",
                this.payload.getSizeX(), this.payload.getSizeY(), this.payload.getSizeZ()));

        int blCount = this.payload.blacklists().size();

        if (blCount > 0)
        {
            StringBuilder names = new StringBuilder();
            int shown = Math.min(3, blCount);

            for (int i = 0; i < shown; ++i)
            {
                if (i > 0)
                {
                    names.append(", ");
                }

                SharedBlacklistEntry entry = this.payload.blacklists().get(i);
                names.append(entry.name());
            }

            if (blCount > shown)
            {
                names.append(" ...");
            }

            this.infoLines.add(StringUtils.translate("warehouse_summary.gui.import.line_blacklists_list",
                    blCount, names.toString()));
        }
        else
        {
            this.infoLines.add(StringUtils.translate("warehouse_summary.gui.import.line_blacklists_none"));
        }

        if (this.hasSameNameConflict)
        {
            this.infoLines.add("");
            this.infoLines.add(GuiBase.TXT_GOLD + StringUtils.translate("warehouse_summary.gui.import.conflict_hint_dim",
                    targetDimName, this.payload.name()) + GuiBase.TXT_RST);
        }
    }

    private static String formatPos(BlockPos pos)
    {
        return "(" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")";
    }

    @Override
    public void initGui()
    {
        this.centerOnScreen();

        int x = this.dialogLeft + 10;
        int y = this.dialogTop + this.dialogHeight - 28;

        if (this.hasSameNameConflict)
        {
            ButtonGeneric overwriteBtn = new ButtonGeneric(x, y, -1, 20,
                    StringUtils.translate("warehouse_summary.gui.button.import_overwrite"));
            overwriteBtn.setHoverStrings(StringUtils.translate("warehouse_summary.gui.hover.import_overwrite", this.payload.name()));
            this.addButton(overwriteBtn, new ActionListener(ActionType.OVERWRITE));
            x += overwriteBtn.getWidth() + 4;

            ButtonGeneric saveNewBtn = new ButtonGeneric(x, y, -1, 20,
                    StringUtils.translate("warehouse_summary.gui.button.import_save_new"));
            saveNewBtn.setHoverStrings(StringUtils.translate("warehouse_summary.gui.hover.import_save_new"));
            this.addButton(saveNewBtn, new ActionListener(ActionType.SAVE_NEW));
            x += saveNewBtn.getWidth() + 4;
        }
        else
        {
            ButtonGeneric importBtn = new ButtonGeneric(x, y, -1, 20,
                    StringUtils.translate("warehouse_summary.gui.button.import_confirm"));
            this.addButton(importBtn, new ActionListener(ActionType.SAVE_NEW));
            x += importBtn.getWidth() + 4;
        }

        ButtonGeneric cancelBtn = new ButtonGeneric(x, y, -1, 20,
                StringUtils.translate("warehouse_summary.gui.button.cancel"));
        this.addButton(cancelBtn, new ActionListener(ActionType.CANCEL));
    }

    @Override
    public boolean isPauseScreen()
    {
        return this.getParent() != null && this.getParent().isPauseScreen();
    }

    @Override
    public void drawContents(GuiContext ctx, int mouseX, int mouseY, float partialTicks)
    {
        if (this.getParent() != null)
        {
            this.getParent().extractRenderState(ctx.getGuiGraphics(), mouseX, mouseY, partialTicks);
        }

        ctx.pose().pushMatrix();
        ctx.pose().translate(0, 0);

        RenderUtils.drawOutlinedBox(ctx, this.dialogLeft, this.dialogTop, this.dialogWidth, this.dialogHeight, 0xE8000000, COLOR_HORIZONTAL_BAR);
        this.drawStringWithShadow(ctx, this.getTitleString(), this.dialogLeft + 10, this.dialogTop + 6, COLOR_WHITE);

        int y = this.dialogTop + 24;

        for (String line : this.infoLines)
        {
            if (!line.isEmpty())
            {
                this.drawStringWithShadow(ctx, line, this.dialogLeft + 12, y, 0xFFE0E0E0);
            }

            y += 12;
        }

        this.drawButtons(ctx, mouseX, mouseY, partialTicks);
        ctx.pose().popMatrix();
    }

    @Override
    public boolean onKeyTyped(KeyEvent input)
    {
        if (input.key() == ScanCodes.SCAN_ESCAPE)
        {
            GuiBase.openGui(this.getParent());
            return true;
        }

        if (input.key() == ScanCodes.SCAN_RETURN && !this.hasSameNameConflict)
        {
            this.performImport(false);
            return true;
        }

        return super.onKeyTyped(input);
    }

    private void performImport(boolean overwriteExisting)
    {
        WarehouseRegion imported = WarehouseDataManager.getInstance().importSharedWarehouse(this.payload, overwriteExisting);
        String targetDimName = WarehouseDataManager.getDimensionDisplayName(this.targetDimensionId);

        if (overwriteExisting)
        {
            InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, "warehouse_summary.message.import_overwritten_dim",
                    targetDimName, imported.getName(), imported.getBlacklistRegions().size());
        }
        else
        {
            InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, "warehouse_summary.message.import_saved_new_dim",
                    targetDimName, imported.getName(), imported.getBlacklistRegions().size());
        }

        if (this.getParent() instanceof GuiWarehouseList listGui)
        {
            listGui.switchFilterToDimension(this.targetDimensionId);
        }

        GuiBase.openGui(this.getParent());
    }

    private enum ActionType
    {
        OVERWRITE,
        SAVE_NEW,
        CANCEL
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
                case OVERWRITE:
                    GuiWarehouseImportConfirm.this.performImport(true);
                    break;

                case SAVE_NEW:
                    GuiWarehouseImportConfirm.this.performImport(false);
                    break;

                case CANCEL:
                    GuiBase.openGui(GuiWarehouseImportConfirm.this.getParent());
                    break;
            }
        }
    }
}
