package com.warehousesummary.render;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

import fi.dy.masa.malilib.render.RenderUtils;
import fi.dy.masa.malilib.util.data.Color4f;

import com.warehousesummary.aggregator.WarehouseAggregator;
import com.warehousesummary.cache.ContainerSnapshot;
import com.warehousesummary.config.Configs;
import com.warehousesummary.data.WarehouseDataManager;
import com.warehousesummary.selection.ExclusionBox;
import com.warehousesummary.selection.SelectedCorner;
import com.warehousesummary.selection.WarehouseRegion;

public class WarehouseOverlayRenderer
{
    private static final WarehouseOverlayRenderer INSTANCE = new WarehouseOverlayRenderer();

    private final Color4f axisColorX = new Color4f(1.0f, 0.25f, 0.25f);
    private final Color4f axisColorY = new Color4f(0.25f, 1.0f, 0.25f);
    private final Color4f axisColorZ = new Color4f(0.25f, 0.25f, 1.0f);
    private final Color4f overlapColor = new Color4f(1.0f, 0.1f, 1.0f);

    private final Set<BlockPos> highlightedTargets = new LinkedHashSet<>();
    private final Set<BlockPos> cachedUnscannedPositions = new LinkedHashSet<>();
    private long targetHighlightExpireAtMs;
    private int unscannedRefreshTicker;

    private WarehouseOverlayRenderer()
    {
    }

    public static WarehouseOverlayRenderer getInstance()
    {
        return INSTANCE;
    }

    public void highlightTargetContainers(Collection<BlockPos> positions)
    {
        this.highlightedTargets.clear();

        for (BlockPos pos : positions)
        {
            this.highlightedTargets.add(pos.immutable());
        }

        long durationMs = (long) Configs.Generic.HIGHLIGHT_DURATION_SECONDS.getIntegerValue() * 1000L;
        this.targetHighlightExpireAtMs = System.currentTimeMillis() + durationMs;
    }

    public void clearTargetHighlights()
    {
        this.highlightedTargets.clear();
        this.targetHighlightExpireAtMs = 0L;
    }

    public Set<BlockPos> getHighlightedTargets()
    {
        return this.highlightedTargets;
    }

    public void onClientTick()
    {
        if (!this.highlightedTargets.isEmpty() && System.currentTimeMillis() >= this.targetHighlightExpireAtMs)
        {
            this.highlightedTargets.clear();
        }

        if (Configs.Toggles.RENDER_UNSCANNED_CONTAINERS.getBooleanValue())
        {
            ++this.unscannedRefreshTicker;

            if (this.unscannedRefreshTicker >= 20)
            {
                this.unscannedRefreshTicker = 0;
                this.refreshUnscannedCache();
            }
        }
        else if (!this.cachedUnscannedPositions.isEmpty())
        {
            this.cachedUnscannedPositions.clear();
        }
    }

    public void forceRefreshUnscannedCache()
    {
        this.refreshUnscannedCache();
    }

    private void refreshUnscannedCache()
    {
        this.cachedUnscannedPositions.clear();
        Minecraft mc = Minecraft.getInstance();
        WarehouseRegion active = WarehouseDataManager.getInstance().getActiveWarehouse();

        if (mc.level == null || active == null || !active.isComplete())
        {
            return;
        }

        Set<BlockPos> loaded = WarehouseAggregator.scanLoadedContainersInRegion(mc.level, active);
        Map<BlockPos, ContainerSnapshot> cached = WarehouseDataManager.getInstance().getAllCachedSnapshots();

        for (BlockPos pos : loaded)
        {
            if (!cached.containsKey(pos))
            {
                this.cachedUnscannedPositions.add(pos);
            }
        }
    }

    public void renderWorldOverlays(Minecraft mc)
    {
        WarehouseDataManager manager = WarehouseDataManager.getInstance();
        WarehouseRegion active = manager.getActiveWarehouse();
        ExclusionBox editingBlacklist = manager.getEditingBlacklist();

        if (Configs.Toggles.RENDER_WAREHOUSE_BOX.getBooleanValue() && active != null)
        {
            SelectedCorner activeCorner = (editingBlacklist == null) ? active.getSelectedCorner() : SelectedCorner.NONE;
            this.renderWarehouseSelectionBox(active, activeCorner);
        }

        if (Configs.Toggles.RENDER_BLACKLIST_BOXES.getBooleanValue() && active != null)
        {
            for (ExclusionBox box : active.getBlacklistRegions())
            {
                boolean isEditingThis = editingBlacklist != null && editingBlacklist.getId().equals(box.getId());
                SelectedCorner corner = isEditingThis ? box.getSelectedCorner() : SelectedCorner.NONE;
                this.renderBlacklistBox(box, isEditingThis, corner);
            }
        }

        boolean throughBlocks = Configs.Visuals.RENDER_HIGHLIGHT_THROUGH_BLOCKS.getBooleanValue();
        float containerLineWidth = Configs.Visuals.CONTAINER_HIGHLIGHT_LINE_WIDTH.getFloatValue();

        if (Configs.Toggles.RENDER_UNSCANNED_CONTAINERS.getBooleanValue() && !this.cachedUnscannedPositions.isEmpty())
        {
            Color4f unscannedColor = Color4f.fromColor(Configs.Colors.UNSCANNED_CONTAINER_COLOR.getIntegerValue());

            for (BlockPos pos : this.cachedUnscannedPositions)
            {
                RenderUtils.renderBlockOutline(pos, 0.002f, containerLineWidth, unscannedColor, throughBlocks);
            }
        }

        if (Configs.Toggles.RENDER_TARGET_HIGHLIGHTS.getBooleanValue() && !this.highlightedTargets.isEmpty())
        {
            Color4f targetColor = Color4f.fromColor(Configs.Colors.TARGET_CONTAINER_COLOR.getIntegerValue());
            Color4f targetSideColor = Color4f.fromColor(targetColor, 0.30f);

            for (BlockPos pos : this.highlightedTargets)
            {
                RenderUtils.renderAreaSides(pos, pos, targetSideColor);
                RenderUtils.renderBlockOutline(pos, 0.004f, containerLineWidth + 0.5f, targetColor, throughBlocks);
            }
        }
    }

    private void renderWarehouseSelectionBox(WarehouseRegion region, SelectedCorner selectedCorner)
    {
        BlockPos pos1 = region.getCorner1();
        BlockPos pos2 = region.getCorner2();

        if (pos1 == null && pos2 == null)
        {
            return;
        }

        Color4f selectedColor = Color4f.fromColor(Configs.Colors.SELECTED_CORNER_COLOR.getIntegerValue());
        Color4f color1 = selectedCorner == SelectedCorner.CORNER_1
                ? selectedColor
                : Color4f.fromColor(Configs.Colors.CORNER_1_COLOR.getIntegerValue());
        Color4f color2 = selectedCorner == SelectedCorner.CORNER_2
                ? selectedColor
                : Color4f.fromColor(Configs.Colors.CORNER_2_COLOR.getIntegerValue());
        float lineWidth = Configs.Visuals.SELECTION_BOX_LINE_WIDTH.getFloatValue();
        float expand = 0.001f;

        if (pos1 != null && pos2 != null)
        {
            if (!pos1.equals(pos2))
            {
                RenderUtils.renderAreaOutlineNoCorners(pos1, pos2, lineWidth, this.axisColorX, this.axisColorY, this.axisColorZ);

                if (Configs.Visuals.RENDER_SELECTION_BOX_SIDES.getBooleanValue())
                {
                    Color4f sideColor = Color4f.fromColor(Configs.Colors.WAREHOUSE_BOX_SIDE_COLOR.getIntegerValue());
                    RenderUtils.renderAreaSides(pos1, pos2, sideColor);
                }

                renderSelectedCornerFace(pos1, pos2, selectedCorner, selectedColor);

                RenderUtils.renderBlockOutline(pos1, expand, lineWidth + 0.5f, color1, false);
                RenderUtils.renderBlockOutline(pos2, expand, lineWidth + 0.5f, color2, false);
            }
            else
            {
                renderSelectedCornerFace(pos1, pos2, selectedCorner, selectedColor);
                RenderUtils.renderBlockOutlineOverlapping(pos1, expand, lineWidth + 0.5f, color1, color2, this.overlapColor, false);
            }
        }
        else if (pos1 != null)
        {
            renderSelectedCornerFace(pos1, null, selectedCorner, selectedColor);
            RenderUtils.renderBlockOutline(pos1, expand, lineWidth + 0.5f, color1, false);
        }
        else
        {
            renderSelectedCornerFace(null, pos2, selectedCorner, selectedColor);
            RenderUtils.renderBlockOutline(pos2, expand, lineWidth + 0.5f, color2, false);
        }
    }

    private void renderBlacklistBox(ExclusionBox box, boolean isEditing, SelectedCorner selectedCorner)
    {
        BlockPos pos1 = box.getCorner1();
        BlockPos pos2 = box.getCorner2();

        if (pos1 == null && pos2 == null)
        {
            return;
        }

        Color4f outlineColor = Color4f.fromColor(Configs.Colors.BLACKLIST_BOX_OUTLINE_COLOR.getIntegerValue());
        Color4f sideColor = Color4f.fromColor(Configs.Colors.BLACKLIST_BOX_SIDE_COLOR.getIntegerValue());
        Color4f selectedColor = Color4f.fromColor(Configs.Colors.SELECTED_CORNER_COLOR.getIntegerValue());
        float lineWidth = Configs.Visuals.SELECTION_BOX_LINE_WIDTH.getFloatValue() + (isEditing ? 0.5f : 0.0f);
        float expand = 0.002f;

        Color4f color1 = selectedCorner == SelectedCorner.CORNER_1 ? selectedColor : outlineColor;
        Color4f color2 = selectedCorner == SelectedCorner.CORNER_2 ? selectedColor : outlineColor;

        if (pos1 != null && pos2 != null)
        {
            if (!pos1.equals(pos2))
            {
                RenderUtils.renderAreaOutlineNoCorners(pos1, pos2, lineWidth, outlineColor, outlineColor, outlineColor);

                if (Configs.Visuals.RENDER_SELECTION_BOX_SIDES.getBooleanValue())
                {
                    RenderUtils.renderAreaSides(pos1, pos2, sideColor);
                }

                if (isEditing)
                {
                    renderSelectedCornerFace(pos1, pos2, selectedCorner, selectedColor);
                }

                RenderUtils.renderBlockOutline(pos1, expand, lineWidth + 0.5f, color1, false);
                RenderUtils.renderBlockOutline(pos2, expand, lineWidth + 0.5f, color2, false);
            }
            else
            {
                if (isEditing)
                {
                    renderSelectedCornerFace(pos1, pos2, selectedCorner, selectedColor);
                }
                RenderUtils.renderBlockOutline(pos1, expand, lineWidth + 0.5f, isEditing ? selectedColor : outlineColor, false);
            }
        }
        else if (pos1 != null)
        {
            if (isEditing)
            {
                renderSelectedCornerFace(pos1, null, selectedCorner, selectedColor);
            }
            RenderUtils.renderBlockOutline(pos1, expand, lineWidth + 0.5f, color1, false);
        }
        else
        {
            if (isEditing)
            {
                renderSelectedCornerFace(null, pos2, selectedCorner, selectedColor);
            }
            RenderUtils.renderBlockOutline(pos2, expand, lineWidth + 0.5f, color2, false);
        }
    }

    private static void renderSelectedCornerFace(@Nullable BlockPos pos1, @Nullable BlockPos pos2,
                                                 SelectedCorner selectedCorner, Color4f selectedColor)
    {
        Color4f faceColor = Color4f.fromColor(selectedColor, 0.35f);

        if (selectedCorner == SelectedCorner.CORNER_1 && pos1 != null)
        {
            RenderUtils.renderAreaSides(pos1, pos1, faceColor);
        }
        else if (selectedCorner == SelectedCorner.CORNER_2 && pos2 != null)
        {
            RenderUtils.renderAreaSides(pos2, pos2, faceColor);
        }
    }
}
