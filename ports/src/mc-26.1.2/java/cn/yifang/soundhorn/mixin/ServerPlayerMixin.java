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

    @ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
    private float soundhorn$reduceFallDamage(float amount, net.minecraft.server.level.ServerLevel level, DamageSource source) {
        return ReverseFallProtection.damage((ServerPlayer) (Object) this, source, amount);
    }

    @Override
    public CompoundTag soundhorn$data() { return soundhorn$data; }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void soundhorn$read(net.minecraft.world.level.storage.ValueInput playerData, CallbackInfo ci) {
        soundhorn$data = playerData.read("soundhorn", CompoundTag.CODEC).orElseGet(() -> {
            var imported = new CompoundTag();
            playerData.read("ForgeData", CompoundTag.CODEC).ifPresent(forge -> {
                for (String key : new String[]{"SoundHornDiscoveredTapes", "SoundHornManualRecording", "SoundHornPendingManual"}) {
                    Tag value = forge.get(key);
                    if (value != null) imported.put(key, value.copy());
                }
            });
            return imported;
        });
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void soundhorn$write(net.minecraft.world.level.storage.ValueOutput playerData, CallbackInfo ci) {
        playerData.store("soundhorn", CompoundTag.CODEC, soundhorn$data);
    }
}
