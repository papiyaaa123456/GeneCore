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
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/** PCR amplification: DNA template + primer + polymerase + buffer -> unified single-gene DNA. */
public record PcrRecipe(Ingredient template, Ingredient primer, Ingredient polymerase, Ingredient buffer, int energy, int time)
        implements Recipe<RecipeInput> {
    public static final MapCodec<PcrRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("template").forGetter(PcrRecipe::template),
            Ingredient.CODEC_NONEMPTY.fieldOf("primer").forGetter(PcrRecipe::primer),
            Ingredient.CODEC_NONEMPTY.fieldOf("polymerase").forGetter(PcrRecipe::polymerase),
            Ingredient.CODEC_NONEMPTY.fieldOf("buffer").forGetter(PcrRecipe::buffer),
            Codec.INT.optionalFieldOf("energy", 14400).forGetter(PcrRecipe::energy),
            Codec.INT.optionalFieldOf("time", 240).forGetter(PcrRecipe::time)
    ).apply(inst, PcrRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, PcrRecipe> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, PcrRecipe::template,
            Ingredient.CONTENTS_STREAM_CODEC, PcrRecipe::primer,
            Ingredient.CONTENTS_STREAM_CODEC, PcrRecipe::polymerase,
            Ingredient.CONTENTS_STREAM_CODEC, PcrRecipe::buffer,
            ByteBufCodecs.VAR_INT, PcrRecipe::energy,
            ByteBufCodecs.VAR_INT, PcrRecipe::time,
            PcrRecipe::new);

    @Override
    public boolean matches(RecipeInput input, Level level) {
        return this.template.test(input.getItem(0)) && this.primer.test(input.getItem(1))
                && this.polymerase.test(input.getItem(2)) && this.buffer.test(input.getItem(3));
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
        // Concrete tagged products are expanded by recipe viewers; default fallback is untagged DNA.
        return new ItemStack(com.genecore.registry.ModItems.DNA_SAMPLE_TUBE.get());
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        list.add(this.template);
        list.add(this.primer);
        list.add(this.polymerase);
        list.add(this.buffer);
        return list;
    }

    @Override
    public ItemStack getToastSymbol() {
        return new ItemStack(Items.BREWING_STAND);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.PCR_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipes.PCR_TYPE.get();
    }
}
