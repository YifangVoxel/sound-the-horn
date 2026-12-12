package cn.yifang.soundhorn.client.mixin;

import cn.yifang.soundhorn.client.BlastRoarEffects;
import cn.yifang.soundhorn.client.HornRangePreview;
import cn.yifang.soundhorn.client.HornRenderFrame;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @Inject(method = "submitEntities", at = @At("TAIL"))
    private void soundhorn$submitWaves(PoseStack pose, LevelRenderState state, SubmitNodeCollector collector, CallbackInfo ci) {
        var client = Minecraft.getInstance();
        var frame = new HornRenderFrame(client.gameRenderer.getMainCamera(),
                client.getDeltaTracker().getGameTimeDeltaPartialTick(true), pose, collector);
        BlastRoarEffects.render(frame);
        HornRangePreview.render(frame);
    }
}
