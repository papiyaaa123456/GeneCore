package com.genecore.api;

import com.genecore.foundation.ability.SpeciesAbilityAdapterSpec;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.phenotype.SpeciesAppearanceAdapterSpec;
import com.genecore.genecore.GeneticProfile;
import java.util.Map;
import java.util.Set;

/**
 * Stage 06 universal creature adapter. Adapters are modular: every method has a safe default so a
 * mechanical or custom creature can support only the capabilities it declares. Implementations are
 * typically registered through {@code AddonContext.registerCreatureAdapter(descriptor, adapter)} or
 * {@code GeneCoreApi.registerCreatureAdapter(descriptor, adapter)}; lifecycle, contribution tracking,
 * priority, replacement, disabling and cache invalidation are handled by the adapter registry.
 */
public interface CreatureAdapter {
    /** Stable namespaced adapter id, e.g. {@code addon:fox_adapter}. */
    String id();

    /** Primary species id served by this adapter, e.g. {@code addon:fox}. */
    String speciesId();

    /** Entity types served by this adapter; empty means the species' declared entity types apply. */
    default Set<String> entityTypeIds() {
        return Set.of();
    }

    /** Capability declarations (built-in or custom registered {@link CreatureCapability} ids). */
    default Set<String> capabilities() {
        return Set.of();
    }

    /** Explicit adapter ids this contribution replaces while active (disable restores them). */
    default Set<String> replacesAdapterIds() {
        return Set.of();
    }

    /** Optional Stage 02 ability adapter contract (null keeps the existing ability adapter). */
    default SpeciesAbilityAdapterSpec abilityAdapter() {
        return null;
    }

    /** Optional appearance adapter contract (null keeps the existing appearance adapter). */
    default SpeciesAppearanceAdapterSpec appearanceAdapter() {
        return null;
    }

    /** Generic species-scoped parameters merged into ability/adaptation queries. */
    default Map<String, String> parameters() {
        return Map.of();
    }

    /** Genes explicitly rejected for this species/adapter. */
    default Set<String> blockedGenes() {
        return Set.of();
    }

    /** Optional per-gene compatibility veto/additive rule (false denies; true does not bypass gene data). */
    default boolean acceptsGene(String speciesId, String geneId, GeneDefinition definition) {
        return true;
    }

    /** Default genes used when creating a profile for a creature without stored genes. */
    default Set<String> defaultGenes(String speciesId) {
        return Set.of();
    }

    /** Species-specific phenotype parameters exposed to extensions and diagnostics. */
    default Map<String, String> phenotypeParameters(String speciesId) {
        return Map.of();
    }

    /** Handles declared by this adapter (e.g. server-safe entity data bridge); documentation hook. */
    default Set<String> growthStages() {
        return Set.of("baby", "adult");
    }

    /** Reads the authoritative profile for a creature instance. */
    default GeneticProfile readGenetics(CreatureDataHandle handle) {
        return handle == null ? new GeneticProfile() : handle.profile();
    }

    /** Writes an independent copy of the profile through the data handle. */
    default void writeGenetics(CreatureDataHandle handle, GeneticProfile profile) {
        if (handle != null && profile != null) {
            handle.setProfile(profile.copy());
        }
    }

    /** Migrates legacy profile data before storage/sync (default no-op). */
    default GeneticProfile migrateGenetics(CreatureDataHandle handle, GeneticProfile profile) {
        return profile;
    }

    /** Whether server-side profile synchronization is allowed for this handle (client never decides). */
    default boolean allowsSync(CreatureDataHandle handle) {
        return handle != null && !handle.clientSide();
    }
}
