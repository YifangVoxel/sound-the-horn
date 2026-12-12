package cn.yifang.soundhorn.client.mixin;

import cn.yifang.soundhorn.SoundHorn;
import cn.yifang.soundhorn.client.HornModel;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemModels.class)
abstract class ItemModelsMixin {
    @Shadow @Final
    private static ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<? extends ItemModel.Unbaked>> ID_MAPPER;

    @Inject(method = "bootstrap", at = @At("TAIL"))
    private static void soundhorn$registerModel(CallbackInfo ci) {
        ID_MAPPER.put(Identifier.fromNamespaceAndPath(SoundHorn.ID, "horn"), HornModel.CODEC);
    }
}
