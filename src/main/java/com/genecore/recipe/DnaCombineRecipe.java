package com.genecore.recipe;

import java.util.ArrayList;
import java.util.List;

import com.genecore.foundation.dna.DnaData;
import com.genecore.foundation.dna.DnaService;
import com.genecore.items.DnaStacks;
import com.genecore.registry.ModRecipes;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * Stage 21 simple DNA combination recipe. Consumes exactly two unified DNA items in a crafting grid
 * and produces their merged DNA when {@link DnaService#combine} accepts it (compatibility, gene caps
 * and species checks all use the single DNA service). Invalid combinations do not match at all, so
 * the output can never be taken and no input is lost.
 */
public class DnaCombineRecipe extends CustomRecipe {
    public DnaCombineRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        List<DnaData> inputs = new ArrayList<>(2);
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (!DnaStacks.isDna(stack)) {
                return false;
            }
            DnaData data = DnaStacks.dataOf(stack);
            if (data == null) {
                return false;
            }
            inputs.add(data);
            if (inputs.size() > 2) {
                return false;
            }
        }
        return inputs.size() == 2 && DnaService.combine(inputs.get(0), inputs.get(1)).ok();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        List<DnaData> inputs = new ArrayList<>(2);
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (!DnaStacks.isDna(stack)) {
                return ItemStack.EMPTY;
            }
            DnaData data = DnaStacks.dataOf(stack);
            if (data == null || inputs.size() >= 2) {
                return ItemStack.EMPTY;
            }
            inputs.add(data);
        }
        if (inputs.size() != 2) {
            return ItemStack.EMPTY;
        }
        DnaService.Result result = DnaService.combine(inputs.get(0), inputs.get(1));
        if (!result.ok()) {
            return ItemStack.EMPTY;
        }
        return DnaStacks.of(result.data());
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.DNA_COMBINATION_SERIALIZER.get();
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int i = 0; i < remaining.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.hasCraftingRemainingItem()) {
                remaining.set(i, stack.getCraftingRemainingItem());
            }
        }
        return remaining;
    }
}
