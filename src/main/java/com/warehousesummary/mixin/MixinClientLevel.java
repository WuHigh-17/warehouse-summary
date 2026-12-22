package com.warehousesummary.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import com.warehousesummary.tracker.ActiveContainerProber;

@Mixin(ClientLevel.class)
public class MixinClientLevel
{
    @Inject(method = "setServerVerifiedBlockState", at = @At("HEAD"), cancellable = true)
    private void warehouseSummary_onSetServerVerifiedBlockState(BlockPos pos, BlockState state, int flags, CallbackInfo ci)
    {
        ClientLevel self = (ClientLevel) (Object) this;

        if (ActiveContainerProber.getInstance().shouldSuppressBlockStateUpdate(self, pos, state))
        {
            ci.cancel();
        }
    }
}
