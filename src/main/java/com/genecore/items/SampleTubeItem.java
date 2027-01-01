package com.genecore.items;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.genecore.foundation.biology.ProteinData;
import com.genecore.foundation.biology.ProteinDefinition;
import com.genecore.foundation.biology.ProteinRegistry;
import com.genecore.foundation.biology.RnaData;
import com.genecore.foundation.biology.RnaType;
import com.genecore.foundation.biology.RnaTypeRegistry;
import com.genecore.foundation.biology.SampleTubeKind;
import com.genecore.foundation.dna.DnaData;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GenePhenotypeClass;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * Shared sample-tube container item class used by three fixed item registrations:
 * {@code genecore:dna_sample_tube}, {@code genecore:rna_sample_tube} and
 * {@code genecore:protein_sample_tube}. Each item only reads its own data component; no per-gene
 * item is registered and the tooltip is built entirely from live payload data.
 */
public class SampleTubeItem extends Item {
    private static final int MAX_GENES_SHOWN = 8;

    private final SampleTubeKind kind;

    public SampleTubeItem(SampleTubeKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    public SampleTubeKind kind() {
        return this.kind;
    }

    public boolean acceptsPayloadOf(SampleTubeKind payloadKind) {
        return this.kind == payloadKind;
    }

    @Override
    public Component getName(ItemStack stack) {
        if (this.kind == SampleTubeKind.RNA) {
            RnaData data = SampleTubeStacks.rnaData(stack);
            if (data != null) {
                return Component.translatable("tooltip.genecore.rna.name", rnaDisplayName(data));
            }
            return super.getName(stack);
        }
        if (this.kind == SampleTubeKind.PROTEIN) {
            ProteinData data = SampleTubeStacks.proteinData(stack);
            if (data != null) {
                return Component.translatable("tooltip.genecore.protein.name", proteinName(data.proteinId()));
            }
            return super.getName(stack);
        }
        DnaData data = SampleTubeStacks.dnaData(stack);
        if (data == null || data.isEmpty()) {
            return super.getName(stack);
        }
        return switch (data.type()) {
            case SINGLE_GENE -> Component.translatable("tooltip.genecore.dna.name.single",
                    geneName(data.geneIds().get(0)));
            case MULTI_GENE -> Component.translatable("tooltip.genecore.dna.name.multi", data.distinctGenes());
            case COMPLETE_GENOME -> Component.translatable("tooltip.genecore.dna.name.complete_genome");
        };
    }

    private static Component rnaDisplayName(RnaData data) {
        if (!data.proteinId().isBlank()) {
            return proteinName(data.proteinId());
        }
        RnaType type = RnaTypeRegistry.get(data.rnaTypeId());
        return Component.literal(type == null ? data.rnaTypeId() : type.id());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        if (SampleTubeStacks.isEmptyTube(stack)) {
            tooltip.add(Component.translatable(this.kind.emptyTooltipKey()).withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        switch (this.kind) {
            case DNA -> appendDnaTooltip(stack, tooltip);
            case RNA -> appendRnaTooltip(stack, tooltip);
            case PROTEIN -> appendProteinTooltip(stack, tooltip);
        }
    }

    private void appendDnaTooltip(ItemStack stack, List<Component> tooltip) {
        DnaData data = SampleTubeStacks.dnaData(stack);
        if (data == null || data.isEmpty()) {
            tooltip.add(Component.translatable(this.kind.emptyTooltipKey()).withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        tooltip.add(Component.translatable("tooltip.genecore.dna.type_line",
                typeName(data)).withStyle(ChatFormatting.AQUA));
        if (data.hasSourceSpecies()) {
            tooltip.add(Component.translatable("tooltip.genecore.dna.source_species",
                    GeneCoreStacks.speciesName(data.sourceSpecies())).withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("tooltip.genecore.dna.contains").withStyle(ChatFormatting.GRAY));
        int shown = 0;
        for (Map.Entry<String, Integer> entry : data.geneCounts().entrySet()) {
            if (shown++ >= MAX_GENES_SHOWN) {
                tooltip.add(Component.translatable("tooltip.genecore.dna.more",
                        data.distinctGenes() - MAX_GENES_SHOWN).withStyle(ChatFormatting.DARK_GRAY));
                break;
            }
            tooltip.add(Component.translatable("tooltip.genecore.dna.gene_count",
                    geneName(entry.getKey()), entry.getValue()).withStyle(ChatFormatting.GRAY));
        }
    }

    private static Component typeName(DnaData data) {
        String key = switch (data.type()) {
            case SINGLE_GENE -> "tooltip.genecore.dna.type.single_gene";
            case MULTI_GENE -> "tooltip.genecore.dna.type.multi_gene";
            case COMPLETE_GENOME -> "tooltip.genecore.dna.type.complete_genome";
        };
        Component base = Component.translatable(key);
        Component scope = scopeLabel(data);
        return scope == null ? base
                : Component.translatable("tooltip.genecore.dna.type_with_class", base, scope);
    }

    /**
     * First-line phenotype scope suffix: single-scope genomes show that scope; genomes mixing
     * appearance-only/function-only/both genes show the mixed label.
     */
    private static Component scopeLabel(DnaData data) {
        Set<GenePhenotypeClass> classes = new LinkedHashSet<>();
        for (String geneId : data.geneCounts().keySet()) {
            GeneDefinition definition = GeneRegistry.get(geneId);
            if (definition != null) {
                classes.add(definition.phenotypeClass());
            }
        }
        if (classes.isEmpty()) {
            return null;
        }
        if (classes.size() == 1) {
            return Component.translatable(classes.iterator().next().labelKey());
        }
        return Component.translatable("tooltip.genecore.gene.class.mixed");
    }

    private void appendRnaTooltip(ItemStack stack, List<Component> tooltip) {
        RnaData data = SampleTubeStacks.rnaData(stack);
        if (data == null) {
            tooltip.add(Component.translatable(this.kind.emptyTooltipKey()).withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        tooltip.add(Component.translatable("tooltip.genecore.sample_tube.transcription_info")
                .withStyle(ChatFormatting.GREEN));
        Component rnaName = rnaDisplayName(data);
        tooltip.add(Component.translatable("tooltip.genecore.sample_tube.rna_type",
                rnaName).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.genecore.sample_tube.source_gene",
                geneName(data.sourceGeneId())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.genecore.sample_tube.target_protein",
                proteinName(data.proteinId())).withStyle(ChatFormatting.GRAY));
        if (!data.valid()) {
            tooltip.add(Component.translatable("tooltip.genecore.sample_tube.rna_inactive")
                    .withStyle(ChatFormatting.RED));
        }
    }

    private void appendProteinTooltip(ItemStack stack, List<Component> tooltip) {
        ProteinData data = SampleTubeStacks.proteinData(stack);
        if (data == null) {
            tooltip.add(Component.translatable(this.kind.emptyTooltipKey()).withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        ProteinDefinition definition = ProteinRegistry.get(data.proteinId());
        tooltip.add(Component.translatable("tooltip.genecore.sample_tube.protein_info")
                .withStyle(ChatFormatting.GOLD));
        if (definition != null) {
            tooltip.add(Component.translatable("tooltip.genecore.sample_tube.protein_name",
                    proteinName(definition.id())).withStyle(ChatFormatting.WHITE));
            if (!definition.sourceGene().isEmpty()) {
                tooltip.add(Component.translatable("tooltip.genecore.sample_tube.source_gene",
                        geneName(definition.sourceGene())).withStyle(ChatFormatting.GRAY));
            }
            if (!definition.organRole().isEmpty()) {
                tooltip.add(Component.translatable("tooltip.genecore.sample_tube.function_role",
                        definition.organRole()).withStyle(ChatFormatting.GRAY));
            }
            if (!definition.abilityId().isEmpty()) {
                tooltip.add(Component.translatable("tooltip.genecore.sample_tube.function_ability",
                        definition.abilityId()).withStyle(ChatFormatting.GRAY));
            }
            if (definition.isIndustrial()) {
                tooltip.add(Component.translatable("tooltip.genecore.sample_tube.function_industrial")
                        .withStyle(ChatFormatting.GRAY));
            }
        } else {
            tooltip.add(Component.translatable("tooltip.genecore.sample_tube.unknown_protein")
                    .withStyle(ChatFormatting.RED));
        }
    }

    private static Component geneName(String geneId) {
        Gene gene = GeneCatalog.get(geneId);
        if (gene != null) {
            return Component.translatable(gene.nameKey());
        }
        if (geneId == null || geneId.isBlank()) {
            return Component.translatable("tooltip.genecore.sample_tube.unknown_gene");
        }
        return Component.literal(geneId);
    }

    private static Component proteinName(String proteinId) {
        if (proteinId == null || proteinId.isBlank()) {
            return Component.translatable("tooltip.genecore.sample_tube.unknown_protein");
        }
        ProteinDefinition definition = ProteinRegistry.get(proteinId);
        if (definition != null) {
            return Component.translatable("protein.genecore." + definition.id());
        }
        return Component.literal(proteinId);
    }
}
