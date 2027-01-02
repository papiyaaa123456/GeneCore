package com.genecore.foundation.expression;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.genecore.foundation.biology.MetabolismProfile;
import com.genecore.foundation.biology.ProteinAmount;
import com.genecore.foundation.core.EnvironmentRequirement;
import com.genecore.foundation.core.FoundationVersion;
import com.genecore.foundation.core.ProductionCapability;

/**
 * Unified, immutable result of one gene expression evaluation:
 * DNA genome -> expression decision -> temporary RNA -> functional proteins -> abilities ->
 * appearance -> production capability -> environment needs.
 *
 * <p>The result is always derived from raw genetic data and can be rebuilt at any time (the cache
 * is never the only source of truth). It is not part of the persisted genome.</p>
 *
 * @param evaluationId globally monotonic id of the computation (cache hits reuse the same id)
 */
public record ExpressionResult(
        int schemaVersion,
        long evaluationId,
        int expressionVersion,
        String inputFingerprint,
        Set<String> activeGenes,
        List<String> abilities,
        AppearanceProfile appearance,
        List<ProductionCapability> productionCapabilities,
        List<EnvironmentRequirement> environmentNeeds,
        MetabolismProfile metabolism,
        List<ProteinAmount> proteins,
        List<String> suppressedGenes) {

    public ExpressionResult {
        schemaVersion = schemaVersion <= 0 ? FoundationVersion.EXPRESSION_SCHEMA : schemaVersion;
        inputFingerprint = inputFingerprint == null ? "" : inputFingerprint;
        activeGenes = activeGenes == null || activeGenes.isEmpty()
                ? Collections.emptySet()
                : Collections.unmodifiableSet(new LinkedHashSet<>(activeGenes));
        abilities = abilities == null ? List.of() : List.copyOf(abilities);
        appearance = appearance == null ? AppearanceProfile.EMPTY : appearance;
        productionCapabilities = productionCapabilities == null ? List.of() : List.copyOf(productionCapabilities);
        environmentNeeds = environmentNeeds == null ? List.of() : List.copyOf(environmentNeeds);
        metabolism = metabolism == null ? MetabolismProfile.BASE : metabolism;
        proteins = proteins == null ? List.of() : List.copyOf(proteins);
        suppressedGenes = suppressedGenes == null ? List.of() : List.copyOf(suppressedGenes);
    }

    public boolean hasGene(String geneId) {
        return geneId != null && this.activeGenes.contains(geneId);
    }

    /** Empty expression result used as a safe null fallback by downstream resolvers. */
    public static ExpressionResult empty() {
        return new ExpressionResult(FoundationVersion.EXPRESSION_SCHEMA, 0L, 0, "", Set.of(), List.of(),
                AppearanceProfile.EMPTY, List.of(), List.of(), MetabolismProfile.BASE, List.of(), List.of());
    }

    public boolean hasAbility(String abilityId) {
        return abilityId != null && this.abilities.contains(abilityId);
    }

    public boolean hasTrait(String trait) {
        return this.appearance.has(trait);
    }

    public int activeCount() {
        return this.activeGenes.size();
    }

    /**
     * The production line the chamber settles: the first capability granted by the expressed
     * genes (genome allele order), or null when the animal has no production gene at all.
     */
    public ProductionCapability primaryProductionCapability() {
        return this.productionCapabilities.isEmpty() ? null : this.productionCapabilities.get(0);
    }

    public ProductionCapability capability(String capabilityId) {
        if (capabilityId == null) {
            return null;
        }
        for (ProductionCapability capability : this.productionCapabilities) {
            if (capability.id().equals(capabilityId)) {
                return capability;
            }
        }
        return null;
    }

    /** First production capability whose output item matches, or null. */
    public ProductionCapability capabilityForItem(String itemId) {
        if (itemId == null) {
            return null;
        }
        for (ProductionCapability capability : this.productionCapabilities) {
            if (capability.outputItemId().equals(itemId)) {
                return capability;
            }
        }
        return null;
    }
}
