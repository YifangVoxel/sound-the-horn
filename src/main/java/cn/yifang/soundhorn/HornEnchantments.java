package cn.yifang.soundhorn;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentCategory;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class HornEnchantments {
    private static final EnchantmentCategory HORN = EnchantmentCategory.create("soundhorn_horn",
            item -> item instanceof HornItem);
    private static final DeferredRegister<Enchantment> ENCHANTMENTS =
            DeferredRegister.create(ForgeRegistries.ENCHANTMENTS, SoundHorn.ID);
    static final RegistryObject<Enchantment> NOISE_FLOOR = ENCHANTMENTS.register("noise_floor",
            () -> new HornEnchantment(Enchantment.Rarity.UNCOMMON, new int[]{10, 17, 23}, new int[]{17, 23, 45}));
    static final RegistryObject<Enchantment> QUICK_BEAT = ENCHANTMENTS.register("quick_beat",
            () -> new HornEnchantment(Enchantment.Rarity.RARE, new int[]{1, 12, 23}, new int[]{21, 32, 43}));

    private HornEnchantments() {}

    static void register(IEventBus bus) {
        ENCHANTMENTS.register(bus);
    }

    public static float automaticOutput(ItemStack horn, int ticks) {
        float minimum = output(horn, 0F);
        return minimum + (1F - minimum) * HornMath.automaticVolume(ticks);
    }

    public static float output(ItemStack horn, float input) {
        int level = EnchantmentHelper.getItemEnchantmentLevel(NOISE_FLOOR.get(), horn);
        float floor = switch (Math.min(3, level)) {
            case 1 -> 0.15F;
            case 2 -> 0.20F;
            case 3 -> 0.25F;
            default -> 0F;
        };
        return Math.max(input, floor);
    }

    static int cooldown(ItemStack horn, int ticks) {
        int level = Math.min(3, EnchantmentHelper.getItemEnchantmentLevel(QUICK_BEAT.get(), horn));
        return Math.round(ticks * (100 - 15 * level) / 100F);
    }

    private static final class HornEnchantment extends Enchantment {
        private final int[] minCosts;
        private final int[] maxCosts;

        HornEnchantment(Rarity rarity, int[] minCosts, int[] maxCosts) {
            super(rarity, HORN, new EquipmentSlot[]{EquipmentSlot.MAINHAND});
            this.minCosts = minCosts;
            this.maxCosts = maxCosts;
        }

        @Override public int getMaxLevel() { return minCosts.length; }
        @Override public int getMinCost(int level) { return minCosts[Mth.clamp(level, 1, getMaxLevel()) - 1]; }
        @Override public int getMaxCost(int level) { return maxCosts[Mth.clamp(level, 1, getMaxLevel()) - 1]; }
    }
}
