package com.warehousesummary.gui.widgets;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.render.RenderUtils;
import fi.dy.masa.malilib.util.StringUtils;

/**
 * Compact dimension dropdown selector styled after waypoint dimension pickers:
 * displays the active dimension label with count and an arrow indicator,
 * and opens an overlay list showing dimension name on the left and warehouse count on the right.
 */
public class WidgetDimensionDropdown
{
    public record DimensionOption(boolean auto, String dimensionId, String displayName, int warehouseCount)
    {
        public String getHeaderLabel()
        {
            if (this.auto)
            {
                return StringUtils.translate("warehouse_summary.gui.button.dim_auto_count",
                        this.displayName, this.warehouseCount);
            }

            return StringUtils.translate("warehouse_summary.gui.button.dim_tab",
                    this.displayName, this.warehouseCount);
        }

        public String getRowName()
        {
            if (this.auto)
            {
                return StringUtils.translate("warehouse_summary.gui.button.dim_auto", this.displayName);
            }

            return this.displayName;
        }
    }

    private static final int ROW_HEIGHT = 18;
    private static final int MAX_VISIBLE_ROWS = 8;

    private final int x;
    private final int y;
    private final int width;
    private final int height;
    private final List<DimensionOption> options = new ArrayList<>();
    private final Consumer<DimensionOption> onSelect;

    private int selectedIndex;
    private int scrollOffset;
    private boolean open;

    public WidgetDimensionDropdown(int x, int y, int width, int height,
                                   List<DimensionOption> options,
                                   int selectedIndex,
                                   Consumer<DimensionOption> onSelect)
    {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.options.addAll(options);
        this.selectedIndex = Math.max(0, Math.min(selectedIndex, Math.max(0, options.size() - 1)));
        this.onSelect = onSelect;
    }

    public boolean isOpen()
    {
        return this.open;
    }

    public void close()
    {
        this.open = false;
    }

    public int getX()
    {
        return this.x;
    }

    public int getY()
    {
        return this.y;
    }

    public int getWidth()
    {
        return this.width;
    }

    public int getHeight()
    {
        return this.height;
    }

    public void selectRelative(int delta)
    {
        if (this.options.isEmpty())
        {
            return;
        }

        int size = this.options.size();
        int next = ((this.selectedIndex + delta) % size + size) % size;
        this.selectedIndex = next;
        this.open = false;
        this.onSelect.accept(this.options.get(next));
    }

    @Nullable
    public DimensionOption getSelectedOption()
    {
        if (this.selectedIndex >= 0 && this.selectedIndex < this.options.size())
        {
            return this.options.get(this.selectedIndex);
        }

        return null;
    }

    public boolean isMouseOverHeader(int mouseX, int mouseY)
    {
        return mouseX >= this.x && mouseX < this.x + this.width &&
               mouseY >= this.y && mouseY < this.y + this.height;
    }

    public boolean isMouseOverDropdown(int mouseX, int mouseY)
    {
        if (!this.open || this.options.isEmpty())
        {
            return false;
        }

        int visibleCount = Math.min(MAX_VISIBLE_ROWS, this.options.size());
        int listTop = this.y + this.height + 1;
        int listHeight = visibleCount * ROW_HEIGHT + 2;

        return mouseX >= this.x && mouseX < this.x + this.width &&
               mouseY >= listTop && mouseY < listTop + listHeight;
    }

    public boolean onMouseClicked(int mouseX, int mouseY, int mouseButton)
    {
        // In MC 26.3 (SDL3), left mouse button is 1 (SDL_BUTTON_LEFT); also accept 0 for compatibility
        boolean isLeftClick = (mouseButton == 1 || mouseButton == 0);

        if (!isLeftClick)
        {
            if (this.open)
            {
                this.open = false;
                return true;
            }
            return false;
        }

        if (this.isMouseOverHeader(mouseX, mouseY))
        {
            playClickSound();
            this.open = !this.open;
            this.ensureSelectedVisible();
            return true;
        }

        if (this.open)
        {
            if (this.isMouseOverDropdown(mouseX, mouseY))
            {
                int listTop = this.y + this.height + 2;
                int relRow = (mouseY - listTop) / ROW_HEIGHT;
                int index = this.scrollOffset + relRow;

                if (index >= 0 && index < this.options.size())
                {
                    playClickSound();
                    this.selectedIndex = index;
                    this.open = false;
                    this.onSelect.accept(this.options.get(index));
                }

                return true;
            }

            // Clicking outside while open closes the dropdown and consumes the click
            this.open = false;
            return true;
        }

        return false;
    }

    private static void playClickSound()
    {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    public boolean onMouseScrolled(double mouseX, double mouseY, double verticalAmount)
    {
        if (!this.open)
        {
            return false;
        }

        if (this.isMouseOverDropdown((int) mouseX, (int) mouseY) || this.isMouseOverHeader((int) mouseX, (int) mouseY))
        {
            int maxScroll = Math.max(0, this.options.size() - MAX_VISIBLE_ROWS);

            if (maxScroll > 0)
            {
                int delta = verticalAmount < 0 ? 1 : -1;
                this.scrollOffset = Math.max(0, Math.min(maxScroll, this.scrollOffset + delta));
            }

            return true;
        }

        return true;
    }

    private void ensureSelectedVisible()
    {
        int maxScroll = Math.max(0, this.options.size() - MAX_VISIBLE_ROWS);

        if (this.selectedIndex < this.scrollOffset)
        {
            this.scrollOffset = this.selectedIndex;
        }
        else if (this.selectedIndex >= this.scrollOffset + MAX_VISIBLE_ROWS)
        {
            this.scrollOffset = this.selectedIndex - MAX_VISIBLE_ROWS + 1;
        }

        this.scrollOffset = Math.max(0, Math.min(maxScroll, this.scrollOffset));
    }

    public void renderHeader(GuiContext ctx, int mouseX, int mouseY)
    {
        boolean hovered = this.isMouseOverHeader(mouseX, mouseY);
        int bgColor = (hovered || this.open) ? 0xE0383C46 : 0xD822262E;
        int borderColor = this.open ? 0xFFD0D8E8 : (hovered ? 0xFFB0B8C8 : 0xFF707888);

        RenderUtils.drawOutlinedBox(ctx, this.x, this.y, this.width, this.height, bgColor, borderColor);

        DimensionOption selected = this.getSelectedOption();
        String label = selected != null ? selected.getHeaderLabel() : "-";
        int labelWidth = StringUtils.getStringWidth(label);
        int textX = this.x + Math.max(8, (this.width - 14 - labelWidth) / 2);
        int textY = this.y + (this.height - 8) / 2;
        ctx.drawString(ctx.fontRenderer(), label, textX, textY, 0xFFFFFFFF, true);

        int arrowCenterX = this.x + this.width - 9;
        int arrowTopY = this.y + (this.height - 3) / 2;
        int arrowColor = 0xFFC8D0DC;

        if (this.open)
        {
            RenderUtils.drawRect(ctx, arrowCenterX,     arrowTopY,     1, 1, arrowColor);
            RenderUtils.drawRect(ctx, arrowCenterX - 1, arrowTopY + 1, 3, 1, arrowColor);
            RenderUtils.drawRect(ctx, arrowCenterX - 2, arrowTopY + 2, 5, 1, arrowColor);
        }
        else
        {
            RenderUtils.drawRect(ctx, arrowCenterX - 2, arrowTopY,     5, 1, arrowColor);
            RenderUtils.drawRect(ctx, arrowCenterX - 1, arrowTopY + 1, 3, 1, arrowColor);
            RenderUtils.drawRect(ctx, arrowCenterX,     arrowTopY + 2, 1, 1, arrowColor);
        }
    }

    public void renderOverlay(GuiContext ctx, int mouseX, int mouseY)
    {
        if (!this.open || this.options.isEmpty())
        {
            return;
        }

        int visibleCount = Math.min(MAX_VISIBLE_ROWS, this.options.size());
        int listTop = this.y + this.height + 1;
        int listHeight = visibleCount * ROW_HEIGHT + 2;

        RenderUtils.drawOutlinedBox(ctx, this.x, listTop, this.width, listHeight, 0xF5141820, 0xFFA0AABB);

        int maxScroll = Math.max(0, this.options.size() - MAX_VISIBLE_ROWS);
        int contentRightPadding = maxScroll > 0 ? 10 : 6;

        for (int row = 0; row < visibleCount; ++row)
        {
            int index = this.scrollOffset + row;

            if (index >= this.options.size())
            {
                break;
            }

            DimensionOption opt = this.options.get(index);
            int rowY = listTop + 1 + row * ROW_HEIGHT;
            boolean isSelected = (index == this.selectedIndex);
            boolean isHovered = mouseX >= this.x + 1 && mouseX < this.x + this.width - 1 &&
                                mouseY >= rowY && mouseY < rowY + ROW_HEIGHT;

            if (isHovered)
            {
                RenderUtils.drawRect(ctx, this.x + 1, rowY, this.width - 2, ROW_HEIGHT, 0xFF2D3C54);
            }
            else if (isSelected)
            {
                RenderUtils.drawRect(ctx, this.x + 1, rowY, this.width - 2, ROW_HEIGHT, 0xFF202A3C);
            }

            int textY = rowY + (ROW_HEIGHT - 8) / 2;
            int nameColor = isSelected ? 0xFFFFFF55 : 0xFFE8ECF2;
            ctx.drawString(ctx.fontRenderer(), opt.getRowName(), this.x + 8, textY, nameColor, true);

            String countStr = String.valueOf(opt.warehouseCount());
            int countWidth = StringUtils.getStringWidth(countStr);
            int countX = this.x + this.width - contentRightPadding - countWidth;
            int countColor = opt.warehouseCount() > 0 ? 0xFFD0D8E8 : 0xFF808894;
            ctx.drawString(ctx.fontRenderer(), countStr, countX, textY, countColor, true);
        }

        if (maxScroll > 0)
        {
            int trackX = this.x + this.width - 5;
            int trackY = listTop + 2;
            int trackH = listHeight - 4;
            RenderUtils.drawRect(ctx, trackX, trackY, 3, trackH, 0x60000000);

            int thumbH = Math.max(12, trackH * visibleCount / this.options.size());
            int thumbY = trackY + (trackH - thumbH) * this.scrollOffset / maxScroll;
            RenderUtils.drawRect(ctx, trackX, thumbY, 3, thumbH, 0xFFA0B0C8);
        }
    }
}
