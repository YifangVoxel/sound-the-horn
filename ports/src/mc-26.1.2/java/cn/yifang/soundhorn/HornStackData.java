package cn.yifang.soundhorn;

import com.mojang.serialization.Dynamic;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.ItemStack;

final class HornStackData {
    private static final int MC_1_20_1_DATA_VERSION = 3465;

    private HornStackData() {}

    static boolean isSculk(CompoundTag data, String key) {
        return data.getBooleanOr(key, false);
    }

    static ItemStack legacyPart(Tag value) {
        if (!(value instanceof CompoundTag data) || data.isEmpty()) return ItemStack.EMPTY;
        // Vanilla's item upgrade does not inspect item-shaped compounds in a mod's custom data.
        var converted = DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, data),
                MC_1_20_1_DATA_VERSION, SharedConstants.getCurrentVersion().dataVersion().version()).getValue();
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        return ItemStack.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), converted).result().orElse(ItemStack.EMPTY);
    }
}
