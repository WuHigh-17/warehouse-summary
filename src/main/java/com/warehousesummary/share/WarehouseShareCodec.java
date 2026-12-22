package com.warehousesummary.share;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;

import com.warehousesummary.selection.ExclusionBox;
import com.warehousesummary.selection.WarehouseRegion;

/**
 * Compact, human-readable text codec for sharing a warehouse region and its blacklist sub-regions
 * via Minecraft chat or clipboard.
 *
 * Format:
 * [WS:1|<name>|<dimension>|<x1>,<y1>,<z1>|<x2>,<y2>,<z2>]
 * [WS:1|<name>|<dimension>|<x1>,<y1>,<z1>|<x2>,<y2>,<z2>|<blName>:<x1>,<y1>,<z1>,<x2>,<y2>,<z2>;...]
 */
public final class WarehouseShareCodec
{
    public static final int MAX_CHAT_LENGTH = 256;
    public static final String PREFIX = "[WS:1|";

    private static final int MAX_BLACKLISTS = 64;

    private WarehouseShareCodec()
    {
    }

    public static String encode(WarehouseRegion region, String dimensionLocation)
    {
        if (region == null || !region.isComplete() || region.getCorner1() == null || region.getCorner2() == null)
        {
            return "";
        }

        BlockPos c1 = region.getCorner1();
        BlockPos c2 = region.getCorner2();
        String compactDim = compactDimension(dimensionLocation);

        StringBuilder sb = new StringBuilder(128);
        sb.append(PREFIX);
        sb.append(escapeField(region.getName())).append('|');
        sb.append(escapeField(compactDim)).append('|');
        sb.append(c1.getX()).append(',').append(c1.getY()).append(',').append(c1.getZ()).append('|');
        sb.append(c2.getX()).append(',').append(c2.getY()).append(',').append(c2.getZ());

        List<ExclusionBox> completeBlacklists = new ArrayList<>();

        for (ExclusionBox box : region.getBlacklistRegions())
        {
            if (box.isComplete() && box.getCorner1() != null && box.getCorner2() != null)
            {
                completeBlacklists.add(box);
            }
        }

        if (!completeBlacklists.isEmpty())
        {
            sb.append('|');

            for (int i = 0; i < completeBlacklists.size(); ++i)
            {
                if (i > 0)
                {
                    sb.append(';');
                }

                ExclusionBox box = completeBlacklists.get(i);
                BlockPos bc1 = box.getCorner1();
                BlockPos bc2 = box.getCorner2();
                sb.append(escapeField(box.getName())).append(':');
                sb.append(bc1.getX()).append(',').append(bc1.getY()).append(',').append(bc1.getZ()).append(',');
                sb.append(bc2.getX()).append(',').append(bc2.getY()).append(',').append(bc2.getZ());
            }
        }

        sb.append(']');
        return sb.toString();
    }

    @Nullable
    public static SharedWarehousePayload extractAndDecode(@Nullable String rawText)
    {
        if (rawText == null || rawText.isEmpty())
        {
            return null;
        }

        int start = rawText.indexOf(PREFIX);

        while (start >= 0)
        {
            int end = findClosingBracket(rawText, start + PREFIX.length());

            if (end > start)
            {
                String token = rawText.substring(start, end + 1);
                SharedWarehousePayload parsed = decodeExact(token);

                if (parsed != null)
                {
                    return parsed;
                }
            }

            start = rawText.indexOf(PREFIX, start + PREFIX.length());
        }

        return null;
    }

    @Nullable
    public static SharedWarehousePayload decodeExact(@Nullable String raw)
    {
        if (raw == null)
        {
            return null;
        }

        String trimmed = raw.trim();

        if (!trimmed.startsWith(PREFIX) || !trimmed.endsWith("]"))
        {
            return null;
        }

        String body = trimmed.substring(PREFIX.length(), trimmed.length() - 1);
        List<String> parts = splitUnescaped(body, '|');

        if (parts.size() != 4 && parts.size() != 5)
        {
            return null;
        }

        String name = unescapeField(parts.get(0)).trim();
        String dim = expandDimension(unescapeField(parts.get(1)).trim());
        BlockPos c1 = parsePos3(parts.get(2));
        BlockPos c2 = parsePos3(parts.get(3));

        if (name.isEmpty() || dim.isEmpty() || c1 == null || c2 == null)
        {
            return null;
        }

        List<SharedBlacklistEntry> blacklists = new ArrayList<>();

        if (parts.size() == 5 && !parts.get(4).isEmpty())
        {
            List<String> blTokens = splitUnescaped(parts.get(4), ';');

            if (blTokens.size() > MAX_BLACKLISTS)
            {
                return null;
            }

            for (String blToken : blTokens)
            {
                if (blToken.isEmpty())
                {
                    continue;
                }

                List<String> pair = splitUnescaped(blToken, ':');

                if (pair.size() != 2)
                {
                    return null;
                }

                String blName = unescapeField(pair.get(0)).trim();
                BlockPos[] corners = parsePos6(pair.get(1));

                if (blName.isEmpty() || corners == null)
                {
                    return null;
                }

                blacklists.add(new SharedBlacklistEntry(blName, corners[0], corners[1]));
            }
        }

        return new SharedWarehousePayload(name, dim, c1, c2, Collections.unmodifiableList(blacklists));
    }

    private static int findClosingBracket(String text, int fromIndex)
    {
        boolean escaped = false;

        for (int i = fromIndex; i < text.length(); ++i)
        {
            char ch = text.charAt(i);

            if (escaped)
            {
                escaped = false;
                continue;
            }

            if (ch == '\\')
            {
                escaped = true;
            }
            else if (ch == ']')
            {
                return i;
            }
        }

        return -1;
    }

    private static List<String> splitUnescaped(String text, char delimiter)
    {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean escaped = false;

        for (int i = 0; i < text.length(); ++i)
        {
            char ch = text.charAt(i);

            if (escaped)
            {
                current.append('\\').append(ch);
                escaped = false;
                continue;
            }

            if (ch == '\\')
            {
                escaped = true;
            }
            else if (ch == delimiter)
            {
                result.add(current.toString());
                current.setLength(0);
            }
            else
            {
                current.append(ch);
            }
        }

        if (escaped)
        {
            current.append('\\');
        }

        result.add(current.toString());
        return result;
    }

    private static String escapeField(String input)
    {
        StringBuilder sb = new StringBuilder(input.length());

        for (int i = 0; i < input.length(); ++i)
        {
            char ch = input.charAt(i);

            switch (ch)
            {
                case '\\': sb.append("\\\\"); break;
                case '|':  sb.append("\\p");  break;
                case ':':  sb.append("\\c");  break;
                case ';':  sb.append("\\s");  break;
                case ']':  sb.append("\\r");  break;
                default:   sb.append(ch);     break;
            }
        }

        return sb.toString();
    }

    private static String unescapeField(String input)
    {
        StringBuilder sb = new StringBuilder(input.length());

        for (int i = 0; i < input.length(); ++i)
        {
            char ch = input.charAt(i);

            if (ch == '\\' && i + 1 < input.length())
            {
                char next = input.charAt(++i);

                switch (next)
                {
                    case '\\': sb.append('\\'); break;
                    case 'p':  sb.append('|');  break;
                    case 'c':  sb.append(':');  break;
                    case 's':  sb.append(';');  break;
                    case 'r':  sb.append(']');  break;
                    default:   sb.append(next); break;
                }
            }
            else
            {
                sb.append(ch);
            }
        }

        return sb.toString();
    }

    @Nullable
    private static BlockPos parsePos3(String csv)
    {
        String[] nums = csv.split(",");

        if (nums.length != 3)
        {
            return null;
        }

        try
        {
            int x = Integer.parseInt(nums[0].trim());
            int y = Integer.parseInt(nums[1].trim());
            int z = Integer.parseInt(nums[2].trim());
            return new BlockPos(x, y, z);
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    @Nullable
    private static BlockPos[] parsePos6(String csv)
    {
        String[] nums = csv.split(",");

        if (nums.length != 6)
        {
            return null;
        }

        try
        {
            BlockPos c1 = new BlockPos(
                    Integer.parseInt(nums[0].trim()),
                    Integer.parseInt(nums[1].trim()),
                    Integer.parseInt(nums[2].trim())
            );
            BlockPos c2 = new BlockPos(
                    Integer.parseInt(nums[3].trim()),
                    Integer.parseInt(nums[4].trim()),
                    Integer.parseInt(nums[5].trim())
            );
            return new BlockPos[] { c1, c2 };
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    public static String compactDimension(String dimensionLocation)
    {
        if (dimensionLocation != null && dimensionLocation.startsWith("minecraft:"))
        {
            return dimensionLocation.substring("minecraft:".length());
        }

        return dimensionLocation != null ? dimensionLocation : "overworld";
    }

    public static String expandDimension(String dim)
    {
        if (dim == null || dim.isEmpty())
        {
            return "minecraft:overworld";
        }

        return dim.contains(":") ? dim : ("minecraft:" + dim);
    }

    public record SharedBlacklistEntry(String name, BlockPos corner1, BlockPos corner2)
    {
        public int getSizeX()
        {
            return Math.abs(this.corner1.getX() - this.corner2.getX()) + 1;
        }

        public int getSizeY()
        {
            return Math.abs(this.corner1.getY() - this.corner2.getY()) + 1;
        }

        public int getSizeZ()
        {
            return Math.abs(this.corner1.getZ() - this.corner2.getZ()) + 1;
        }
    }

    public record SharedWarehousePayload(
            String name,
            String dimensionLocation,
            BlockPos corner1,
            BlockPos corner2,
            List<SharedBlacklistEntry> blacklists)
    {
        public int getSizeX()
        {
            return Math.abs(this.corner1.getX() - this.corner2.getX()) + 1;
        }

        public int getSizeY()
        {
            return Math.abs(this.corner1.getY() - this.corner2.getY()) + 1;
        }

        public int getSizeZ()
        {
            return Math.abs(this.corner1.getZ() - this.corner2.getZ()) + 1;
        }
    }
}
