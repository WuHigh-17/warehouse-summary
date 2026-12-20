package com.warehousesummary.event;

import java.util.function.Supplier;
import org.joml.Vector4f;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.profiling.ProfilerFiller;

import fi.dy.masa.malilib.interfaces.IRenderer;

import com.warehousesummary.Reference;
import com.warehousesummary.config.Configs;
import com.warehousesummary.render.WarehouseOverlayRenderer;

public class RenderHandler implements IRenderer
{
    @Override
    public void onRenderWorldLast(RenderTarget fb, CameraRenderState cameraState, Frustum culling,
                                  RenderBuffers buffers, GpuBufferSlice terrainFog, Vector4f fogColor, ProfilerFiller profiler)
    {
        Minecraft mc = Minecraft.getInstance();

        if (Configs.Toggles.MOD_ENABLED.getBooleanValue() && mc.player != null && mc.level != null)
        {
            profiler.push("warehouse_summary_boxes");
            WarehouseOverlayRenderer.getInstance().renderWorldOverlays(mc);
            profiler.pop();
        }
    }

    @Override
    public Supplier<String> getProfilerSectionSupplier()
    {
        return () -> Reference.MOD_ID + "_renderer";
    }
}
