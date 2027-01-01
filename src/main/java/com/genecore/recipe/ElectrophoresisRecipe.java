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
 * Gel electrophoresis display recipe (blueprint D8): matches a unified DNA sample tube plus buffer.
 * It is a visual-only animation recipe and produces no item output; the DNA tube is not consumed.
 */
public record ElectrophoresisRecipe(Ingredient fragment, Ingredient buffer, int energy, int time) implements Recipe<RecipeInput> {
    public static final MapCodec<ElectrophoresisRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("fragment").forGetter(ElectrophoresisRecipe::fragment),
            Ingredient.CODEC_NONEMPTY.fieldOf("buffer").forGetter(ElectrophoresisRecipe::buffer),
            Codec.INT.optionalFieldOf("energy", 8000).forGetter(ElectrophoresisRecipe::energy),
            Codec.INT.optionalFieldOf("time", 200).forGetter(ElectrophoresisRecipe::time)
    ).apply(inst, ElectrophoresisRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, ElectrophoresisRecipe> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, ElectrophoresisRecipe::fragment,
            Ingredient.CONTENTS_STREAM_CODEC, ElectrophoresisRecipe::buffer,
            ByteBufCodecs.VAR_INT, ElectrophoresisRecipe::energy,
            ByteBufCodecs.VAR_INT, ElectrophoresisRecipe::time,
            ElectrophoresisRecipe::new);

    @Override
    public boolean matches(RecipeInput input, Level level) {
        return this.fragment.test(input.getItem(0)) && this.buffer.test(input.getItem(1));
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
        // Blueprint D8: electrophoresis is a display-only device with no item product.
        return ItemStack.EMPTY;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        list.add(this.fragment);
        list.add(this.buffer);
        return list;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.ELECTROPHORESIS_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipes.ELECTROPHORESIS_TYPE.get();
    }
}
