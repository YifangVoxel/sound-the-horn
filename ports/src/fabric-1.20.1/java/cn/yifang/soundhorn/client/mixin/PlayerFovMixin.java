package cn.yifang.soundhorn.client.mixin;

import cn.yifang.soundhorn.client.HornClient;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
abstract class PlayerFovMixin {
    @Inject(method = "getFieldOfViewModifier", at = @At("RETURN"), cancellable = true)
    private void soundhorn$fov(CallbackInfoReturnable<Float> result) {
        if ((Object) this instanceof LocalPlayer player) {
            result.setReturnValue(HornClient.chargeFov(player, result.getReturnValueF()));
        }
    }
}
