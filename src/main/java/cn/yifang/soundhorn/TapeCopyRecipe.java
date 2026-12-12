package cn.yifang.soundhorn;

import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

public final class TapeCopyRecipe extends CustomRecipe {
    public TapeCopyRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override public boolean matches(CraftingContainer grid, Level level) { return !source(grid).isEmpty(); }
    @Override public ItemStack assemble(CraftingContainer grid, RegistryAccess registries) {
        return source(grid).copyWithCount(2);
    }
    @Override public boolean canCraftInDimensions(int width, int height) { return width * height >= 2; }
    @Override public RecipeSerializer<?> getSerializer() { return SoundHorn.TAPE_COPY.get(); }

    static ItemStack source(CraftingContainer grid) {
        boolean blank = false;
        ItemStack original = ItemStack.EMPTY;
        for (int slot = 0; slot < grid.getContainerSize(); slot++) {
            ItemStack stack = grid.getItem(slot);
            if (stack.isEmpty()) continue;
            if (!blank && stack.is(SoundHorn.BLANK.get())) blank = true;
            else if (original.isEmpty() && HornParts.copyableTape(stack)) original = stack;
            else return ItemStack.EMPTY;
        }
        return blank ? original : ItemStack.EMPTY;
    }
}
