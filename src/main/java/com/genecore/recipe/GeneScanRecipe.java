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

/** Gene scanner: purifies a crude biological extract into a unified single-gene DNA sample tube. */
public record GeneScanRecipe(Ingredient input, int energy, int time) implements Recipe<RecipeInput> {
    public static final MapCodec<GeneScanRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("input").forGetter(GeneScanRecipe::input),
            Codec.INT.optionalFieldOf("energy", 6000).forGetter(GeneScanRecipe::energy),
            Codec.INT.optionalFieldOf("time", 120).forGetter(GeneScanRecipe::time)
    ).apply(inst, GeneScanRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, GeneScanRecipe> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, GeneScanRecipe::input,
            ByteBufCodecs.VAR_INT, GeneScanRecipe::energy,
            ByteBufCodecs.VAR_INT, GeneScanRecipe::time,
            GeneScanRecipe::new);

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
        // Recipe viewers expand concrete tagged variants; the default fallback is untagged DNA.
        return new ItemStack(com.genecore.registry.ModItems.DNA_SAMPLE_TUBE.get());
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        list.add(this.input);
        return list;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.GENE_SCAN_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipes.GENE_SCAN_TYPE.get();
    }
}
