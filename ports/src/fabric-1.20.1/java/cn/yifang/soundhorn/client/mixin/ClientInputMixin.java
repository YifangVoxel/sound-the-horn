package cn.yifang.soundhorn.client.mixin;

import cn.yifang.soundhorn.client.HornClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class ClientInputMixin {
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void soundhorn$use(CallbackInfo ci) {
        if (HornClient.onUse((Minecraft) (Object) this)) ci.cancel();
    }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void soundhorn$attack(CallbackInfoReturnable<Boolean> result) {
        if (HornClient.onAttack((Minecraft) (Object) this)) result.setReturnValue(false);
    }

    @Inject(method = "setScreen", at = @At("HEAD"))
    private void soundhorn$screen(Screen screen, CallbackInfo ci) {
        if (screen != null) HornClient.opening();
    }
}
