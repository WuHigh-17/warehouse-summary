package com.warehousesummary.gui;

import javax.annotation.Nullable;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import fi.dy.masa.malilib.gui.GuiTextInput;
import fi.dy.masa.malilib.interfaces.IStringConsumer;
import fi.dy.masa.malilib.interfaces.IStringConsumerFeedback;

/**
 * GuiTextInput subclass that properly activates Minecraft 26.3's SDL3 TextInputManager (IME)
 * after the dialog screen is mounted, preventing the system IME from being locked on open.
 */
public class GuiWarehouseTextInput extends GuiTextInput
{
    public GuiWarehouseTextInput(int maxTextLength, String titleKey, String defaultText,
                                 @Nullable Screen parent, IStringConsumer consumer)
    {
        super(maxTextLength, titleKey, defaultText, parent, consumer);
    }

    public GuiWarehouseTextInput(int maxTextLength, String titleKey, String defaultText,
                                 @Nullable Screen parent, IStringConsumerFeedback consumer)
    {
        super(maxTextLength, titleKey, defaultText, parent, consumer);
    }

    @Override
    public void initGui()
    {
        super.initGui();
        this.textField.setFocused(true);
        this.syncTextInputState();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubleClick)
    {
        boolean handled = super.mouseClicked(click, doubleClick);
        this.syncTextInputState();
        return handled;
    }

    @Override
    public boolean keyPressed(KeyEvent input)
    {
        boolean handled = super.keyPressed(input);
        this.syncTextInputState();
        return handled;
    }

    @Override
    public void removed()
    {
        this.mc.textInputManager().stopTextInput(this);
        super.removed();
    }

    private void syncTextInputState()
    {
        if (this.mc.gui.screen() == this)
        {
            if (this.textField.isFocused())
            {
                this.textField.setFocused(true);
                this.mc.textInputManager().startTextInput(this);
            }
            else
            {
                this.mc.textInputManager().stopTextInput(this);
            }
        }
    }
}
