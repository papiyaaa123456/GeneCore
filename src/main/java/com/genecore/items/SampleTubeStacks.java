package com.genecore.items;

import com.genecore.foundation.biology.ProteinData;
import com.genecore.foundation.biology.ProteinDefinition;
import com.genecore.foundation.biology.ProteinRegistry;
import com.genecore.foundation.biology.RnaData;
import com.genecore.foundation.biology.RnaType;
import com.genecore.foundation.biology.RnaTypeRegistry;
import com.genecore.foundation.biology.SampleTubeContent;
import com.genecore.foundation.biology.SampleTubeKind;
import com.genecore.foundation.dna.DnaData;
import com.genecore.foundation.dna.DnaService;
import com.genecore.registry.ModDataComponents;
import com.genecore.registry.ModItems;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Shared container data access for the three independent sample-tube items. The item ids are fixed
 * ({@code dna_sample_tube}, {@code rna_sample_tube}, {@code protein_sample_tube}); each kind only
 * reads its own payload component and never treats DNA data as RNA or protein data (or vice versa).
 */
public final class SampleTubeStacks {
    public static final int MAX_TUBE_STACK = 16;

    private SampleTubeStacks() {
    }

    public static Item itemFor(SampleTubeKind kind) {
        if (kind == null) {
            return null;
        }
        return switch (kind) {
            case DNA -> ModItems.DNA_SAMPLE_TUBE.get();
            case RNA -> ModItems.RNA_SAMPLE_TUBE.get();
            case PROTEIN -> ModItems.PROTEIN_SAMPLE_TUBE.get();
        };
    }

    public static boolean isSampleTube(ItemStack stack) {
        return kindOf(stack) != null;
    }

    public static boolean isDnaTube(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(ModItems.DNA_SAMPLE_TUBE.get());
    }

    public static boolean isRnaTube(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(ModItems.RNA_SAMPLE_TUBE.get());
    }

    public static boolean isProteinTube(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(ModItems.PROTEIN_SAMPLE_TUBE.get());
    }

    public static SampleTubeKind kindOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        Item item = stack.getItem();
        if (item == ModItems.DNA_SAMPLE_TUBE.get()) {
            return SampleTubeKind.DNA;
        }
        if (item == ModItems.RNA_SAMPLE_TUBE.get()) {
            return SampleTubeKind.RNA;
        }
        if (item == ModItems.PROTEIN_SAMPLE_TUBE.get()) {
            return SampleTubeKind.PROTEIN;
        }
        return null;
    }

    /** Empty tube of the requested kind (fixed item id, no payload component). */
    public static ItemStack empty(SampleTubeKind kind) {
        Item item = itemFor(kind);
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    public static ItemStack dnaTube(DnaData data) {
        return dnaTube(data, 1);
    }

    public static ItemStack dnaTube(DnaData data, int count) {
        if (data == null || data.isEmpty() || count <= 0) {
            return ItemStack.EMPTY;
        }
        DnaService.Result valid = DnaService.validate(data);
        if (!valid.ok()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(ModItems.DNA_SAMPLE_TUBE.get(), Math.min(MAX_TUBE_STACK, count));
        stack.set(ModDataComponents.DNA_DATA.get(), valid.data());
        return stack;
    }

    public static ItemStack rnaTube(RnaData data) {
        return rnaTube(data, 1);
    }

    public static ItemStack rnaTube(RnaData data, int count) {
        if (data == null || data.rnaTypeId().isEmpty() || count <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(ModItems.RNA_SAMPLE_TUBE.get(), Math.min(MAX_TUBE_STACK, count));
        stack.set(ModDataComponents.RNA_DATA.get(), data);
        return stack;
    }

    /** Builds a natural RNA tube for the first registered RNA type of a gene (helper/migration). */
    public static ItemStack rnaTubeForGene(String geneId) {
        for (RnaType type : RnaTypeRegistry.forGene(geneId)) {
            RnaData data = RnaData.of(type, "gene:" + type.sourceGeneId(), 0L, RnaTypeRegistry.DEFAULT_TTL_TICKS);
            return rnaTube(data);
        }
        return ItemStack.EMPTY;
    }

    public static ItemStack proteinTube(ProteinData data) {
        return proteinTube(data, 1);
    }

    public static ItemStack proteinTube(ProteinData data, int count) {
        if (data == null || data.proteinId().isEmpty() || count <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(ModItems.PROTEIN_SAMPLE_TUBE.get(), Math.min(MAX_TUBE_STACK, count));
        stack.set(ModDataComponents.PROTEIN_DATA.get(), data);
        return stack;
    }

    /** Natural protein tube for a gene's primary internal protein, or null when gene has none. */
    public static ItemStack proteinTubeForGene(String geneId) {
        ProteinDefinition definition = ProteinRegistry.internalOfGene(geneId);
        if (definition == null) {
            definition = ProteinRegistry.industrialForGene(geneId);
        }
        if (definition == null) {
            return ItemStack.EMPTY;
        }
        return proteinTube(ProteinData.of(definition.id(), "gene_extractor"));
    }

    public static DnaData dnaData(ItemStack stack) {
        if (!isDnaTube(stack)) {
            return null;
        }
        DnaData data = DnaStacks.dataOf(stack);
        if (data == null || data.isEmpty()) {
            return null;
        }
        return data;
    }

    public static RnaData rnaData(ItemStack stack) {
        if (!isRnaTube(stack)) {
            return null;
        }
        RnaData data = stack.get(ModDataComponents.RNA_DATA.get());
        if (data != null && !data.rnaTypeId().isEmpty()) {
            return data;
        }
        // Legacy save migration: old genecore:rna stacks only stored genecore:gene.
        String legacyGene = stack.get(ModDataComponents.GENE.get());
        if (legacyGene == null || legacyGene.isBlank()) {
            return null;
        }
        for (RnaType type : RnaTypeRegistry.forGene(legacyGene)) {
            return RnaData.of(type, "legacy_gene_component", 0L, RnaTypeRegistry.DEFAULT_TTL_TICKS);
        }
        return null;
    }

    public static ProteinData proteinData(ItemStack stack) {
        if (!isProteinTube(stack)) {
            return null;
        }
        ProteinData data = stack.get(ModDataComponents.PROTEIN_DATA.get());
        if (data != null && !data.proteinId().isEmpty()) {
            return data;
        }
        // Legacy stacks that stored only genecore:gene can be resolved to a registered natural protein.
        String legacyGene = stack.get(ModDataComponents.GENE.get());
        if (legacyGene == null || legacyGene.isBlank()) {
            return null;
        }
        ProteinDefinition internal = ProteinRegistry.internalOfGene(legacyGene);
        if (internal == null) {
            internal = ProteinRegistry.industrialForGene(legacyGene);
        }
        return internal == null ? null : ProteinData.of(internal.id(), "legacy_gene_component");
    }

    /** Gene id source of an RNA tube (for reverse transcription), or null. */
    public static String rnaGeneId(ItemStack stack) {
        RnaData data = rnaData(stack);
        if (data == null) {
            return null;
        }
        if (!data.sourceGeneId().isEmpty()) {
            return data.sourceGeneId();
        }
        RnaType type = RnaTypeRegistry.get(data.rnaTypeId());
        return type == null ? null : type.sourceGeneId();
    }

    public static boolean isEmptyTube(ItemStack stack) {
        SampleTubeKind kind = kindOf(stack);
        if (kind == null) {
            return false;
        }
        return !SampleTubeContent.hasRecognizedContent(kind, dnaData(stack), rnaData(stack), proteinData(stack));
    }

    /** Dynamic content classification of this exact stack (not a static item tag). */
    public static java.util.Set<String> dynamicTags(ItemStack stack) {
        SampleTubeKind kind = kindOf(stack);
        if (kind == null) {
            return java.util.Set.of();
        }
        return SampleTubeContent.tags(kind, dnaData(stack), rnaData(stack), proteinData(stack));
    }

    public static boolean hasDynamicTag(ItemStack stack, String tag) {
        SampleTubeKind kind = kindOf(stack);
        if (kind == null) {
            return false;
        }
        return SampleTubeContent.hasTag(kind, dnaData(stack), rnaData(stack), proteinData(stack), tag);
    }
}
