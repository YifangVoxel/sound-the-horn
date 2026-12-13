package cn.yifang.soundhorn.client.mixin;

import net.minecraft.client.gui.screens.advancements.AdvancementTab;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AdvancementTab.class)
abstract class AdvancementTabMixin {
    @Inject(method = {"getTitle", "m_97189_"}, remap = false, at = @At("RETURN"), cancellable = true)
    private void soundhorn$displayTabTitle(CallbackInfoReturnable<Component> result) {
        if (result.getReturnValue().getContents() instanceof TranslatableContents text
                && text.getKey().equals("advancements.soundhorn.root.title")) {
            result.setReturnValue(Component.translatable("advancements.soundhorn.tab"));
        }
    }
}
