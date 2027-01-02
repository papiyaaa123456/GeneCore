package com.genecore.foundation.adaptation;

import com.genecore.api.CreatureDataHandle;
import com.genecore.foundation.core.FoundationVersion;
import com.genecore.genecore.GeneInstance;
import com.genecore.genecore.GeneticProfile;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Stage 06 versioned save/load and migration utility for creature genetic profiles. The live game
 * attachment still uses {@link GeneticProfile#CODEC}/{@link GeneticProfile#STREAM_CODEC}; this
 * utility provides a pure-Java JSON boundary for hosted/data-pack storage, explicit legacy-schema
 * migration and independent profile copies for clone/offspring lifecycles.
 */
public final class CreatureDataPersistence {
    public static final int CURRENT_SCHEMA = FoundationVersion.GENETIC_PROFILE_SCHEMA;

    public record CreatureSaveRecord(
            int schemaVersion,
            String instanceId,
            String entityTypeId,
            String speciesId,
            List<GeneInstance> genes,
            int mutationCount,
            Map<String, String> mutationSources,
            String lastMutationGene,
            String combinationId,
            String combinationSource,
            int expressionVersion,
            String personality,
            boolean migrated) {
        public CreatureSaveRecord {
            instanceId = instanceId == null ? "" : instanceId;
            entityTypeId = entityTypeId == null ? "" : entityTypeId;
            speciesId = speciesId == null ? "" : speciesId;
            genes = genes == null ? List.of() : List.copyOf(genes);
            mutationSources = mutationSources == null ? Map.of()
                    : Collections.unmodifiableMap(new LinkedHashMap<>(mutationSources));
            lastMutationGene = lastMutationGene == null ? "" : lastMutationGene;
            combinationId = combinationId == null ? "" : combinationId;
            combinationSource = combinationSource == null ? "" : combinationSource;
            personality = personality == null || personality.isBlank() ? "GENTLE" : personality;
        }
    }

    private CreatureDataPersistence() {
    }

    public static CreatureSaveRecord fromHandle(CreatureDataHandle handle) {
        if (handle == null) {
            return new CreatureSaveRecord(CURRENT_SCHEMA, "", "", "", List.of(), 0, Map.of(), "", "", "", 1,
                    "GENTLE", false);
        }
        return fromProfile(handle.profile(), handle.instanceId(), handle.entityTypeId(), handle.speciesId());
    }

    public static CreatureSaveRecord fromProfile(GeneticProfile profile, String instanceId,
            String entityTypeId, String speciesId) {
        if (profile == null) {
            profile = new GeneticProfile();
        }
        return new CreatureSaveRecord(CURRENT_SCHEMA,
                instanceId == null || instanceId.isBlank() ? profile.individualId() : instanceId,
                entityTypeId == null ? "" : entityTypeId,
                speciesId == null ? "" : speciesId,
                new ArrayList<>(profile.genes()), profile.mutationCount(), profile.mutationSources(),
                profile.lastMutationGene(), profile.combinationId(), profile.combinationSource(),
                Math.max(1, profile.expressionVersion()), profile.personalityName(), false);
    }

    public static String encode(CreatureDataHandle handle) {
        return encode(fromHandle(handle));
    }

    public static String encode(CreatureSaveRecord record) {
        JsonObject root = new JsonObject();
        root.addProperty("schema_version", record.schemaVersion());
        root.addProperty("instance_id", record.instanceId());
        root.addProperty("entity_type", record.entityTypeId());
        root.addProperty("species", record.speciesId());
        JsonArray genes = new JsonArray();
        for (GeneInstance gene : record.genes()) {
            JsonObject object = new JsonObject();
            object.addProperty("id", gene.geneId());
            object.addProperty("active", gene.active());
            genes.add(object);
        }
        root.add("genes", genes);
        root.addProperty("mutation_count", record.mutationCount());
        JsonObject sources = new JsonObject();
        for (Map.Entry<String, String> entry : record.mutationSources().entrySet()) {
            sources.addProperty(entry.getKey(), entry.getValue());
        }
        root.add("mutation_sources", sources);
        root.addProperty("last_mutation_gene", record.lastMutationGene());
        root.addProperty("combination_id", record.combinationId());
        root.addProperty("combination_source", record.combinationSource());
        root.addProperty("expression_version", record.expressionVersion());
        root.addProperty("personality", record.personality());
        return root.toString();
    }

    public static CreatureSaveRecord decodeAndMigrate(String json) {
        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(json == null ? "{}" : json);
            root = parsed != null && parsed.isJsonObject() ? parsed.getAsJsonObject() : new JsonObject();
        } catch (RuntimeException ex) {
            root = new JsonObject();
        }
        int storedSchema = optInt(root, "schema_version", 0);
        String instanceId = optString(root, "instance_id", "");
        String entityType = optString(root, "entity_type", optString(root, "entityTypeId", ""));
        String species = optString(root, "species", optString(root, "speciesId", ""));
        boolean migrated = storedSchema < CURRENT_SCHEMA || species.isBlank() || entityType.isBlank();
        if (species.isBlank()) {
            species = entityType.isBlank() ? "genecore:unknown"
                    : CreatureAdaptationService.runtimeSpeciesId(entityType);
        }
        List<GeneInstance> genes = new ArrayList<>();
        if (root.has("genes") && root.get("genes").isJsonArray()) {
            for (JsonElement element : root.getAsJsonArray("genes")) {
                if (element.isJsonPrimitive()) {
                    String id = element.getAsString();
                    if (id != null && !id.isBlank()) {
                        genes.add(new GeneInstance(id.trim(), true));
                    }
                } else if (element.isJsonObject()) {
                    JsonObject gene = element.getAsJsonObject();
                    String id = optString(gene, "id", optString(gene, "gene", ""));
                    if (!id.isBlank()) {
                        genes.add(new GeneInstance(id.trim(), optBoolean(gene, "active", true)));
                    }
                }
            }
        }
        Map<String, String> sources = new LinkedHashMap<>();
        if (root.has("mutation_sources") && root.get("mutation_sources").isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("mutation_sources").entrySet()) {
                if (entry.getValue().isJsonPrimitive()) {
                    sources.put(entry.getKey(), entry.getValue().getAsString());
                }
            }
        }
        int expressionVersion = Math.max(1, optInt(root, "expression_version", 1));
        String personality = optString(root, "personality", "GENTLE");
        return new CreatureSaveRecord(CURRENT_SCHEMA, instanceId, entityType, species, genes,
                Math.max(0, optInt(root, "mutation_count", 0)), sources,
                optString(root, "last_mutation_gene", ""),
                optString(root, "combination_id", ""), optString(root, "combination_source", ""),
                expressionVersion, personality, migrated);
    }

    public static GeneticProfile toProfile(CreatureSaveRecord record) {
        if (record == null) {
            return new GeneticProfile();
        }
        GeneticProfile profile = new GeneticProfile(new ArrayList<>(record.genes()), record.mutationCount(),
                new LinkedHashMap<>(record.mutationSources()), record.lastMutationGene(), record.combinationId(),
                record.combinationSource(), CURRENT_SCHEMA, record.instanceId(), record.expressionVersion(),
                record.personality());
        profile.forceRefresh = true;
        return profile;
    }

    /** Explicit independent copy for clone/offspring creation; never returns a shared mutable instance. */
    public static GeneticProfile copyForOffspring(GeneticProfile parent) {
        return parent == null ? new GeneticProfile() : parent.copy();
    }

    private static String optString(JsonObject root, String key, String fallback) {
        if (root == null || !root.has(key) || !root.get(key).isJsonPrimitive()) {
            return fallback;
        }
        try {
            return root.get(key).getAsString();
        } catch (RuntimeException ex) {
            return fallback;
        }
    }

    private static boolean optBoolean(JsonObject root, String key, boolean fallback) {
        if (root == null || !root.has(key) || !root.get(key).isJsonPrimitive()) {
            return fallback;
        }
        try {
            return root.get(key).getAsBoolean();
        } catch (RuntimeException ex) {
            return fallback;
        }
    }

    private static int optInt(JsonObject root, String key, int fallback) {
        if (root == null || !root.has(key) || !root.get(key).isJsonPrimitive()) {
            return fallback;
        }
        try {
            return root.get(key).getAsInt();
        } catch (RuntimeException ex) {
            return fallback;
        }
    }
}
