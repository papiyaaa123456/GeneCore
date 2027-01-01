package com.genecore.registry;

import com.genecore.GeneCore;
import com.genecore.recipe.DnaCombineRecipe;
import com.genecore.recipe.ElectrophoresisRecipe;
import com.genecore.recipe.EmbryoCultureRecipe;
import com.genecore.recipe.GeneExtractionRecipe;
import com.genecore.recipe.GeneScanRecipe;
import com.genecore.recipe.IncubationRecipe;
import com.genecore.recipe.PcrRecipe;
import com.genecore.recipe.RecipeSerializerImpl;
import com.genecore.recipe.ReverseTranscriptionRecipe;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Data-driven machine recipes: types + serializers. Recipe JSON files live in
 * {@code data/genecore/recipe/}.
 */
public final class ModRecipes {
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, GeneCore.MODID);
    public static final DeferredRegister<RecipeType<?>> TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, GeneCore.MODID);

    // ---- gene extraction ----
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<GeneExtractionRecipe>> GENE_EXTRACTION_SERIALIZER =
            SERIALIZERS.register("gene_extraction", () -> new RecipeSerializerImpl<>(GeneExtractionRecipe.CODEC, GeneExtractionRecipe.STREAM_CODEC));
    public static final DeferredHolder<RecipeType<?>, RecipeType<GeneExtractionRecipe>> GENE_EXTRACTION_TYPE =
            TYPES.register("gene_extraction", () -> RecipeType.simple(GeneCore.rl("gene_extraction")));

    // ---- PCR ----
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<PcrRecipe>> PCR_SERIALIZER =
            SERIALIZERS.register("pcr", () -> new RecipeSerializerImpl<>(PcrRecipe.CODEC, PcrRecipe.STREAM_CODEC));
    public static final DeferredHolder<RecipeType<?>, RecipeType<PcrRecipe>> PCR_TYPE =
            TYPES.register("pcr", () -> RecipeType.simple(GeneCore.rl("pcr")));

    // ---- reverse transcription ----
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ReverseTranscriptionRecipe>> REVERSE_TRANSCRIPTION_SERIALIZER =
            SERIALIZERS.register("reverse_transcription", () -> new RecipeSerializerImpl<>(ReverseTranscriptionRecipe.CODEC, ReverseTranscriptionRecipe.STREAM_CODEC));
    public static final DeferredHolder<RecipeType<?>, RecipeType<ReverseTranscriptionRecipe>> REVERSE_TRANSCRIPTION_TYPE =
            TYPES.register("reverse_transcription", () -> RecipeType.simple(GeneCore.rl("reverse_transcription")));

    // ---- electrophoresis ----
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ElectrophoresisRecipe>> ELECTROPHORESIS_SERIALIZER =
            SERIALIZERS.register("electrophoresis", () -> new RecipeSerializerImpl<>(ElectrophoresisRecipe.CODEC, ElectrophoresisRecipe.STREAM_CODEC));
    public static final DeferredHolder<RecipeType<?>, RecipeType<ElectrophoresisRecipe>> ELECTROPHORESIS_TYPE =
            TYPES.register("electrophoresis", () -> RecipeType.simple(GeneCore.rl("electrophoresis")));

    // ---- embryo culture ----
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<EmbryoCultureRecipe>> EMBRYO_CULTURE_SERIALIZER =
            SERIALIZERS.register("embryo_culture", () -> new RecipeSerializerImpl<>(EmbryoCultureRecipe.CODEC, EmbryoCultureRecipe.STREAM_CODEC));
    public static final DeferredHolder<RecipeType<?>, RecipeType<EmbryoCultureRecipe>> EMBRYO_CULTURE_TYPE =
            TYPES.register("embryo_culture", () -> RecipeType.simple(GeneCore.rl("embryo_culture")));

    // ---- incubation ----
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<IncubationRecipe>> INCUBATION_SERIALIZER =
            SERIALIZERS.register("incubation", () -> new RecipeSerializerImpl<>(IncubationRecipe.CODEC, IncubationRecipe.STREAM_CODEC));
    public static final DeferredHolder<RecipeType<?>, RecipeType<IncubationRecipe>> INCUBATION_TYPE =
            TYPES.register("incubation", () -> RecipeType.simple(GeneCore.rl("incubation")));

    // ---- gene scanning ----
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<GeneScanRecipe>> GENE_SCAN_SERIALIZER =
            SERIALIZERS.register("gene_scan", () -> new RecipeSerializerImpl<>(GeneScanRecipe.CODEC, GeneScanRecipe.STREAM_CODEC));
    public static final DeferredHolder<RecipeType<?>, RecipeType<GeneScanRecipe>> GENE_SCAN_TYPE =
            TYPES.register("gene_scan", () -> RecipeType.simple(GeneCore.rl("gene_scan")));

    // ---- Stage 21 simple DNA combination crafting recipe ----
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<DnaCombineRecipe>> DNA_COMBINATION_SERIALIZER =
            SERIALIZERS.register("dna_combination", () -> new SimpleCraftingRecipeSerializer<>(DnaCombineRecipe::new));

    private ModRecipes() {
    }
}
