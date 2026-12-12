package cn.yifang.soundhorn.client.mixin;

import net.minecraft.client.player.ClientInput;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientInput.class)
interface ClientInputAccessor {
    @Accessor("moveVector")
    void soundhorn$setMoveVector(Vec2 movement);
}
