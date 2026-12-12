package cn.yifang.soundhorn;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

public final class TapeCopyRecipe extends CustomRecipe {
    public TapeCopyRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override public boolean matches(CraftingInput grid, Level level) { return !source(grid).isEmpty(); }
    @Override public ItemStack assemble(CraftingInput grid, HolderLookup.Provider registries) {
        return source(grid).copyWithCount(2);
    }
    @Override public boolean canCraftInDimensions(int width, int height) { return width * height >= 2; }
    @Override public RecipeSerializer<?> getSerializer() { return SoundHorn.TAPE_COPY.get(); }

    static ItemStack source(CraftingInput grid) {
        boolean blank = false;
        ItemStack original = ItemStack.EMPTY;
        for (int slot = 0; slot < grid.size(); slot++) {
            ItemStack stack = grid.getItem(slot);
            if (stack.isEmpty()) continue;
            if (!blank && stack.is(SoundHorn.BLANK.get())) blank = true;
            else if (original.isEmpty() && HornParts.copyableTape(stack)) original = stack;
            else return ItemStack.EMPTY;
        }
        return blank ? original : ItemStack.EMPTY;
    }
}
