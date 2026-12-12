package cn.yifang.soundhorn;

import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

final class HornSkinRecipe extends CustomRecipe {
    HornSkinRecipe(ResourceLocation id, CraftingBookCategory category) { super(id, category); }

    @Override public boolean matches(CraftingContainer grid, Level level) { return !horn(grid).isEmpty(); }
    @Override public boolean canCraftInDimensions(int width, int height) { return width * height >= 2; }
    @Override public RecipeSerializer<?> getSerializer() { return SoundHorn.HORN_SKIN.get(); }

    @Override
    public ItemStack assemble(CraftingContainer grid, RegistryAccess registries) {
        ItemStack upgraded = horn(grid).copy();
        if (!upgraded.isEmpty()) HornParts.applySculk(upgraded);
        return upgraded;
    }

    private static ItemStack horn(CraftingContainer grid) {
        ItemStack horn = ItemStack.EMPTY;
        boolean hasTrim = false;
        for (int slot = 0; slot < grid.getContainerSize(); slot++) {
            ItemStack stack = grid.getItem(slot);
            if (stack.isEmpty()) continue;
            if (!hasTrim && stack.is(SoundHorn.SCULK_TRIM.get())) hasTrim = true;
            else if (horn.isEmpty() && stack.is(SoundHorn.HORN.get()) && !HornParts.isSculk(stack)) horn = stack;
            else return ItemStack.EMPTY;
        }
        return hasTrim ? horn : ItemStack.EMPTY;
    }
}
