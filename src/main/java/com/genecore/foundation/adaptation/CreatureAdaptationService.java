package com.genecore.foundation.adaptation;

import com.genecore.api.CreatureCapabilities;
import com.genecore.api.CreatureCapability;
import com.genecore.api.CreatureCompatibilityResult;
import com.genecore.api.CreatureDataHandle;
import com.genecore.api.CreatureSpeciesSpec;
import com.genecore.foundation.phenotype.AbilitySpec;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.gene.Genome;
import com.genecore.foundation.phenotype.ResolvedPhenotype;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionService;
import com.genecore.foundation.phenotype.PhenotypeResolver;
import com.genecore.genecore.GeneCatalog;
import com.genecore.genecore.GeneticProfile;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Stage 06 unified creature adaptation facade. Runtime paths (gene compatibility, ability support,
 * appearance resolution, phenotype species identity, default genes and entity data handles) query
 * this service so addons can adapt vanilla, third-party or custom creatures without editing core
 * source or using reflection/Mixin.
 */
public final class CreatureAdaptationService {
    private CreatureAdaptationService() {
    }

    private static String safeId(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
    }

    /** Canonical species id for an entity type; runtime fallback keeps the raw entity type id. */
    public static String runtimeSpeciesId(String entityTypeId) {
        String raw = safeId(entityTypeId);
        if (raw.isEmpty()) {
            return "";
        }
        return CreatureSpeciesRegistry.resolveEntityType(raw).orElse(raw);
    }

    public static Optional<String> canonicalSpeciesId(String entityTypeId) {
        String raw = safeId(entityTypeId);
        if (raw.isEmpty()) {
            return Optional.empty();
        }
        return CreatureSpeciesRegistry.resolveEntityType(raw);
    }

    public static Optional<CreatureAdapterRegistry.ResolvedCreatureAdapter> resolveSpecies(String speciesId) {
        return Optional.ofNullable(CreatureAdapterRegistry.resolveBySpecies(speciesId));
    }

    public static Optional<CreatureAdapterRegistry.ResolvedCreatureAdapter> resolveEntity(String entityTypeId) {
        return Optional.ofNullable(CreatureAdapterRegistry.resolveByEntityType(entityTypeId));
    }

    public static Optional<CreatureAdapterRegistry.ResolvedCreatureAdapter> find(String speciesOrEntityId) {
        return CreatureAdapterRegistry.find(speciesOrEntityId);
    }

    public static Set<String> capabilities(String speciesOrEntityId) {
        CreatureAdapterRegistry.ResolvedCreatureAdapter resolved = findResolved(speciesOrEntityId);
        return resolved == null ? Set.of() : resolved.capabilities();
    }

    public static boolean supports(String speciesOrEntityId, CreatureCapability capability) {
        CreatureAdapterRegistry.ResolvedCreatureAdapter resolved = findResolved(speciesOrEntityId);
        return resolved != null && resolved.supports(capability);
    }

    public static boolean supports(String speciesOrEntityId, String capabilityId) {
        try {
            return supports(speciesOrEntityId, CreatureCapability.of(CreatureCapabilities.normalizeId(capabilityId)));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static CreatureAdapterRegistry.ResolvedCreatureAdapter findResolved(String speciesOrEntityId) {
        if (speciesOrEntityId == null || speciesOrEntityId.isBlank()) {
            return null;
        }
        CreatureAdapterRegistry.ResolvedCreatureAdapter resolved =
                CreatureAdapterRegistry.resolveBySpecies(speciesOrEntityId);
        if (resolved == null) {
            resolved = CreatureAdapterRegistry.resolveByEntityType(speciesOrEntityId);
        }
        return resolved;
    }

    public static Set<String> defaultGenes(String speciesOrEntityId) {
        String species = runtimeSpeciesId(speciesOrEntityId);
        if (species.isEmpty()) {
            return Set.of();
        }
        CreatureAdapterRegistry.ResolvedCreatureAdapter resolved = findResolved(species);
        if (resolved != null) {
            Set<String> fromAdapter = resolved.adapter().defaultGenes(resolved.speciesId());
            if (fromAdapter != null && !fromAdapter.isEmpty()) {
                return Set.copyOf(fromAdapter);
            }
            if (resolved.species() != null && !resolved.species().defaultGenes().isEmpty()) {
                return Set.copyOf(resolved.species().defaultGenes());
            }
        } else {
            CreatureSpeciesSpec spec = CreatureSpeciesRegistry.get(species);
            if (spec != null && !spec.defaultGenes().isEmpty()) {
                return Set.copyOf(spec.defaultGenes());
            }
        }
        LinkedHashSet<String> natural = new LinkedHashSet<>();
        for (var gene : GeneCatalog.naturalGenesOf(species)) {
            natural.add(gene.fullId());
        }
        return Collections.unmodifiableSet(natural);
    }

    /** Unified gene compatibility: gene declaration + species ancestry + adapter veto/override. */
    public static CreatureCompatibilityResult geneCompatibility(GeneDefinition definition,
            String speciesOrEntityId) {
        String geneId = definition == null ? "" : definition.id();
        Set<String> declared = definition == null ? Set.of() : definition.compatibleSpecies();
        return geneCompatibility(geneId, speciesOrEntityId, declared, definition);
    }

    public static CreatureCompatibilityResult geneCompatibility(String geneId, String speciesOrEntityId,
            Set<String> declaredCompatibleSpecies) {
        GeneDefinition definition = geneId == null || geneId.isBlank() ? null : GeneRegistry.get(geneId);
        return geneCompatibility(geneId, speciesOrEntityId, declaredCompatibleSpecies, definition);
    }

    private static CreatureCompatibilityResult geneCompatibility(String geneId, String speciesOrEntityId,
            Set<String> declaredCompatibleSpecies, GeneDefinition definition) {
        String raw = safeId(speciesOrEntityId);
        if (raw.isEmpty()) {
            return CreatureCompatibilityResult.deny("GENE_SPECIES_INCOMPATIBLE", "blank species id");
        }
        String canonical = runtimeSpeciesId(raw);
        LinkedHashSet<String> candidates = new LinkedHashSet<>(CreatureSpeciesRegistry.identityIds(canonical));
        candidates.add(raw);
        candidates.add(canonical);
        if (declaredCompatibleSpecies != null && !declaredCompatibleSpecies.isEmpty()) {
            boolean matched = false;
            for (String allowed : declaredCompatibleSpecies) {
                if (allowed != null && candidates.contains(allowed.trim().toLowerCase(Locale.ROOT))) {
                    matched = true;
                    break;
                }
            }
            if (!matched) {
                return CreatureCompatibilityResult.deny("GENE_SPECIES_INCOMPATIBLE",
                        "gene " + geneId + " is not compatible with " + canonical + " candidates=" + candidates);
            }
        }
        String normalizedGene = normalizeGene(geneId, definition);
        String rejection = CreatureAdapterRegistry.geneAdapterRejection(canonical, normalizedGene, definition);
        if (!rejection.isEmpty()) {
            return CreatureCompatibilityResult.deny("ADAPTER_GENE_REJECTED", rejection);
        }
        return CreatureCompatibilityResult.allow();
    }

    private static String normalizeGene(String geneId, GeneDefinition definition) {
        if (definition != null) {
            return definition.id();
        }
        if (geneId == null || geneId.isBlank()) {
            return "";
        }
        try {
            return GeneDefinition.normalize(geneId);
        } catch (RuntimeException ex) {
            return geneId.trim().toLowerCase(Locale.ROOT);
        }
    }

    /** Ability capability + optional Stage 06 ability adapter support check. */
    public static CreatureCompatibilityResult abilitySupport(String speciesOrEntityId, String abilityId) {
        String raw = safeId(speciesOrEntityId);
        if (raw.isEmpty()) {
            return CreatureCompatibilityResult.allow();
        }
        String canonical = runtimeSpeciesId(raw);
        CreatureAdapterRegistry.ResolvedCreatureAdapter resolved = findResolved(canonical);
        if (resolved == null) {
            return CreatureCompatibilityResult.allow();
        }
        if (!resolved.supports(CreatureCapabilities.ABILITY)) {
            return CreatureCompatibilityResult.deny("CREATURE_ABILITY_UNSUPPORTED",
                    "creature adapter for " + canonical + " does not declare " + CreatureCapabilities.ABILITY.id());
        }
        var abilityAdapter = resolved.abilityAdapter();
        if (abilityAdapter != null) {
            String ability = safeId(abilityId);
            if (abilityAdapter.blockedAbilities().contains(ability)) {
                return CreatureCompatibilityResult.deny("CREATURE_ABILITY_BLOCKED",
                        "creature adapter blocks ability " + ability + " on " + canonical);
            }
            if (!abilityAdapter.supportedAbilities().isEmpty()
                    && !abilityAdapter.supportedAbilities().contains(ability)) {
                return CreatureCompatibilityResult.deny("CREATURE_ABILITY_NOT_SUPPORTED",
                        "creature adapter does not list ability " + ability + " for " + canonical);
            }
        }
        return CreatureCompatibilityResult.allow();
    }

    public static Map<String, String> abilityParameters(String speciesId) {
        CreatureAdapterRegistry.ResolvedCreatureAdapter resolved = findResolved(speciesId);
        return resolved == null ? Map.of() : resolved.parameters();
    }

    public static Map<String, String> phenotypeParameters(String speciesId) {
        CreatureAdapterRegistry.ResolvedCreatureAdapter resolved = findResolved(speciesId);
        return resolved == null ? Map.of() : resolved.phenotypeParameters();
    }

    public static void applyAbilityParameters(Map<String, String> target, String speciesId, String abilityId,
            AbilitySpec spec) {
        if (target == null) {
            return;
        }
        String ability = safeId(abilityId);
        Map<String, String> parameters = abilityParameters(speciesId);
        if (parameters.isEmpty()) {
            return;
        }
        for (String key : new ArrayList<>(target.keySet())) {
            String normalized = safeId(key);
            String scoped = parameters.get(ability + "." + normalized);
            if (scoped != null) {
                target.put(key, scoped);
                continue;
            }
            String generic = parameters.get(normalized);
            if (generic != null) {
                target.put(key, generic);
            }
        }
    }

    public static GeneticProfile readGenetics(CreatureDataHandle handle) {
        if (handle == null) {
            return new GeneticProfile();
        }
        CreatureAdapterRegistry.ResolvedCreatureAdapter resolved = adapterForHandle(handle);
        if (resolved == null) {
            return handle.profile() == null ? new GeneticProfile() : handle.profile();
        }
        GeneticProfile profile = resolved.adapter().readGenetics(handle);
        return profile == null ? new GeneticProfile() : profile;
    }

    public static boolean writeGenetics(CreatureDataHandle handle, GeneticProfile profile) {
        if (handle == null || profile == null) {
            return false;
        }
        CreatureAdapterRegistry.ResolvedCreatureAdapter resolved = adapterForHandle(handle);
        if (resolved == null) {
            handle.setProfile(profile.copy());
            return true;
        }
        GeneticProfile migrated = resolved.adapter().migrateGenetics(handle, profile);
        resolved.adapter().writeGenetics(handle, migrated == null ? profile : migrated);
        return true;
    }

    /** Server-authoritative sync: client side handles are never allowed to request sync. */
    public static boolean syncGenetics(CreatureDataHandle handle) {
        if (handle == null || handle.clientSide()) {
            return false;
        }
        CreatureAdapterRegistry.ResolvedCreatureAdapter resolved = adapterForHandle(handle);
        if (resolved == null) {
            handle.requestSync();
            return true;
        }
        if (!resolved.adapter().allowsSync(handle)) {
            return false;
        }
        handle.requestSync();
        return true;
    }

    private static CreatureAdapterRegistry.ResolvedCreatureAdapter adapterForHandle(CreatureDataHandle handle) {
        CreatureAdapterRegistry.ResolvedCreatureAdapter resolved =
                CreatureAdapterRegistry.resolveByEntityType(handle.entityTypeId());
        if (resolved == null) {
            resolved = CreatureAdapterRegistry.resolveBySpecies(handle.speciesId());
        }
        return resolved;
    }

    /** Resolves the shared phenotype path using the canonical Stage 06 species id. */
    public static ResolvedPhenotype resolvePhenotype(String speciesOrEntityId, Genome genome) {
        String species = runtimeSpeciesId(speciesOrEntityId);
        ExpressionInput input = ExpressionInput.of(species, genome, "adult", 1.0f);
        return PhenotypeResolver.resolve(input, ExpressionService.evaluate(input));
    }
}
