package com.warehousesummary.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;

import com.warehousesummary.tracker.ActiveContainerProber;

@Mixin(ClientPacketListener.class)
public class MixinClientPacketListener
{
    @Inject(method = "handleOpenScreen", at = @At("HEAD"), cancellable = true)
    private void warehouseSummary_onHandleOpenScreen(ClientboundOpenScreenPacket packet, CallbackInfo ci)
    {
        // Only intercept once PacketUtils.ensureRunningOnSameThread has moved execution onto the main client thread
        if (!Minecraft.getInstance().isSameThread())
        {
            return;
        }

        if (ActiveContainerProber.getInstance().onOpenScreenPacket(packet))
        {
            ci.cancel();
        }
    }

    @Inject(method = "handleContainerContent", at = @At("HEAD"), cancellable = true)
    private void warehouseSummary_onHandleContainerContent(ClientboundContainerSetContentPacket packet, CallbackInfo ci)
    {
        Minecraft mc = Minecraft.getInstance();

        if (!mc.isSameThread())
        {
            return;
        }

        if (ActiveContainerProber.getInstance().onContainerContentPacket(mc, packet))
        {
            ci.cancel();
        }
    }
}
