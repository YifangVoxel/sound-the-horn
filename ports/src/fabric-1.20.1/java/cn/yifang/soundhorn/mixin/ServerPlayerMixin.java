package cn.yifang.soundhorn.mixin;

import cn.yifang.soundhorn.HornPlayerData;
import cn.yifang.soundhorn.ReverseFallProtection;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin implements HornPlayerData {
    @Unique private CompoundTag soundhorn$data = new CompoundTag();

    @ModifyVariable(method = "hurt", at = @At("HEAD"), argsOnly = true)
    private float soundhorn$reduceFallDamage(float amount, DamageSource source) {
        return ReverseFallProtection.damage((ServerPlayer) (Object) this, source, amount);
    }

    @Override
    public CompoundTag soundhorn$data() { return soundhorn$data; }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void soundhorn$read(CompoundTag playerData, CallbackInfo ci) {
        if (playerData.contains("soundhorn", Tag.TAG_COMPOUND)) {
            soundhorn$data = playerData.getCompound("soundhorn");
            return;
        }
        // Import fields used by the existing Forge release when opening that player's save in Fabric.
        var forge = playerData.getCompound("ForgeData");
        for (String key : new String[]{"SoundHornDiscoveredTapes", "SoundHornManualRecording", "SoundHornPendingManual"}) {
            Tag value = forge.get(key);
            if (value != null) soundhorn$data.put(key, value.copy());
        }
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void soundhorn$write(CompoundTag playerData, CallbackInfo ci) {
        playerData.put("soundhorn", soundhorn$data.copy());
    }
}
