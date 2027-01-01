package com.genecore.recipe;

import com.genecore.registry.ModItems;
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

/** Incubation: a cultured embryo plus culture medium is hatched into a living creature (result is dynamic). */
public record IncubationRecipe(Ingredient embryo, int medium, int energy, int time) implements Recipe<RecipeInput> {
    public static final MapCodec<IncubationRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("embryo").forGetter(IncubationRecipe::embryo),
            Codec.INT.optionalFieldOf("medium", 1).forGetter(IncubationRecipe::medium),
            Codec.INT.optionalFieldOf("energy", 30000).forGetter(IncubationRecipe::energy),
            Codec.INT.optionalFieldOf("time", 500).forGetter(IncubationRecipe::time)
    ).apply(inst, IncubationRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, IncubationRecipe> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, IncubationRecipe::embryo,
            ByteBufCodecs.VAR_INT, IncubationRecipe::medium,
            ByteBufCodecs.VAR_INT, IncubationRecipe::energy,
            ByteBufCodecs.VAR_INT, IncubationRecipe::time,
            IncubationRecipe::new);

    @Override
    public boolean matches(RecipeInput input, Level level) {
        return this.embryo.test(input.getItem(0));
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
        return ItemStack.EMPTY;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        list.add(this.embryo);
        list.add(Ingredient.of(ModItems.CULTURE_MEDIUM.get()));
        return list;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.INCUBATION_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipes.INCUBATION_TYPE.get();
    }
}
