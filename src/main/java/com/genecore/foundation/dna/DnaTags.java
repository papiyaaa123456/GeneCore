package com.genecore.foundation.dna;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.genecore.foundation.core.GeneCategory;
import com.genecore.foundation.core.GeneEffect;
import com.genecore.foundation.core.ProductionCapability;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;

/**
 * Stage 21 DNA classification tags. Tags are derived from the registered gene definitions (never
 * the other way round) and are only used for classification, recipe/query matching and display.
 * Gameplay effects always come from gene ids + their definitions. Multiple tags per gene and
 * multiple genes per tag are supported.
 */
public final class DnaTags {
    public static final String PHOTOTROPHIC = "genecore:dna/phototrophic";
    public static final String CRYSTALLIZATION = "genecore:dna/crystallization";
    public static final String BIOLUMINESCENCE = "genecore:dna/bioluminescence";
    public static final String METABOLISM = "genecore:dna/metabolism";
    public static final String STRUCTURE = "genecore:dna/structure";
    public static final String REPRODUCTION = "genecore:dna/reproduction";

    public static final List<String> ALL = List.of(
            PHOTOTROPHIC, CRYSTALLIZATION, BIOLUMINESCENCE, METABOLISM, STRUCTURE, REPRODUCTION);

    private DnaTags() {
    }

    public static boolean isKnownTag(String tag) {
        return tag != null && ALL.contains(tag.trim().toLowerCase(Locale.ROOT));
    }

    public static Set<String> tagsForGene(String geneId) {
        GeneDefinition definition = GeneRegistry.get(geneId);
        if (definition == null) {
            return Set.of();
        }
        Set<String> tags = new LinkedHashSet<>();
        String id = definition.id();
        StringBuilder tokens = new StringBuilder(id).append(' ');
        if (definition.category() == GeneCategory.METABOLIC) {
            tags.add(METABOLISM);
        }
        for (GeneEffect effect : definition.effects()) {
            tokens.append(effect.target()).append(' ').append(effect.note()).append(' ');
            if (effect.kind() == GeneEffect.Kind.METABOLISM) {
                tags.add(METABOLISM);
            }
            if (effect.kind() == GeneEffect.Kind.ABILITY && isReproductionAbility(effect.target())) {
                tags.add(REPRODUCTION);
            }
        }
        for (String trait : definition.appearanceTraits()) {
            tokens.append(trait).append(' ');
            tags.add(STRUCTURE);
        }
        for (ProductionCapability capability : definition.productionCapabilities()) {
            tokens.append(capability.id()).append(' ').append(capability.proteinId()).append(' ');
            if (containsAny(capability.id(), "crystal") || containsAny(capability.proteinId(), "crystal")) {
                tags.add(CRYSTALLIZATION);
            }
            if (containsAny(capability.proteinId(), "photo", "lumin", "fluoresc")) {
                tags.add(BIOLUMINESCENCE);
            }
            if (containsAny(capability.id(), "photo", "lumin", "fluoresc")) {
                tags.add(BIOLUMINESCENCE);
            }
            if (containsAny(capability.id(), "photosynth", "phototroph")
                    || containsAny(capability.proteinId(), "photosynth", "phototroph")) {
                tags.add(PHOTOTROPHIC);
            }
        }
        String all = tokens.toString().toLowerCase(Locale.ROOT);
        if (all.contains("crystal")) {
            tags.add(CRYSTALLIZATION);
        }
        if (all.contains("lumin") || all.contains("biolum") || all.contains("fluoresc") || all.contains("glow")) {
            tags.add(BIOLUMINESCENCE);
        }
        if (all.contains("photosynth") || all.contains("phototroph")) {
            tags.add(PHOTOTROPHIC);
        }
        if (all.contains("lay_egg") || all.contains("milk") || all.contains("wool") || all.contains("breed")) {
            tags.add(REPRODUCTION);
        }
        return Collections.unmodifiableSet(tags);
    }

    public static Set<String> tagsOf(DnaData data) {
        if (data == null || data.isEmpty()) {
            return Set.of();
        }
        Set<String> tags = new LinkedHashSet<>();
        for (String geneId : data.geneIds()) {
            tags.addAll(tagsForGene(geneId));
        }
        return Collections.unmodifiableSet(tags);
    }

    public static boolean hasTag(DnaData data, String tag) {
        return tag != null && tagsOf(data).contains(tag.trim().toLowerCase(Locale.ROOT));
    }

    public static boolean geneHasTag(String geneId, String tag) {
        return tag != null && tagsForGene(geneId).contains(tag.trim().toLowerCase(Locale.ROOT));
    }

    private static boolean isReproductionAbility(String target) {
        if (target == null) {
            return false;
        }
        String key = target.toLowerCase(Locale.ROOT);
        return key.contains("lay_egg") || key.contains("milk") || key.contains("wool") || key.contains("breed");
    }

    private static boolean containsAny(String value, String... needles) {
        if (value == null) {
            return false;
        }
        String lower = value.toLowerCase(Locale.ROOT);
        for (String needle : needles) {
            if (lower.contains(needle)) {
                return true;
            }
        }
        return false;
    }
}
