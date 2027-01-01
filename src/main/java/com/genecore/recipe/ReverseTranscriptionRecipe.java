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

/** Reverse transcription: RNA + reverse transcriptase + buffer -> cDNA (gene copied from RNA). */
public record ReverseTranscriptionRecipe(Ingredient rna, Ingredient enzyme, Ingredient buffer, int energy, int time)
        implements Recipe<RecipeInput> {
    public static final MapCodec<ReverseTranscriptionRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("rna").forGetter(ReverseTranscriptionRecipe::rna),
            Ingredient.CODEC_NONEMPTY.fieldOf("enzyme").forGetter(ReverseTranscriptionRecipe::enzyme),
            Ingredient.CODEC_NONEMPTY.fieldOf("buffer").forGetter(ReverseTranscriptionRecipe::buffer),
            Codec.INT.optionalFieldOf("energy", 8000).forGetter(ReverseTranscriptionRecipe::energy),
            Codec.INT.optionalFieldOf("time", 160).forGetter(ReverseTranscriptionRecipe::time)
    ).apply(inst, ReverseTranscriptionRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, ReverseTranscriptionRecipe> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, ReverseTranscriptionRecipe::rna,
            Ingredient.CONTENTS_STREAM_CODEC, ReverseTranscriptionRecipe::enzyme,
            Ingredient.CONTENTS_STREAM_CODEC, ReverseTranscriptionRecipe::buffer,
            ByteBufCodecs.VAR_INT, ReverseTranscriptionRecipe::energy,
            ByteBufCodecs.VAR_INT, ReverseTranscriptionRecipe::time,
            ReverseTranscriptionRecipe::new);

    @Override
    public boolean matches(RecipeInput input, Level level) {
        return this.rna.test(input.getItem(0)) && this.enzyme.test(input.getItem(1)) && this.buffer.test(input.getItem(2));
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
        list.add(this.rna);
        list.add(this.enzyme);
        list.add(this.buffer);
        return list;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.REVERSE_TRANSCRIPTION_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipes.REVERSE_TRANSCRIPTION_TYPE.get();
    }
}
