package com.genecore.recipe;

import java.util.List;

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
 * Gene extractor recipe: one biological input yields crude biological extract item(s) with
 * probabilistic counts. Finished DNA/RNA/protein tubes are never direct extractor outputs; PCR
 * purification converts the extract into a unified DNA sample tube.
 * JSON: {"type":"genecore:gene_extraction","input":{...},"outputs":[{"stack":{...},"chance":0.5}],
 * "energy":...,"time":...,"required_tech":"gene_analysis"}
 * {@code required_tech} is optional (empty means always available); when several recipes match the
 * same input the tech-gated recipe wins for an owner who has unlocked that node.
 */
public record GeneExtractionRecipe(Ingredient input, List<Output> outputs, int energy, int time,
        String requiredTech) implements Recipe<RecipeInput> {
    public GeneExtractionRecipe {
        requiredTech = requiredTech == null ? "" : requiredTech.trim();
    }

    /** Backward-compatible constructor for unrestricted recipes and existing callers/tests. */
    public GeneExtractionRecipe(Ingredient input, List<Output> outputs, int energy, int time) {
        this(input, outputs, energy, time, "");
    }

    public record Output(ItemStack stack, float chance) {
        public static final Codec<Output> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                ItemStack.STRICT_CODEC.fieldOf("stack").forGetter(Output::stack),
                Codec.FLOAT.optionalFieldOf("chance", 1.0f).forGetter(Output::chance)
        ).apply(inst, Output::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, Output> STREAM_CODEC = StreamCodec.composite(
                ItemStack.STREAM_CODEC, Output::stack,
                ByteBufCodecs.FLOAT, Output::chance,
                Output::new);
    }

    public static final MapCodec<GeneExtractionRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("input").forGetter(GeneExtractionRecipe::input),
            Output.CODEC.listOf().fieldOf("outputs").forGetter(GeneExtractionRecipe::outputs),
            Codec.INT.optionalFieldOf("energy", 12000).forGetter(GeneExtractionRecipe::energy),
            Codec.INT.optionalFieldOf("time", 200).forGetter(GeneExtractionRecipe::time),
            Codec.STRING.optionalFieldOf("required_tech", "").forGetter(GeneExtractionRecipe::requiredTech)
    ).apply(inst, GeneExtractionRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, GeneExtractionRecipe> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, GeneExtractionRecipe::input,
            ByteBufCodecs.<RegistryFriendlyByteBuf, Output>list(32).apply(Output.STREAM_CODEC), GeneExtractionRecipe::outputs,
            ByteBufCodecs.VAR_INT, GeneExtractionRecipe::energy,
            ByteBufCodecs.VAR_INT, GeneExtractionRecipe::time,
            ByteBufCodecs.STRING_UTF8, GeneExtractionRecipe::requiredTech,
            GeneExtractionRecipe::new);

    @Override
    public boolean matches(RecipeInput input, Level level) {
        return this.input.test(input.getItem(0));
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
        return this.outputs.isEmpty() ? ItemStack.EMPTY : this.outputs.get(0).stack().copy();
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        list.add(this.input);
        return list;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.GENE_EXTRACTION_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipes.GENE_EXTRACTION_TYPE.get();
    }
}
