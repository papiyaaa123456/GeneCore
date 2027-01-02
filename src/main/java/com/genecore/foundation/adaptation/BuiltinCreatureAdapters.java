package com.genecore.foundation.adaptation;

import com.genecore.api.CreatureAdapter;
import com.genecore.api.CreatureCapabilities;
import com.genecore.api.CreatureCapability;
import com.genecore.api.CreatureSpeciesSpec;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Built-in Stage 06 species identities and adapters for vanilla and native GeneCore creatures.
 * These adapters only declare capability profiles and identity inheritance; legacy Stage 02/03
 * species/ability/appearance contracts continue to be used as optional overrides so existing
 * registrations keep their exact semantics.
 */
public final class BuiltinCreatureAdapters {
    private static final List<CreatureSpeciesSpec> SPECIES;
    private static final List<CreatureAdapter> ADAPTERS;

    static {
        ArrayList<CreatureSpeciesSpec> species = new ArrayList<>();
        species.add(CreatureSpeciesSpec.builder("genecore:category/animal").build());
        species.add(CreatureSpeciesSpec.builder("genecore:category/farm_animal")
                .parent("genecore:category/animal").build());
        species.add(CreatureSpeciesSpec.builder("genecore:category/fish")
                .parent("genecore:category/animal").build());

        for (String id : List.of("minecraft:cow", "minecraft:chicken", "minecraft:sheep", "minecraft:pig",
                "minecraft:rabbit", "minecraft:horse", "minecraft:goat", "minecraft:llama", "minecraft:camel")) {
            species.add(CreatureSpeciesSpec.builder(id, id)
                    .parent("genecore:category/farm_animal").build());
        }
        for (String id : List.of("minecraft:wolf", "minecraft:cat", "minecraft:fox", "minecraft:bee",
                "minecraft:turtle", "minecraft:frog", "minecraft:axolotl", "minecraft:armadillo",
                "minecraft:villager")) {
            species.add(CreatureSpeciesSpec.builder(id, id)
                    .parent("genecore:category/animal").build());
        }
        for (String id : List.of("minecraft:cod", "minecraft:salmon", "minecraft:tropical_fish",
                "minecraft:pufferfish")) {
            species.add(CreatureSpeciesSpec.builder(id, id)
                    .parent("genecore:category/fish").build());
        }
        for (String id : List.of("genecore:luminous_chicken", "genecore:thorn_cow",
                "genecore:frost_crystal_sheep", "genecore:frosthorn_ram", "genecore:emberback_boar",
                "genecore:crystalback_borer", "genecore:lumen_weaver")) {
            species.add(CreatureSpeciesSpec.builder(id, id).build());
        }
        SPECIES = List.copyOf(species);

        ArrayList<CreatureAdapter> adapters = new ArrayList<>();
        Set<String> full = capabilityIds(CreatureCapabilities.GENETICS, CreatureCapabilities.INHERITANCE,
                CreatureCapabilities.MUTATION, CreatureCapabilities.PHENOTYPE, CreatureCapabilities.APPEARANCE,
                CreatureCapabilities.ABILITY, CreatureCapabilities.BEHAVIOR, CreatureCapabilities.BREEDING,
                CreatureCapabilities.GROWTH, CreatureCapabilities.ATTRIBUTE_MODIFICATION,
                CreatureCapabilities.ENVIRONMENT_ADAPTATION, CreatureCapabilities.DATA_SYNC);
        Set<String> fish = capabilityIds(CreatureCapabilities.GENETICS, CreatureCapabilities.MUTATION,
                CreatureCapabilities.PHENOTYPE, CreatureCapabilities.APPEARANCE, CreatureCapabilities.ABILITY,
                CreatureCapabilities.BEHAVIOR, CreatureCapabilities.GROWTH,
                CreatureCapabilities.ENVIRONMENT_ADAPTATION, CreatureCapabilities.DATA_SYNC);
        Set<String> villager = capabilityIds(CreatureCapabilities.GENETICS, CreatureCapabilities.MUTATION,
                CreatureCapabilities.PHENOTYPE, CreatureCapabilities.APPEARANCE, CreatureCapabilities.ABILITY,
                CreatureCapabilities.BEHAVIOR, CreatureCapabilities.GROWTH,
                CreatureCapabilities.ATTRIBUTE_MODIFICATION, CreatureCapabilities.DATA_SYNC);
        for (CreatureSpeciesSpec entry : SPECIES) {
            if (entry.entityTypeIds().isEmpty()) {
                continue;
            }
            boolean isFish = entry.parentSpecies().contains("genecore:category/fish");
            Set<String> profile = isFish ? fish
                    : (entry.id().equals("minecraft:villager") ? villager : full);
            adapters.add(new BuiltinAdapter(entry.id(), entry.entityTypeIds(), profile));
        }
        ADAPTERS = List.copyOf(adapters);
    }

    private BuiltinCreatureAdapters() {
    }

    private static Set<String> capabilityIds(CreatureCapability... capabilities) {
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        for (CreatureCapability capability : capabilities) {
            ids.add(capability.id());
        }
        return Set.copyOf(ids);
    }

    private record BuiltinAdapter(String speciesId, Set<String> entityTypeIds, Set<String> capabilities)
            implements CreatureAdapter {
        @Override
        public String id() {
            return "genecore:builtin_" + this.speciesId.replace(':', '_').replace('/', '_');
        }

        @Override
        public Set<String> replacesAdapterIds() {
            return Set.of();
        }
    }

    public static List<CreatureSpeciesSpec> builtinSpecies() {
        return SPECIES;
    }

    public static List<CreatureAdapter> builtinAdapters() {
        return ADAPTERS;
    }
}
