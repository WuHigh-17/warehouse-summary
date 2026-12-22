package com.warehousesummary.selection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.core.BlockPos;

public class WarehouseRegion
{
    private final String id;
    private String name;
    @Nullable private BlockPos corner1;
    @Nullable private BlockPos corner2;
    private SelectedCorner selectedCorner = SelectedCorner.NONE;
    private final List<ExclusionBox> blacklistRegions = new ArrayList<>();

    public WarehouseRegion(String name)
    {
        this(UUID.randomUUID().toString(), name, null, null);
    }

    public WarehouseRegion(String id, String name, @Nullable BlockPos corner1, @Nullable BlockPos corner2)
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

    public List<ExclusionBox> getBlacklistRegions()
    {
        return Collections.unmodifiableList(this.blacklistRegions);
    }

    public void addBlacklistRegion(ExclusionBox box)
    {
        if (box != null)
        {
            this.blacklistRegions.add(box);
        }
    }

    public boolean removeBlacklistRegion(String blacklistId)
    {
        return this.blacklistRegions.removeIf(b -> b.getId().equals(blacklistId));
    }

    public void clearBlacklistRegions()
    {
        this.blacklistRegions.clear();
    }

    @Nullable
    public ExclusionBox getBlacklistRegionById(@Nullable String blacklistId)
    {
        if (blacklistId == null)
        {
            return null;
        }

        for (ExclusionBox box : this.blacklistRegions)
        {
            if (box.getId().equals(blacklistId))
            {
                return box;
            }
        }

        return null;
    }

    public boolean isPosBlacklisted(@Nullable BlockPos pos)
    {
        if (pos == null || this.blacklistRegions.isEmpty())
        {
            return false;
        }

        for (ExclusionBox box : this.blacklistRegions)
        {
            if (box.contains(pos))
            {
                return true;
            }
        }

        return false;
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
            obj.add("corner1", posToJson(this.corner1));
        }

        if (this.corner2 != null)
        {
            obj.add("corner2", posToJson(this.corner2));
        }

        if (!this.blacklistRegions.isEmpty())
        {
            JsonArray arr = new JsonArray();

            for (ExclusionBox box : this.blacklistRegions)
            {
                arr.add(box.toJson());
            }

            obj.add("blacklistRegions", arr);
        }

        return obj;
    }

    @Nullable
    public static WarehouseRegion fromJson(JsonObject obj)
    {
        if (!obj.has("id") || !obj.has("name"))
        {
            return null;
        }

        String id = obj.get("id").getAsString();
        String name = obj.get("name").getAsString();
        BlockPos c1 = obj.has("corner1") && obj.get("corner1").isJsonObject()
                ? posFromJson(obj.getAsJsonObject("corner1"))
                : null;
        BlockPos c2 = obj.has("corner2") && obj.get("corner2").isJsonObject()
                ? posFromJson(obj.getAsJsonObject("corner2"))
                : null;

        WarehouseRegion region = new WarehouseRegion(id, name, c1, c2);

        if (obj.has("blacklistRegions") && obj.get("blacklistRegions").isJsonArray())
        {
            for (JsonElement el : obj.getAsJsonArray("blacklistRegions"))
            {
                if (el.isJsonObject())
                {
                    ExclusionBox box = ExclusionBox.fromJson(el.getAsJsonObject());

                    if (box != null)
                    {
                        region.addBlacklistRegion(box);
                    }
                }
            }
        }

        return region;
    }

    public static JsonObject posToJson(BlockPos pos)
    {
        JsonObject obj = new JsonObject();
        obj.addProperty("x", pos.getX());
        obj.addProperty("y", pos.getY());
        obj.addProperty("z", pos.getZ());
        return obj;
    }

    @Nullable
    public static BlockPos posFromJson(JsonObject obj)
    {
        if (obj.has("x") && obj.has("y") && obj.has("z"))
        {
            return new BlockPos(
                    obj.get("x").getAsInt(),
                    obj.get("y").getAsInt(),
                    obj.get("z").getAsInt()
            );
        }

        return null;
    }
}
