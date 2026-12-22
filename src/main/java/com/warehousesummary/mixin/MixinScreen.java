package com.warehousesummary.mixin;

import javax.annotation.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;

import com.warehousesummary.share.WarehouseShareManager;

@Mixin(Screen.class)
public class MixinScreen
{
    @Inject(method = "defaultHandleGameClickEvent", at = @At("HEAD"), cancellable = true)
    private static void warehouseSummary_onDefaultHandleGameClickEvent(ClickEvent event,
                                                                       Minecraft mc,
                                                                       @Nullable Screen screen,
                                                                       CallbackInfo ci)
    {
        if (event instanceof ClickEvent.RunCommand runCommand)
        {
            if (WarehouseShareManager.handleClickCommand(runCommand.command(), mc, screen))
            {
                ci.cancel();
            }
        }
    }
}
