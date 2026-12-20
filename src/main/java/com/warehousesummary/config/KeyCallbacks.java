package com.warehousesummary.config;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.Message.MessageType;
import fi.dy.masa.malilib.hotkeys.IHotkeyCallback;
import fi.dy.masa.malilib.hotkeys.IKeybind;
import fi.dy.masa.malilib.hotkeys.KeyAction;
import fi.dy.masa.malilib.util.InfoUtils;

import com.warehousesummary.data.WarehouseDataManager;
import com.warehousesummary.gui.GuiBlacklistRegions;
import com.warehousesummary.gui.GuiConfigs;
import com.warehousesummary.gui.GuiWarehouseSummary;
import com.warehousesummary.render.WarehouseOverlayRenderer;
import com.warehousesummary.selection.WarehouseRegion;

public class KeyCallbacks
{
    public static void init(Minecraft mc)
    {
        IHotkeyCallback callback = new KeyCallbackAdjustable(mc);

        Hotkeys.OPEN_GUI_WAREHOUSE_SUMMARY.getKeybind().setCallback(callback);
        Hotkeys.OPEN_GUI_SETTINGS.getKeybind().setCallback(callback);
        Hotkeys.OPEN_GUI_BLACKLIST_REGIONS.getKeybind().setCallback(callback);
        Hotkeys.SET_CORNER_1.getKeybind().setCallback(callback);
        Hotkeys.SET_CORNER_2.getKeybind().setCallback(callback);
        Hotkeys.CREATE_WAREHOUSE_HERE.getKeybind().setCallback(callback);
        Hotkeys.CLEAR_CONTAINER_HIGHLIGHTS.getKeybind().setCallback(callback);
    }

    private record KeyCallbackAdjustable(Minecraft mc) implements IHotkeyCallback
    {
        @Override
        public boolean onKeyAction(KeyAction action, IKeybind key)
        {
            if (this.mc.player == null || this.mc.level == null)
            {
                return false;
            }

            if (key == Hotkeys.OPEN_GUI_WAREHOUSE_SUMMARY.getKeybind())
            {
                GuiBase.openGui(new GuiWarehouseSummary());
                return true;
            }
            else if (key == Hotkeys.OPEN_GUI_SETTINGS.getKeybind())
            {
                GuiBase.openGui(new GuiConfigs());
                return true;
            }
            else if (key == Hotkeys.OPEN_GUI_BLACKLIST_REGIONS.getKeybind())
            {
                if (WarehouseDataManager.getInstance().getActiveWarehouse() == null)
                {
                    InfoUtils.showGuiOrInGameMessage(MessageType.WARNING, "warehouse_summary.message.no_active_warehouse");
                    return true;
                }
                GuiBase.openGui(new GuiBlacklistRegions(null));
                return true;
            }
            else if (key == Hotkeys.SET_CORNER_1.getKeybind())
            {
                BlockPos target = getTargetOrPlayerPos(this.mc);
                WarehouseDataManager.getInstance().setActiveCorner1(target);
                return true;
            }
            else if (key == Hotkeys.SET_CORNER_2.getKeybind())
            {
                BlockPos target = getTargetOrPlayerPos(this.mc);
                WarehouseDataManager.getInstance().setActiveCorner2(target);
                return true;
            }
            else if (key == Hotkeys.CREATE_WAREHOUSE_HERE.getKeybind())
            {
                BlockPos pos = this.mc.player.blockPosition();
                WarehouseRegion created = WarehouseDataManager.getInstance().createNewWarehouseAt(pos);
                InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, "warehouse_summary.message.warehouse_created", created.getName());
                return true;
            }
            else if (key == Hotkeys.CLEAR_CONTAINER_HIGHLIGHTS.getKeybind())
            {
                WarehouseOverlayRenderer.getInstance().clearTargetHighlights();
                InfoUtils.showGuiOrInGameMessage(MessageType.INFO, "warehouse_summary.message.highlights_cleared");
                return true;
            }

            return false;
        }

        private static BlockPos getTargetOrPlayerPos(Minecraft mc)
        {
            if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK && mc.hitResult instanceof BlockHitResult blockHit)
            {
                return blockHit.getBlockPos().immutable();
            }

            return mc.player.blockPosition().immutable();
        }
    }
}
