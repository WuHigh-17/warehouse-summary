package com.warehousesummary.event;

import net.minecraft.client.Minecraft;

import fi.dy.masa.malilib.interfaces.IClientTickHandler;

import com.warehousesummary.config.Configs;
import com.warehousesummary.render.WarehouseOverlayRenderer;
import com.warehousesummary.tracker.ActiveContainerProber;
import com.warehousesummary.tracker.ContainerInteractionTracker;

public class ClientTickHandler implements IClientTickHandler
{
    @Override
    public void onClientTick(Minecraft mc)
    {
        if (mc.level != null && mc.player != null)
        {
            if (Configs.Toggles.MOD_ENABLED.getBooleanValue() &&
                Configs.Toggles.PASSIVE_CONTAINER_TRACKING.getBooleanValue())
            {
                ContainerInteractionTracker.getInstance().onClientTick(mc);
            }

            ActiveContainerProber.getInstance().onClientTick(mc);
            WarehouseOverlayRenderer.getInstance().onClientTick();
        }
    }
}
