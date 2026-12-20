package com.warehousesummary.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import com.warehousesummary.config.Configs;
import com.warehousesummary.tracker.ContainerInteractionTracker;

@Mixin(AbstractContainerScreen.class)
public class MixinAbstractContainerScreen
{
    @Inject(method = "removed", at = @At("HEAD"))
    private void warehouseSummary_onScreenRemoved(CallbackInfo ci)
    {
        if (Configs.Toggles.MOD_ENABLED.getBooleanValue() &&
            Configs.Toggles.PASSIVE_CONTAINER_TRACKING.getBooleanValue())
        {
            ContainerInteractionTracker.getInstance().onContainerScreenClosing(
                    Minecraft.getInstance(), (AbstractContainerScreen<?>) (Object) this);
        }
    }
}
