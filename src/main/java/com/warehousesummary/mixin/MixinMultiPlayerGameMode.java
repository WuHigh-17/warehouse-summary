package com.warehousesummary.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;

import com.warehousesummary.config.Configs;
import com.warehousesummary.tracker.ActiveContainerProber;
import com.warehousesummary.tracker.ContainerInteractionTracker;

@Mixin(MultiPlayerGameMode.class)
public class MixinMultiPlayerGameMode
{
    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void warehouseSummary_onUseItemOn(LocalPlayer player, InteractionHand hand,
                                              BlockHitResult blockHit, CallbackInfoReturnable<InteractionResult> cir)
    {
        if (ActiveContainerProber.getInstance().isSendingProbeInteraction())
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();

        if (Configs.Toggles.MOD_ENABLED.getBooleanValue() &&
            Configs.Toggles.PASSIVE_CONTAINER_TRACKING.getBooleanValue() &&
            mc.level != null && blockHit != null)
        {
            ContainerInteractionTracker.getInstance().recordBlockInteraction(mc.level, blockHit.getBlockPos());
        }
    }
}
