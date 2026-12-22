package com.warehousesummary.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import com.google.common.collect.ImmutableList;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import fi.dy.masa.malilib.config.ConfigUtils;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.IConfigHandler;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigBooleanHotkeyed;
import fi.dy.masa.malilib.config.options.ConfigColor;
import fi.dy.masa.malilib.config.options.ConfigFloat;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import fi.dy.masa.malilib.config.options.ConfigString;
import fi.dy.masa.malilib.config.options.ConfigStringList;
import fi.dy.masa.malilib.hotkeys.IHotkey;
import fi.dy.masa.malilib.util.FileUtils;
import fi.dy.masa.malilib.util.data.json.JsonUtils;

import com.warehousesummary.Reference;
import com.warehousesummary.WarehouseSummary;

public class Configs implements IConfigHandler
{
    private static final String CONFIG_FILE_NAME = Reference.MOD_ID + ".json";

    private static final String GENERIC_KEY = Reference.MOD_ID + ".config.generic";
    private static final String TOGGLES_KEY = Reference.MOD_ID + ".config.toggles";
    private static final String VISUALS_KEY = Reference.MOD_ID + ".config.visuals";
    private static final String COLORS_KEY  = Reference.MOD_ID + ".config.colors";

    public static class Generic
    {
        public static final ConfigString     TOOL_ITEM                     = new ConfigString("toolItem", "minecraft:feather").apply(GENERIC_KEY);
        public static final ConfigBoolean    SCAN_SHULKER_BOXES            = new ConfigBoolean("scanShulkerBoxes", true).apply(GENERIC_KEY);
        public static final ConfigBoolean    SCAN_BUNDLES                  = new ConfigBoolean("scanBundles", true).apply(GENERIC_KEY);
        public static final ConfigBoolean    AUTO_CLEAN_INVALID_CACHE      = new ConfigBoolean("autoCleanInvalidCache", true).apply(GENERIC_KEY);
        public static final ConfigStringList IGNORED_CONTAINER_BLOCKS      = new ConfigStringList("ignoredContainerBlocks", ImmutableList.of()).apply(GENERIC_KEY);
        public static final ConfigBoolean    PROBE_SKIP_TRAPPED_CHESTS     = new ConfigBoolean("probeSkipTrappedChests", true).apply(GENERIC_KEY);
        public static final ConfigBoolean    PROBE_REQUIRE_LINE_OF_SIGHT   = new ConfigBoolean("probeRequireLineOfSight", false).apply(GENERIC_KEY);
        public static final ConfigInteger    PROBE_INTERVAL_TICKS          = new ConfigInteger("probeIntervalTicks", 4, 1, 40).apply(GENERIC_KEY);
        public static final ConfigInteger    PROBE_REFRESH_MINUTES         = new ConfigInteger("probeRefreshMinutes", 0, 0, 1440).apply(GENERIC_KEY);
        public static final ConfigBoolean    SINGLEPLAYER_DIRECT_PROBE     = new ConfigBoolean("singleplayerDirectProbe", true).apply(GENERIC_KEY);
        public static final ConfigInteger    SINGLEPLAYER_PROBE_INTERVAL_SECONDS = new ConfigInteger("singleplayerProbeIntervalSeconds", 5, 1, 300).apply(GENERIC_KEY);
        public static final ConfigInteger    HIGHLIGHT_DURATION_SECONDS    = new ConfigInteger("highlightDurationSeconds", 15, 3, 120).apply(GENERIC_KEY);
        public static final ConfigInteger    MAX_SELECTION_AXIS_SIZE       = new ConfigInteger("maxSelectionAxisSize", 128, 16, 512).apply(GENERIC_KEY);
        public static final ConfigBoolean    DEBUG_LOGGING                 = new ConfigBoolean("debugLogging", false).apply(GENERIC_KEY);

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                TOOL_ITEM,
                SCAN_SHULKER_BOXES,
                SCAN_BUNDLES,
                AUTO_CLEAN_INVALID_CACHE,
                IGNORED_CONTAINER_BLOCKS,
                PROBE_SKIP_TRAPPED_CHESTS,
                PROBE_REQUIRE_LINE_OF_SIGHT,
                PROBE_INTERVAL_TICKS,
                PROBE_REFRESH_MINUTES,
                SINGLEPLAYER_DIRECT_PROBE,
                SINGLEPLAYER_PROBE_INTERVAL_SECONDS,
                HIGHLIGHT_DURATION_SECONDS,
                MAX_SELECTION_AXIS_SIZE,
                DEBUG_LOGGING
        );
    }

    public static class Toggles
    {
        public static final ConfigBooleanHotkeyed MOD_ENABLED                   = new ConfigBooleanHotkeyed("modEnabled", true, "").apply(TOGGLES_KEY);
        public static final ConfigBooleanHotkeyed TOOL_SELECTION_ENABLED        = new ConfigBooleanHotkeyed("toolSelectionEnabled", true, "").apply(TOGGLES_KEY);
        public static final ConfigBooleanHotkeyed PASSIVE_CONTAINER_TRACKING    = new ConfigBooleanHotkeyed("passiveContainerTracking", true, "").apply(TOGGLES_KEY);
        public static final ConfigBooleanHotkeyed AUTO_PROBE_NEARBY_CONTAINERS  = new ConfigBooleanHotkeyed("autoProbeNearbyContainers", false, "").apply(TOGGLES_KEY);
        public static final ConfigBooleanHotkeyed RENDER_WAREHOUSE_BOX          = new ConfigBooleanHotkeyed("renderWarehouseBox", true, "").apply(TOGGLES_KEY);
        public static final ConfigBooleanHotkeyed RENDER_BLACKLIST_BOXES        = new ConfigBooleanHotkeyed("renderBlacklistBoxes", true, "").apply(TOGGLES_KEY);
        public static final ConfigBooleanHotkeyed RENDER_UNSCANNED_CONTAINERS   = new ConfigBooleanHotkeyed("renderUnscannedContainers", false, "").apply(TOGGLES_KEY);
        public static final ConfigBooleanHotkeyed RENDER_TARGET_HIGHLIGHTS      = new ConfigBooleanHotkeyed("renderTargetHighlights", true, "").apply(TOGGLES_KEY);

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                MOD_ENABLED,
                TOOL_SELECTION_ENABLED,
                PASSIVE_CONTAINER_TRACKING,
                AUTO_PROBE_NEARBY_CONTAINERS,
                RENDER_WAREHOUSE_BOX,
                RENDER_BLACKLIST_BOXES,
                RENDER_UNSCANNED_CONTAINERS,
                RENDER_TARGET_HIGHLIGHTS
        );

        public static final List<IHotkey> HOTKEY_LIST = ImmutableList.of(
                MOD_ENABLED,
                TOOL_SELECTION_ENABLED,
                PASSIVE_CONTAINER_TRACKING,
                AUTO_PROBE_NEARBY_CONTAINERS,
                RENDER_WAREHOUSE_BOX,
                RENDER_BLACKLIST_BOXES,
                RENDER_UNSCANNED_CONTAINERS,
                RENDER_TARGET_HIGHLIGHTS
        );
    }

    public static class Visuals
    {
        public static final ConfigBoolean RENDER_SELECTION_BOX_SIDES        = new ConfigBoolean("renderSelectionBoxSides", true).apply(VISUALS_KEY);
        public static final ConfigFloat   SELECTION_BOX_LINE_WIDTH          = new ConfigFloat("selectionBoxLineWidth", 1.5f, 0.5f, 5.0f).apply(VISUALS_KEY);
        public static final ConfigFloat   CONTAINER_HIGHLIGHT_LINE_WIDTH    = new ConfigFloat("containerHighlightLineWidth", 2.0f, 0.5f, 5.0f).apply(VISUALS_KEY);
        public static final ConfigBoolean RENDER_HIGHLIGHT_THROUGH_BLOCKS   = new ConfigBoolean("renderHighlightThroughBlocks", true).apply(VISUALS_KEY);
        public static final ConfigBoolean SUPPRESS_PROBE_CONTAINER_ANIMATION = new ConfigBoolean("suppressProbeContainerAnimation", true).apply(VISUALS_KEY);

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                RENDER_SELECTION_BOX_SIDES,
                SELECTION_BOX_LINE_WIDTH,
                CONTAINER_HIGHLIGHT_LINE_WIDTH,
                RENDER_HIGHLIGHT_THROUGH_BLOCKS,
                SUPPRESS_PROBE_CONTAINER_ANIMATION
        );
    }

    public static class Colors
    {
        public static final ConfigColor WAREHOUSE_BOX_SIDE_COLOR    = new ConfigColor("warehouseBoxSideColor", "#3020C0FF").apply(COLORS_KEY);
        public static final ConfigColor CORNER_1_COLOR              = new ConfigColor("corner1Color", "#FFFF2020").apply(COLORS_KEY);
        public static final ConfigColor CORNER_2_COLOR              = new ConfigColor("corner2Color", "#FF2020FF").apply(COLORS_KEY);
        public static final ConfigColor SELECTED_CORNER_COLOR       = new ConfigColor("selectedCornerColor", "#FF00FFFF").apply(COLORS_KEY);
        public static final ConfigColor BLACKLIST_BOX_SIDE_COLOR    = new ConfigColor("blacklistBoxSideColor", "#38FF2040").apply(COLORS_KEY);
        public static final ConfigColor BLACKLIST_BOX_OUTLINE_COLOR = new ConfigColor("blacklistBoxOutlineColor", "#FFFF3050").apply(COLORS_KEY);
        public static final ConfigColor UNSCANNED_CONTAINER_COLOR   = new ConfigColor("unscannedContainerColor", "#C0FFB000").apply(COLORS_KEY);
        public static final ConfigColor TARGET_CONTAINER_COLOR      = new ConfigColor("targetContainerColor", "#E030FF50").apply(COLORS_KEY);

        public static final ImmutableList<IConfigBase> OPTIONS = ImmutableList.of(
                WAREHOUSE_BOX_SIDE_COLOR,
                CORNER_1_COLOR,
                CORNER_2_COLOR,
                SELECTED_CORNER_COLOR,
                BLACKLIST_BOX_SIDE_COLOR,
                BLACKLIST_BOX_OUTLINE_COLOR,
                UNSCANNED_CONTAINER_COLOR,
                TARGET_CONTAINER_COLOR
        );
    }

    public static void loadFromFile()
    {
        Path configFile = FileUtils.getConfigDirectory().resolve(CONFIG_FILE_NAME);

        if (Files.exists(configFile) && Files.isReadable(configFile))
        {
            JsonElement element = JsonUtils.parseJsonFile(configFile);

            if (element != null && element.isJsonObject())
            {
                JsonObject root = element.getAsJsonObject();

                ConfigUtils.readConfigBase(root, "Generic", Generic.OPTIONS);
                ConfigUtils.readConfigBase(root, "Toggles", Toggles.OPTIONS);
                ConfigUtils.readConfigBase(root, "Visuals", Visuals.OPTIONS);
                ConfigUtils.readConfigBase(root, "Colors", Colors.OPTIONS);
                ConfigUtils.readConfigBase(root, "Hotkeys", Hotkeys.HOTKEY_LIST);
            }
        }
    }

    public static void saveToFile()
    {
        Path dir = FileUtils.getConfigDirectory();

        if (!Files.exists(dir))
        {
            FileUtils.createDirectoriesIfMissing(dir);
        }

        if (Files.isDirectory(dir))
        {
            JsonObject root = new JsonObject();

            ConfigUtils.writeConfigBase(root, "Generic", Generic.OPTIONS);
            ConfigUtils.writeConfigBase(root, "Toggles", Toggles.OPTIONS);
            ConfigUtils.writeConfigBase(root, "Visuals", Visuals.OPTIONS);
            ConfigUtils.writeConfigBase(root, "Colors", Colors.OPTIONS);
            ConfigUtils.writeConfigBase(root, "Hotkeys", Hotkeys.HOTKEY_LIST);

            JsonUtils.writeJsonToFile(root, dir.resolve(CONFIG_FILE_NAME));
        }
        else
        {
            WarehouseSummary.LOGGER.error("saveToFile(): Config folder '{}' does not exist!", dir.toAbsolutePath());
        }
    }

    @Override
    public void load()
    {
        loadFromFile();
    }

    @Override
    public void save()
    {
        saveToFile();
    }
}
