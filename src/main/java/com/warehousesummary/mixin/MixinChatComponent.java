package com.warehousesummary.mixin;

import javax.annotation.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;

import com.warehousesummary.share.WarehouseShareManager;

@Mixin(ChatComponent.class)
public abstract class MixinChatComponent
{
    @Shadow
    public abstract void addClientSystemMessage(Component message);

    @Inject(method = "addPlayerMessage", at = @At("TAIL"))
    private void warehouseSummary_onAddPlayerMessage(Component message,
                                                     @Nullable MessageSignature signature,
                                                     @Nullable GuiMessageTag tag,
                                                     CallbackInfo ci)
    {
        Component prompt = WarehouseShareManager.tryCreateImportPrompt(message);

        if (prompt != null)
        {
            this.addClientSystemMessage(prompt);
        }
    }

    @Inject(method = "addServerSystemMessage", at = @At("TAIL"))
    private void warehouseSummary_onAddServerSystemMessage(Component message, CallbackInfo ci)
    {
        Component prompt = WarehouseShareManager.tryCreateImportPrompt(message);

        if (prompt != null)
        {
            this.addClientSystemMessage(prompt);
        }
    }
}
