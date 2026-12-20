package com.warehousesummary.gui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.button.ButtonBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.button.IButtonActionListener;
import fi.dy.masa.malilib.gui.interfaces.IConfigGuiAllTab;
import fi.dy.masa.malilib.util.StringUtils;

import com.warehousesummary.Reference;
import com.warehousesummary.config.Configs;
import com.warehousesummary.config.Hotkeys;

public class GuiConfigs extends GuiConfigsBase implements IConfigGuiAllTab
{
    private static ConfigGuiTab currentTab = ConfigGuiTab.TOGGLES;

    public GuiConfigs()
    {
        super(10, 50, Reference.MOD_ID, null, "warehouse_summary.gui.title.configs", Reference.MOD_VERSION);
    }

    public static ConfigGuiTab getCurrentTab()
    {
        return currentTab;
    }

    public static void setCurrentTab(ConfigGuiTab tab)
    {
        currentTab = tab;
    }

    @Override
    public void initGui()
    {
        super.initGui();
        this.clearOptions();

        int x = 10;
        int y = 26;

        for (ConfigGuiTab tab : ConfigGuiTab.values())
        {
            if (!this.useAllTab() && tab == ConfigGuiTab.ALL)
            {
                continue;
            }

            x += this.createButton(x, y, -1, tab);
        }
    }

    private int createButton(int x, int y, int width, ConfigGuiTab tab)
    {
        ButtonGeneric button = new ButtonGeneric(x, y, width, 20, tab.getDisplayName());
        button.setEnabled(currentTab != tab || tab == ConfigGuiTab.SUMMARY_LIST);
        this.addButton(button, new ButtonListener(tab, this));
        return button.getWidth() + 2;
    }

    @Override
    protected int getConfigWidth()
    {
        if (currentTab == ConfigGuiTab.COLORS)
        {
            return 100;
        }
        else if (currentTab == ConfigGuiTab.GENERIC || currentTab == ConfigGuiTab.VISUALS)
        {
            return 180;
        }

        return super.getConfigWidth();
    }

    @Override
    protected boolean useKeybindSearch()
    {
        return currentTab == ConfigGuiTab.ALL ||
               currentTab == ConfigGuiTab.TOGGLES ||
               currentTab == ConfigGuiTab.HOTKEYS;
    }

    @Override
    public List<ConfigOptionWrapper> getConfigs()
    {
        List<? extends IConfigBase> configs;

        if (currentTab == ConfigGuiTab.ALL && this.useAllTab())
        {
            return this.getAllConfigs();
        }
        else if (currentTab == ConfigGuiTab.GENERIC)
        {
            configs = Configs.Generic.OPTIONS;
        }
        else if (currentTab == ConfigGuiTab.TOGGLES)
        {
            configs = Configs.Toggles.OPTIONS;
        }
        else if (currentTab == ConfigGuiTab.VISUALS)
        {
            configs = Configs.Visuals.OPTIONS;
        }
        else if (currentTab == ConfigGuiTab.COLORS)
        {
            configs = Configs.Colors.OPTIONS;
        }
        else if (currentTab == ConfigGuiTab.HOTKEYS)
        {
            configs = Hotkeys.HOTKEY_LIST;
        }
        else
        {
            configs = Collections.emptyList();
        }

        return ConfigOptionWrapper.createFor(configs);
    }

    @Override
    public boolean useAllTab()
    {
        return true;
    }

    @Override
    public List<ConfigOptionWrapper> getAllConfigs()
    {
        List<ConfigOptionWrapper> configs = new ArrayList<>();

        configs.addAll(ConfigOptionWrapper.createFor(Configs.Generic.OPTIONS));
        configs.addAll(ConfigOptionWrapper.createFor(Configs.Toggles.OPTIONS));
        configs.addAll(ConfigOptionWrapper.createFor(Configs.Visuals.OPTIONS));
        configs.addAll(ConfigOptionWrapper.createFor(Configs.Colors.OPTIONS));
        configs.addAll(ConfigOptionWrapper.createFor(Hotkeys.HOTKEY_LIST));

        return configs;
    }

    private record ButtonListener(ConfigGuiTab tab, GuiConfigs parent) implements IButtonActionListener
    {
        @Override
        public void actionPerformedWithButton(ButtonBase button, int mouseButton)
        {
            if (this.tab == ConfigGuiTab.SUMMARY_LIST)
            {
                GuiWarehouseSummary gui = new GuiWarehouseSummary();
                gui.setParent(this.parent);
                GuiBase.openGui(gui);
                return;
            }

            currentTab = this.tab;
            this.parent.reCreateListWidget();
            Objects.requireNonNull(this.parent.getListWidget()).resetScrollbarPosition();
            this.parent.initGui();
        }
    }

    public enum ConfigGuiTab
    {
        ALL             (IConfigGuiAllTab.getTranslationKey()),
        GENERIC         ("warehouse_summary.gui.button.config_gui.generic"),
        TOGGLES         ("warehouse_summary.gui.button.config_gui.toggles"),
        VISUALS         ("warehouse_summary.gui.button.config_gui.visuals"),
        COLORS          ("warehouse_summary.gui.button.config_gui.colors"),
        HOTKEYS         ("warehouse_summary.gui.button.config_gui.hotkeys"),
        SUMMARY_LIST    ("warehouse_summary.gui.button.config_gui.summary_list");

        private final String translationKey;

        ConfigGuiTab(String translationKey)
        {
            this.translationKey = translationKey;
        }

        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }
    }
}
