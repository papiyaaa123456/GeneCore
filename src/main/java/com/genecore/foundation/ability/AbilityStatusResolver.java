package com.genecore.foundation.ability;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.phenotype.AbilityRegistry;
import com.genecore.foundation.phenotype.AbilitySpec;
import com.genecore.foundation.phenotype.ResolvedAbility;
import com.genecore.foundation.phenotype.ResolvedPhenotype;

/**
 * Pure diagnostic/status resolver shared by the runtime API, client display and unit tests.
 * It distinguishes: no gene (NO_GENE), gene present but not expressed (NOT_EXPRESSED /
 * GENE_SUPPRESSED), species-incompatible (UNSUPPORTED), declared-only (DECLARED_ONLY), disabled or
 * cancelled (DISABLED), missing/failed executor (FAILED) and ready (IMPLEMENTED).
 */
public final class AbilityStatusResolver {
    public record Query(String speciesId, Set<String> genotypeGeneIds, ResolvedPhenotype phenotype,
            String abilityId, boolean runtimeDisabled, String failureCode, String failureMessage) {
        public Query {
            speciesId = speciesId == null ? "" : speciesId.trim().toLowerCase(Locale.ROOT);
            genotypeGeneIds = genotypeGeneIds == null ? Set.of() : Set.copyOf(genotypeGeneIds);
            abilityId = AbilityExecutionRegistry.normalizeAbilityId(abilityId);
            failureCode = failureCode == null ? "" : failureCode;
            failureMessage = failureMessage == null ? "" : failureMessage;
        }
    }

    private AbilityStatusResolver() {
    }

    /** Whether a registered ability is genuinely backed by an executor and not cancelled. */
    public static boolean isImplemented(String abilityId) {
        String id = AbilityExecutionRegistry.normalizeAbilityId(abilityId);
        AbilitySpec spec = AbilityRegistry.get(id);
        if (spec == null || !spec.executable()) {
            return false;
        }
        AbilityExecutionRegistry.Binding binding = AbilityExecutionRegistry.effectiveBinding(id);
        if (binding != null) {
            if (binding.kind() == AbilityExecutionRegistry.BindingKind.CANCEL) {
                return false;
            }
            return binding.executor() != null || AbilityExecutionRegistry.contains(binding.executorId());
        }
        return AbilityExecutionRegistry.hasAvailableExecutor(id, spec.executorId());
    }

    public static AbilityStatus resolve(Query query) {
        if (query == null) {
            return new AbilityStatus("", AbilityState.REGISTERED, false, false, "", "NO_QUERY", "", List.of());
        }
        String id = query.abilityId();
        AbilitySpec spec = AbilityRegistry.get(id);
        ResolvedPhenotype phenotype = query.phenotype();
        ResolvedAbility resolved = phenotype == null ? null : phenotype.ability(id);
        boolean expressed = resolved != null && resolved.expressed();

        Set<String> granting = new LinkedHashSet<>();
        for (String gene : AbilityGeneIndex.grantingGenes(id)) {
            granting.add(normalizeGene(gene));
        }
        Set<String> genotype = new LinkedHashSet<>();
        for (String gene : query.genotypeGeneIds()) {
            genotype.add(normalizeGene(gene));
        }
        boolean hasGene = false;
        for (String gene : granting) {
            if (genotype.contains(gene)) {
                hasGene = true;
                break;
            }
        }
        if (!hasGene && resolved != null && !resolved.sources().isEmpty()) {
            for (String source : resolved.sources()) {
                if (genotype.isEmpty() || genotype.contains(normalizeGene(source))) {
                    hasGene = true;
                    break;
                }
            }
        }
        if (hasGene && granting.isEmpty()) {
            granting.addAll(genotype);
        }

        List<String> sources = new ArrayList<>();
        if (resolved != null && !resolved.sources().isEmpty()) {
            sources.addAll(resolved.sources());
        } else {
            for (String gene : granting) {
                if (genotype.contains(gene)) {
                    sources.add(gene);
                }
            }
        }
        String executorId = resolved != null && !resolved.executorId().isEmpty()
                ? resolved.executorId() : (spec == null ? "" : spec.executorId());

        if (spec == null) {
            if (expressed || hasGene) {
                return new AbilityStatus(id, AbilityState.FAILED, expressed, false, executorId,
                        "ABILITY_UNREGISTERED", "ability is not registered in AbilityRegistry", sources);
            }
            return new AbilityStatus(id, AbilityState.REGISTERED, false, false, "", "NO_GENE",
                    "ability is not granted by any gene of this entity", sources);
        }
        if (!hasGene && !expressed) {
            return new AbilityStatus(id, AbilityState.REGISTERED, false, false, executorId, "NO_GENE",
                    "entity genotype contains no gene granting " + id, sources);
        }
        if (query.runtimeDisabled()) {
            return new AbilityStatus(id, AbilityState.DISABLED, expressed, false, executorId,
                    "ABILITY_DISABLED", "ability is globally disabled at runtime", sources);
        }
        AbilityExecutionRegistry.Binding binding = AbilityExecutionRegistry.effectiveBinding(id);
        if (binding != null && binding.kind() == AbilityExecutionRegistry.BindingKind.CANCEL) {
            return new AbilityStatus(id, AbilityState.DISABLED, expressed, false, executorId, "ABILITY_CANCELLED",
                    binding.reason().isEmpty() ? "ability execution was cancelled by an override" : binding.reason(),
                    sources);
        }
        if (binding != null && binding.kind() == AbilityExecutionRegistry.BindingKind.REPLACE
                && binding.executor() == null && !AbilityExecutionRegistry.contains(binding.executorId())) {
            return new AbilityStatus(id, AbilityState.FAILED, expressed, false, binding.executorId(),
                    "ABILITY_OVERRIDE_EXECUTOR_MISSING", "override executor is not registered", sources);
        }
        SpeciesAbilityAdapterRegistry.SupportResult support = SpeciesAbilityAdapterRegistry.checkSupport(
                query.speciesId(), id, sources);
        if (!support.supported()) {
            return new AbilityStatus(id, AbilityState.UNSUPPORTED, expressed, false, executorId,
                    support.code(), support.detail(), sources);
        }
        if (!expressed) {
            if (phenotype != null) {
                for (String gene : granting) {
                    if (genotype.contains(gene) && phenotype.hasSuppressedGene(gene)) {
                        return new AbilityStatus(id, AbilityState.REGISTERED, false, false, executorId,
                                "GENE_SUPPRESSED", "source gene " + gene + " is suppressed by a conflict", sources);
                    }
                }
            }
            return new AbilityStatus(id, AbilityState.REGISTERED, false, false, executorId, "NOT_EXPRESSED",
                    "gene is present but the ability is not expressed in the resolved phenotype", sources);
        }
        if (!spec.executable()) {
            return new AbilityStatus(id, AbilityState.DECLARED_ONLY, true, false, "", "ABILITY_NOT_EXECUTABLE",
                    "ability is declared without a runtime executor", sources);
        }
        if (resolved == null || !resolved.executedByExecutor()) {
            String diagnostic = resolved == null ? "" : resolved.diagnostic();
            if ("ABILITY_CANCELLED".equals(diagnostic)) {
                return new AbilityStatus(id, AbilityState.DISABLED, true, false, executorId, diagnostic,
                        "ability was cancelled by an override", sources);
            }
            String code = diagnostic.isBlank() ? "ABILITY_EXECUTOR_MISSING" : diagnostic;
            return new AbilityStatus(id, AbilityState.FAILED, true, false, executorId, code,
                    "resolved ability has no usable runtime executor", sources);
        }
        if (!query.failureCode().isBlank()) {
            return new AbilityStatus(id, AbilityState.FAILED, true, resolved.executable(), resolved.executorId(),
                    query.failureCode(), query.failureMessage(), sources);
        }
        return new AbilityStatus(id, AbilityState.IMPLEMENTED, true, resolved.executable(), resolved.executorId(),
                "READY", "executor ready", sources);
    }

    private static String normalizeGene(String geneId) {
        return GeneDefinition.normalize(geneId == null ? "" : geneId.trim().toLowerCase(Locale.ROOT));
    }

    /** Convenience for callers that only have a resolved phenotype and species id. */
    public static AbilityStatus resolve(ResolvedPhenotype phenotype, String speciesId, String abilityId) {
        Set<String> genes = new LinkedHashSet<>();
        if (phenotype != null) {
            genes.addAll(phenotype.activeGenes());
            genes.addAll(phenotype.suppressedGenes());
        }
        return resolve(new Query(speciesId, genes, phenotype, abilityId, false, "", ""));
    }
}
