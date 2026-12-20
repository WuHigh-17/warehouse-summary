package com.warehousesummary.selection;

import java.util.UUID;
import javax.annotation.Nullable;
import com.google.gson.JsonObject;

import net.minecraft.core.BlockPos;

/**
 * A 3D exclusion/blacklist sub-region inside a warehouse.
 * Containers inside this box are never tracked, auto-probed, highlighted as unscanned, or counted.
 */
public class ExclusionBox
{
    private final String id;
    private String name;
    @Nullable private BlockPos corner1;
    @Nullable private BlockPos corner2;
    private SelectedCorner selectedCorner = SelectedCorner.NONE;

    public ExclusionBox(String name)
    {
        this(UUID.randomUUID().toString(), name, null, null);
    }

    public ExclusionBox(String id, String name, @Nullable BlockPos corner1, @Nullable BlockPos corner2)
    {
        this.id = id;
        this.name = name;
        this.corner1 = corner1 != null ? corner1.immutable() : null;
        this.corner2 = corner2 != null ? corner2.immutable() : null;
    }

    public String getId()
    {
        return this.id;
    }

    public String getName()
    {
        return this.name;
    }

    public void setName(String name)
    {
        if (name != null && !name.isBlank())
        {
            this.name = name.trim();
        }
    }

    @Nullable
    public BlockPos getCorner1()
    {
        return this.corner1;
    }

    public void setCorner1(@Nullable BlockPos corner1)
    {
        this.corner1 = corner1 != null ? corner1.immutable() : null;
    }

    @Nullable
    public BlockPos getCorner2()
    {
        return this.corner2;
    }

    public void setCorner2(@Nullable BlockPos corner2)
    {
        this.corner2 = corner2 != null ? corner2.immutable() : null;
    }

    public SelectedCorner getSelectedCorner()
    {
        return this.selectedCorner;
    }

    public void setSelectedCorner(SelectedCorner selectedCorner)
    {
        this.selectedCorner = selectedCorner != null ? selectedCorner : SelectedCorner.NONE;
    }

    public boolean isComplete()
    {
        return this.corner1 != null && this.corner2 != null;
    }

    public int getMinX()
    {
        return this.isComplete() ? Math.min(this.corner1.getX(), this.corner2.getX()) : 0;
    }

    public int getMinY()
    {
        return this.isComplete() ? Math.min(this.corner1.getY(), this.corner2.getY()) : 0;
    }

    public int getMinZ()
    {
        return this.isComplete() ? Math.min(this.corner1.getZ(), this.corner2.getZ()) : 0;
    }

    public int getMaxX()
    {
        return this.isComplete() ? Math.max(this.corner1.getX(), this.corner2.getX()) : 0;
    }

    public int getMaxY()
    {
        return this.isComplete() ? Math.max(this.corner1.getY(), this.corner2.getY()) : 0;
    }

    public int getMaxZ()
    {
        return this.isComplete() ? Math.max(this.corner1.getZ(), this.corner2.getZ()) : 0;
    }

    public int getSizeX()
    {
        return this.isComplete() ? (this.getMaxX() - this.getMinX() + 1) : 0;
    }

    public int getSizeY()
    {
        return this.isComplete() ? (this.getMaxY() - this.getMinY() + 1) : 0;
    }

    public int getSizeZ()
    {
        return this.isComplete() ? (this.getMaxZ() - this.getMinZ() + 1) : 0;
    }

    public long getVolume()
    {
        return (long) this.getSizeX() * (long) this.getSizeY() * (long) this.getSizeZ();
    }

    public boolean contains(BlockPos pos)
    {
        if (!this.isComplete())
        {
            return false;
        }

        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();

        return x >= this.getMinX() && x <= this.getMaxX() &&
               y >= this.getMinY() && y <= this.getMaxY() &&
               z >= this.getMinZ() && z <= this.getMaxZ();
    }

    public JsonObject toJson()
    {
        JsonObject obj = new JsonObject();
        obj.addProperty("id", this.id);
        obj.addProperty("name", this.name);

        if (this.corner1 != null)
        {
            obj.add("corner1", WarehouseRegion.posToJson(this.corner1));
        }

        if (this.corner2 != null)
        {
            obj.add("corner2", WarehouseRegion.posToJson(this.corner2));
        }

        return obj;
    }

    @Nullable
    public static ExclusionBox fromJson(JsonObject obj)
    {
        if (!obj.has("id") || !obj.has("name"))
        {
            return null;
        }

        String id = obj.get("id").getAsString();
        String name = obj.get("name").getAsString();
        BlockPos c1 = obj.has("corner1") && obj.get("corner1").isJsonObject()
                ? WarehouseRegion.posFromJson(obj.getAsJsonObject("corner1"))
                : null;
        BlockPos c2 = obj.has("corner2") && obj.get("corner2").isJsonObject()
                ? WarehouseRegion.posFromJson(obj.getAsJsonObject("corner2"))
                : null;

        return new ExclusionBox(id, name, c1, c2);
    }
}
