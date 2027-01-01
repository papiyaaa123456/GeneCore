package com.genecore.foundation.gene;

import java.util.ArrayList;
import java.util.List;

import com.genecore.foundation.core.EnvironmentRequirement;
import com.genecore.foundation.core.GeneEffect;
import com.genecore.foundation.core.ProductionCapability;

/**
 * Extended, immutable metadata of a gene: everything the foundation needs beyond the legacy
 * registry columns (base expression effects, appearance, production capabilities and
 * environment needs). The runtime organ system was removed in v1.0 P2.
 *
 * <p>Instances are built with fluent copy methods; every existing gene gets an explicit metadata
 * instance in {@code GeneCatalog}. Future genes only need a definition - no engine change.</p>
 */
public record GeneMetadata(
        boolean mutationCandidate,
        List<GeneEffect> effects,
        List<String> appearanceTraits,
        List<ProductionCapability> production,
        List<EnvironmentRequirement> environment) {

    public static final GeneMetadata DEFAULT = new GeneMetadata(
            false, List.of(), List.of(), List.of(), List.of());

    public GeneMetadata {
        effects = effects == null ? List.of() : List.copyOf(effects);
        appearanceTraits = appearanceTraits == null ? List.of() : List.copyOf(appearanceTraits);
        production = production == null ? List.of() : List.copyOf(production);
        environment = environment == null ? List.of() : List.copyOf(environment);
    }

    public static GeneMetadata of() {
        return DEFAULT;
    }

    public GeneMetadata asMutationCandidate() {
        return new GeneMetadata(true, this.effects, this.appearanceTraits, this.production, this.environment);
    }

    public GeneMetadata effect(GeneEffect effect) {
        List<GeneEffect> next = new ArrayList<>(this.effects);
        next.add(effect);
        return new GeneMetadata(this.mutationCandidate, next, this.appearanceTraits, this.production, this.environment);
    }

    public GeneMetadata effect(String kind, String target, float amount, String note) {
        return this.effect(GeneEffect.of(kind, target, amount, note));
    }

    public GeneMetadata ability(String abilityId) {
        return this.effect(GeneEffect.ability(abilityId));
    }

    public GeneMetadata appearance(String trait) {
        List<String> next = new ArrayList<>(this.appearanceTraits);
        next.add(trait);
        return new GeneMetadata(this.mutationCandidate, this.effects, next, this.production, this.environment);
    }

    public GeneMetadata production(ProductionCapability capability) {
        List<ProductionCapability> next = new ArrayList<>(this.production);
        next.add(capability);
        return new GeneMetadata(this.mutationCandidate, this.effects, this.appearanceTraits, next, this.environment);
    }

    public GeneMetadata production(String capabilityId, String proteinId, String outputItemId, int outputCount,
            int cycleTicks, int nutrientCost, String environmentRequirementId) {
        return this.production(new ProductionCapability(capabilityId, "", proteinId, outputItemId, outputCount,
                cycleTicks, nutrientCost, environmentRequirementId));
    }

    public GeneMetadata environment(EnvironmentRequirement requirement) {
        List<EnvironmentRequirement> next = new ArrayList<>(this.environment);
        next.add(requirement);
        return new GeneMetadata(this.mutationCandidate, this.effects, this.appearanceTraits, this.production, next);
    }

    public boolean hasAppearance() {
        return !this.appearanceTraits.isEmpty();
    }

    public boolean hasFunction() {
        return !this.effects.isEmpty() || !this.production.isEmpty() || !this.environment.isEmpty();
    }

    public GenePhenotypeClass phenotypeClass() {
        return GenePhenotypeClass.of(this);
    }
}
