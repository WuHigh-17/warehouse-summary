package com.warehousesummary.cache;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.annotation.Nullable;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.core.BlockPos;

import com.warehousesummary.selection.WarehouseRegion;

public class ContainerSnapshot
{
    private final BlockPos pos;
    private final String blockId;
    private final long updatedAtMillis;
    private final List<CachedItemRecord> items;

    public ContainerSnapshot(BlockPos pos, String blockId, long updatedAtMillis, List<CachedItemRecord> items)
    {
        this.pos = pos.immutable();
        this.blockId = blockId;
        this.updatedAtMillis = updatedAtMillis;
        this.items = Collections.unmodifiableList(new ArrayList<>(items));
    }

    public BlockPos getPos()
    {
        return this.pos;
    }

    public String getBlockId()
    {
        return this.blockId;
    }

    public long getUpdatedAtMillis()
    {
        return this.updatedAtMillis;
    }

    public List<CachedItemRecord> getItems()
    {
        return this.items;
    }

    public JsonObject toJson()
    {
        JsonObject obj = new JsonObject();
        obj.add("pos", WarehouseRegion.posToJson(this.pos));
        obj.addProperty("block", this.blockId);
        obj.addProperty("updatedAt", this.updatedAtMillis);

        JsonArray arr = new JsonArray();

        for (CachedItemRecord record : this.items)
        {
            arr.add(record.toJson());
        }

        obj.add("items", arr);
        return obj;
    }

    @Nullable
    public static ContainerSnapshot fromJson(JsonObject obj)
    {
        if (!obj.has("pos") || !obj.get("pos").isJsonObject())
        {
            return null;
        }

        BlockPos pos = WarehouseRegion.posFromJson(obj.getAsJsonObject("pos"));

        if (pos == null)
        {
            return null;
        }

        String blockId = obj.has("block") ? obj.get("block").getAsString() : "minecraft:chest";
        long updatedAt = obj.has("updatedAt") ? obj.get("updatedAt").getAsLong() : 0L;
        List<CachedItemRecord> records = new ArrayList<>();

        if (obj.has("items") && obj.get("items").isJsonArray())
        {
            for (JsonElement el : obj.getAsJsonArray("items"))
            {
                if (el.isJsonObject())
                {
                    CachedItemRecord rec = CachedItemRecord.fromJson(el.getAsJsonObject());

                    if (rec != null)
                    {
                        records.add(rec);
                    }
                }
            }
        }

        return new ContainerSnapshot(pos, blockId, updatedAt, records);
    }
}
