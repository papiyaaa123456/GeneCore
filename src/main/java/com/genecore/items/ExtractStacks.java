package com.genecore.items;

import com.genecore.foundation.dna.BiologicalExtractData;
import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;
import com.genecore.registry.ModDataComponents;
import com.genecore.registry.ModItems;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Data access for the single crude biological-extract item produced only by the Gene Extractor. */
public final class ExtractStacks {
    private ExtractStacks() {
    }

    public static boolean isExtract(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(ModItems.BIOLOGICAL_EXTRACT.get());
    }

    public static ItemStack of(BiologicalExtractData data) {
        if (data == null || data.isEmpty() || !GeneCatalog.exists(data.geneId())) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(ModItems.BIOLOGICAL_EXTRACT.get());
        stack.set(ModDataComponents.EXTRACT_DATA.get(), data);
        return stack;
    }

    public static ItemStack ofGene(String geneId, String sourceSpecies, String sourceKind, String sourceDetail) {
        return of(BiologicalExtractData.single(geneId, sourceSpecies, sourceKind, sourceDetail));
    }

    public static BiologicalExtractData dataOf(ItemStack stack) {
        if (!isExtract(stack)) {
            return null;
        }
        BiologicalExtractData data = stack.get(ModDataComponents.EXTRACT_DATA.get());
        if (data == null || data.isEmpty() || !GeneCatalog.exists(data.geneId())) {
            return null;
        }
        return data;
    }

    /** Returns a valid extract copy for machine output, or EMPTY for non-extract/invalid stacks. */
    public static ItemStack sanitizeOutput(ItemStack raw) {
        if (!isExtract(raw)) {
            return ItemStack.EMPTY;
        }
        BiologicalExtractData data = dataOf(raw);
        if (data == null) {
            return ItemStack.EMPTY;
        }
        ItemStack result = of(data);
        result.setCount(Math.max(1, Math.min(16, raw.getCount())));
        return result;
    }

    public static String geneName(String geneId) {
        Gene gene = GeneCatalog.get(geneId);
        return gene == null ? geneId : gene.nameKey();
    }
}
