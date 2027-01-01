package com.genecore.recipe;

import com.genecore.registry.ModRecipes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * Embryo culture: base embryo + culture medium (+ any number of gene vectors in the vector slots,
 * validated by the machine) -> cultured embryo.
 */
public record EmbryoCultureRecipe(Ingredient embryo, int medium, int energy, int time) implements Recipe<RecipeInput> {
    public static final MapCodec<EmbryoCultureRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("embryo").forGetter(EmbryoCultureRecipe::embryo),
            Codec.INT.optionalFieldOf("medium", 1).forGetter(EmbryoCultureRecipe::medium),
            Codec.INT.optionalFieldOf("energy", 24000).forGetter(EmbryoCultureRecipe::energy),
            Codec.INT.optionalFieldOf("time", 300).forGetter(EmbryoCultureRecipe::time)
    ).apply(inst, EmbryoCultureRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, EmbryoCultureRecipe> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, EmbryoCultureRecipe::embryo,
            ByteBufCodecs.VAR_INT, EmbryoCultureRecipe::medium,
            ByteBufCodecs.VAR_INT, EmbryoCultureRecipe::energy,
            ByteBufCodecs.VAR_INT, EmbryoCultureRecipe::time,
            EmbryoCultureRecipe::new);

    /** input stack 0 = base embryo, input stack 1 = culture medium stack. */
    @Override
    public boolean matches(RecipeInput input, Level level) {
        return this.embryo.test(input.getItem(0)) && input.getItem(1).is(com.genecore.registry.ModItems.CULTURE_MEDIUM.get())
                && input.getItem(1).getCount() >= this.medium;
    }

    @Override
    public ItemStack assemble(RecipeInput input, HolderLookup.Provider registries) {
        return this.getResultItem(registries);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return new ItemStack(com.genecore.registry.ModItems.CULTURED_EMBRYO.get());
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        list.add(this.embryo);
        list.add(Ingredient.of(com.genecore.registry.ModItems.CULTURE_MEDIUM.get()));
        return list;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.EMBRYO_CULTURE_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipes.EMBRYO_CULTURE_TYPE.get();
    }
}
