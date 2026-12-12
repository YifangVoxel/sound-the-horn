package cn.yifang.soundhorn.mixin;

import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.util.context.ContextKeySet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LootTable.Builder.class)
public interface LootTableBuilderAccessor {
    @Accessor("paramSet")
    ContextKeySet soundhorn$parameterSet();
}
