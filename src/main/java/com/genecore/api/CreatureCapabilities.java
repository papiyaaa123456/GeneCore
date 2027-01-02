package com.genecore.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Built-in Stage 06 creature capability ids. This is a facade of open {@link CreatureCapability}
 * values (not an enum); addons register additional capability ids through
 * {@code com.genecore.foundation.adaptation.CreatureCapabilityRegistry}.
 */
public final class CreatureCapabilities {
    public static final CreatureCapability GENETICS = CreatureCapability.of("genecore:genetics");
    public static final CreatureCapability INHERITANCE = CreatureCapability.of("genecore:inheritance");
    public static final CreatureCapability MUTATION = CreatureCapability.of("genecore:mutation");
    public static final CreatureCapability PHENOTYPE = CreatureCapability.of("genecore:phenotype");
    public static final CreatureCapability APPEARANCE = CreatureCapability.of("genecore:appearance");
    public static final CreatureCapability ABILITY = CreatureCapability.of("genecore:ability");
    public static final CreatureCapability BEHAVIOR = CreatureCapability.of("genecore:behavior");
    public static final CreatureCapability BREEDING = CreatureCapability.of("genecore:breeding");
    public static final CreatureCapability GROWTH = CreatureCapability.of("genecore:growth");
    public static final CreatureCapability ATTRIBUTE_MODIFICATION = CreatureCapability.of("genecore:attribute_modification");
    public static final CreatureCapability ENVIRONMENT_ADAPTATION = CreatureCapability.of("genecore:environment_adaptation");
    public static final CreatureCapability DATA_SYNC = CreatureCapability.of("genecore:data_sync");

    private static final Set<CreatureCapability> BUILTIN = Set.of(
            GENETICS, INHERITANCE, MUTATION, PHENOTYPE, APPEARANCE, ABILITY, BEHAVIOR, BREEDING,
            GROWTH, ATTRIBUTE_MODIFICATION, ENVIRONMENT_ADAPTATION, DATA_SYNC);

    private static final Map<String, String> LEGACY_ALIASES;

    static {
        Map<String, String> aliases = new LinkedHashMap<>();
        aliases.put(SpeciesAdapterSpec.CAP_SAMPLING, GENETICS.id());
        aliases.put(SpeciesAdapterSpec.CAP_BREEDING, BREEDING.id());
        aliases.put(SpeciesAdapterSpec.CAP_GROWTH, GROWTH.id());
        aliases.put(SpeciesAdapterSpec.CAP_PHENOTYPE, PHENOTYPE.id());
        aliases.put(SpeciesAdapterSpec.CAP_APPEARANCE, APPEARANCE.id());
        aliases.put(SpeciesAdapterSpec.CAP_ABILITY, ABILITY.id());
        aliases.put(SpeciesAdapterSpec.CAP_PRODUCTION, BEHAVIOR.id());
        aliases.put(SpeciesAdapterSpec.CAP_INTERACTION, BEHAVIOR.id());
        LEGACY_ALIASES = Collections.unmodifiableMap(aliases);
    }

    private CreatureCapabilities() {
    }

    public static Set<CreatureCapability> builtin() {
        return BUILTIN;
    }

    /** Converts a Stage 03 legacy capability string into a Stage 06 capability id when applicable. */
    public static String normalizeId(String rawCapability) {
        String value = rawCapability == null ? "" : rawCapability.trim().toLowerCase(java.util.Locale.ROOT);
        if (value.isEmpty()) {
            return "";
        }
        String legacy = LEGACY_ALIASES.get(value);
        if (legacy != null) {
            return legacy;
        }
        return CreatureCapability.normalize(value);
    }

    public static Set<String> normalizeIds(Set<String> rawCapabilities) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        if (rawCapabilities != null) {
            for (String raw : rawCapabilities) {
                if (raw != null && !raw.isBlank()) {
                    out.add(normalizeId(raw));
                }
            }
        }
        return Collections.unmodifiableSet(out);
    }
}
