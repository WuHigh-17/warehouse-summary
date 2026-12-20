package com.warehousesummary.config;

import java.util.List;
import com.google.common.collect.ImmutableList;

import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.hotkeys.KeybindSettings;

import com.warehousesummary.Reference;

public class Hotkeys
{
    private static final String HOTKEYS_KEY = Reference.MOD_ID + ".config.hotkeys";

    public static final ConfigHotkey OPEN_GUI_WAREHOUSE_SUMMARY = new ConfigHotkey("openGuiWarehouseSummary", "H", KeybindSettings.RELEASE_EXCLUSIVE).apply(HOTKEYS_KEY);
    public static final ConfigHotkey OPEN_GUI_SETTINGS          = new ConfigHotkey("openGuiSettings", "H,C").apply(HOTKEYS_KEY);
    public static final ConfigHotkey OPEN_GUI_BLACKLIST_REGIONS = new ConfigHotkey("openGuiBlacklistRegions", "").apply(HOTKEYS_KEY);
    public static final ConfigHotkey SELECTION_NUDGE_MODIFIER   = new ConfigHotkey("selectionNudgeModifier", "LEFT_ALT", KeybindSettings.MODIFIER_INGAME).apply(HOTKEYS_KEY);
    public static final ConfigHotkey SET_CORNER_1               = new ConfigHotkey("setCorner1", "").apply(HOTKEYS_KEY);
    public static final ConfigHotkey SET_CORNER_2               = new ConfigHotkey("setCorner2", "").apply(HOTKEYS_KEY);
    public static final ConfigHotkey CREATE_WAREHOUSE_HERE      = new ConfigHotkey("createWarehouseHere", "").apply(HOTKEYS_KEY);
    public static final ConfigHotkey CLEAR_CONTAINER_HIGHLIGHTS = new ConfigHotkey("clearContainerHighlights", "").apply(HOTKEYS_KEY);

    public static final List<ConfigHotkey> HOTKEY_LIST = ImmutableList.of(
            OPEN_GUI_WAREHOUSE_SUMMARY,
            OPEN_GUI_SETTINGS,
            OPEN_GUI_BLACKLIST_REGIONS,
            SELECTION_NUDGE_MODIFIER,
            SET_CORNER_1,
            SET_CORNER_2,
            CREATE_WAREHOUSE_HERE,
            CLEAR_CONTAINER_HIGHLIGHTS
    );
}
