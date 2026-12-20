package com.warehousesummary.cache;

import javax.annotation.Nullable;
import com.google.gson.JsonObject;

public record CachedItemRecord(String itemId, long count, SourceType source)
{
    public enum SourceType
    {
        DIRECT,
        SHULKER_BOX,
        BUNDLE;

        public static SourceType fromName(String name)
        {
            for (SourceType type : values())
            {
                if (type.name().equalsIgnoreCase(name))
                {
                    return type;
                }
            }

            return DIRECT;
        }
    }

    public JsonObject toJson()
    {
        JsonObject obj = new JsonObject();
        obj.addProperty("item", this.itemId);
        obj.addProperty("count", this.count);
        obj.addProperty("source", this.source.name());
        return obj;
    }

    @Nullable
    public static CachedItemRecord fromJson(JsonObject obj)
    {
        if (!obj.has("item") || !obj.has("count"))
        {
            return null;
        }

        String itemId = obj.get("item").getAsString();
        long count = obj.get("count").getAsLong();

        if (itemId.isEmpty() || count <= 0)
        {
            return null;
        }

        SourceType source = obj.has("source")
                ? SourceType.fromName(obj.get("source").getAsString())
                : SourceType.DIRECT;

        return new CachedItemRecord(itemId, count, source);
    }
}
