package com.genecore.items;

import com.genecore.foundation.biology.BiologicalTags;
import com.genecore.foundation.biology.ProteinData;
import com.genecore.foundation.biology.ProteinDefinition;
import com.genecore.foundation.biology.ProteinRegistry;
import com.genecore.registry.ModDataComponents;
import com.genecore.registry.ModItems;

import net.minecraft.world.item.ItemStack;

/**
 * Helpers for the fixed protein sample-tube item {@code genecore:protein_sample_tube}. Only
 * industrial/research/special natural proteins become tubes; the exact natural protein is stored in
 * {@code genecore:protein_data}. Artificial protein design remains absent.
 */
public final class ProteinStacks {
    private ProteinStacks() {
    }

    public static boolean isUnifiedProtein(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(ModItems.PROTEIN_SAMPLE_TUBE.get())
                && stack.has(ModDataComponents.PROTEIN_DATA.get());
    }

    public static ItemStack of(ProteinDefinition definition, int count) {
        if (definition == null || count <= 0 || !ProteinRegistry.materializable(definition)) {
            return ItemStack.EMPTY;
        }
        return of(definition.id(), count);
    }

    public static ItemStack of(String proteinId, int count) {
        ProteinDefinition definition = ProteinRegistry.get(proteinId);
        if (definition == null || count <= 0 || !ProteinRegistry.materializable(definition)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(ModItems.PROTEIN_SAMPLE_TUBE.get(),
                Math.min(SampleTubeStacks.MAX_TUBE_STACK, count));
        stack.set(ModDataComponents.PROTEIN_DATA.get(), ProteinData.of(definition.id(), "protein_synthesizer"));
        return stack;
    }

    public static ProteinData dataOf(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.is(ModItems.PROTEIN_SAMPLE_TUBE.get())) {
            return null;
        }
        return SampleTubeStacks.proteinData(stack);
    }

    public static ProteinDefinition definitionOf(ItemStack stack) {
        ProteinData data = dataOf(stack);
        if (data == null) {
            return null;
        }
        return ProteinRegistry.get(data.proteinId());
    }

    public static boolean hasTag(ItemStack stack, String tag) {
        ProteinDefinition definition = definitionOf(stack);
        return BiologicalTags.proteinHasTag(definition, tag);
    }

    /** True when two protein tubes carry the same natural protein id. */
    public static boolean sameProtein(ItemStack first, ItemStack second) {
        if (!isUnifiedProtein(first) || !isUnifiedProtein(second)) {
            return false;
        }
        ProteinData a = dataOf(first);
        ProteinData b = dataOf(second);
        return a != null && b != null && a.proteinId().equals(b.proteinId());
    }
}
