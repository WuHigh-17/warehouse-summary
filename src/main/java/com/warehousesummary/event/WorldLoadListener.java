package com.warehousesummary.event;

import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

import fi.dy.masa.malilib.interfaces.IWorldLoadListener;

import com.warehousesummary.data.WarehouseDataManager;
import com.warehousesummary.render.WarehouseOverlayRenderer;
import com.warehousesummary.share.WarehouseShareManager;
import com.warehousesummary.tracker.ActiveContainerProber;
import com.warehousesummary.tracker.ContainerFilter;
import com.warehousesummary.tracker.ContainerInteractionTracker;

public class WorldLoadListener implements IWorldLoadListener
{
    @Override
    public void onWorldLoadPre(@Nullable ClientLevel worldBefore, @Nullable ClientLevel worldAfter, Minecraft mc)
    {
        if (worldBefore != null)
        {
            WarehouseDataManager.getInstance().saveCurrentDimensionData();
        }
    }

    @Override
    public void onWorldLoadPost(@Nullable ClientLevel worldBefore, @Nullable ClientLevel worldAfter, Minecraft mc)
    {
        ContainerInteractionTracker.getInstance().reset();
        ActiveContainerProber.getInstance().reset();
        ContainerFilter.resetSessionState();
        WarehouseShareManager.clearSessionCache();
        WarehouseOverlayRenderer.getInstance().clearTargetHighlights();

        if (worldAfter != null)
        {
            WarehouseDataManager.getInstance().onWorldOrDimensionLoaded(mc, worldAfter);
        }
        else
        {
            WarehouseDataManager.getInstance().clearInMemoryState();
        }
    }
}
