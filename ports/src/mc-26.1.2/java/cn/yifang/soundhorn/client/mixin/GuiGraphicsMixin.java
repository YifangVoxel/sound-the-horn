package cn.yifang.soundhorn.client.mixin;

import cn.yifang.soundhorn.client.HornClient;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphicsExtractor.class)
abstract class GuiGraphicsMixin {
    @Inject(method = "itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V",
            at = @At("TAIL"))
    private void soundhorn$cooldown(Font font, ItemStack stack, int x, int y, String text, CallbackInfo ci) {
        HornClient.drawCooldown((GuiGraphicsExtractor) (Object) this, stack, x, y);
    }
}
