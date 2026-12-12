package cn.yifang.soundhorn.client.mixin;

import cn.yifang.soundhorn.client.HornClient;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
abstract class PlayerMovementMixin {
    @Inject(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/ClientInput;tick()V", shift = At.Shift.AFTER))
    private void soundhorn$movement(CallbackInfo ci) {
        var player = (LocalPlayer) (Object) this;
        var input = (ClientInputAccessor) player.input;
        input.soundhorn$setMoveVector(HornClient.restoreMovement(player, player.input.getMoveVector()));
    }
}
