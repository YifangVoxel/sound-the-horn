package cn.yifang.soundhorn;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

public final class HornEnchantments {
    private static final ResourceKey<Enchantment> NOISE_FLOOR = ResourceKey.create(Registries.ENCHANTMENT, SoundHorn.id("noise_floor"));
    private static final ResourceKey<Enchantment> QUICK_BEAT = ResourceKey.create(Registries.ENCHANTMENT, SoundHorn.id("quick_beat"));

    private HornEnchantments() {}

    public static float automaticOutput(ItemStack horn, int ticks) {
        float minimum = output(horn, 0F);
        return minimum + (1F - minimum) * HornMath.automaticVolume(ticks);
    }

    public static float output(ItemStack horn, float input) {
        float floor = switch (level(horn, NOISE_FLOOR)) {
            case 1 -> 0.15F;
            case 2 -> 0.20F;
            case 3 -> 0.25F;
            default -> 0F;
        };
        return Math.max(input, floor);
    }

    static int cooldown(ItemStack horn, int ticks) {
        return Math.round(ticks * (100 - 15 * level(horn, QUICK_BEAT)) / 100F);
    }

    private static int level(ItemStack horn, ResourceKey<Enchantment> key) {
        for (var entry : horn.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).entrySet()) {
            if (entry.getKey().is(key)) return Math.min(3, entry.getIntValue());
        }
        return 0;
    }
}
