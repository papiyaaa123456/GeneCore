package com.genecore.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Stage 06 unified species identity. A species can map to multiple entity types and inherit from
 * parent species/categories; entity type ids are stable namespaced ResourceLocation strings.
 */
public record CreatureSpeciesSpec(
        String id,
        Set<String> entityTypeIds,
        Set<String> parentSpecies,
        String displayNameKey,
        Set<String> defaultGenes,
        Map<String, String> attributes) {

    public CreatureSpeciesSpec {
        id = normalizeId(id, "species");
        Set<String> entities = new LinkedHashSet<>();
        if (entityTypeIds != null) {
            for (String entity : entityTypeIds) {
                if (entity != null && !entity.isBlank()) {
                    entities.add(normalizeId(entity, "entity type"));
                }
            }
        }
        entityTypeIds = Collections.unmodifiableSet(entities);
        Set<String> parents = new LinkedHashSet<>();
        if (parentSpecies != null) {
            for (String parent : parentSpecies) {
                if (parent != null && !parent.isBlank()) {
                    String normalized = normalizeId(parent, "parent species");
                    if (!normalized.equals(id)) {
                        parents.add(normalized);
                    }
                }
            }
        }
        parentSpecies = Collections.unmodifiableSet(parents);
        displayNameKey = displayNameKey == null || displayNameKey.isBlank()
                ? "species." + id.replace(':', '.') : displayNameKey.trim();
        Set<String> genes = new LinkedHashSet<>();
        if (defaultGenes != null) {
            for (String gene : defaultGenes) {
                if (gene != null && !gene.isBlank()) {
                    genes.add(gene.trim());
                }
            }
        }
        defaultGenes = Collections.unmodifiableSet(genes);
        Map<String, String> attrs = new LinkedHashMap<>();
        if (attributes != null) {
            for (Map.Entry<String, String> entry : attributes.entrySet()) {
                if (entry.getKey() != null && !entry.getKey().isBlank() && entry.getValue() != null) {
                    attrs.put(entry.getKey().trim(), entry.getValue().trim());
                }
            }
        }
        attributes = Collections.unmodifiableMap(attrs);
    }

    public static String normalizeId(String raw, String what) {
        String value = raw == null ? "" : raw.trim().toLowerCase(java.util.Locale.ROOT);
        int colon = value.indexOf(':');
        if (colon <= 0 || colon == value.length() - 1 || value.indexOf(':', colon + 1) >= 0) {
            throw new IllegalArgumentException(what + " id must be namespace:path: " + raw);
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (!(Character.isLetterOrDigit(c) || c == ':' || c == '_' || c == '-' || c == '.' || c == '/')) {
                throw new IllegalArgumentException("invalid " + what + " id: " + raw);
            }
        }
        return value;
    }

    public static Builder builder(String id, String... entityTypeIds) {
        return new Builder(id, entityTypeIds);
    }

    public static final class Builder {
        private final String id;
        private final Set<String> entityTypes = new LinkedHashSet<>();
        private final Set<String> parents = new LinkedHashSet<>();
        private String displayNameKey = "";
        private final Set<String> defaultGenes = new LinkedHashSet<>();
        private final Map<String, String> attributes = new LinkedHashMap<>();

        private Builder(String id, String... entityTypeIds) {
            this.id = id;
            if (entityTypeIds != null) {
                for (String entity : entityTypeIds) {
                    if (entity != null && !entity.isBlank()) {
                        this.entityTypes.add(entity);
                    }
                }
            }
        }

        public Builder entityType(String entityTypeId) {
            if (entityTypeId != null && !entityTypeId.isBlank()) {
                this.entityTypes.add(entityTypeId);
            }
            return this;
        }

        public Builder parent(String parentSpeciesId) {
            if (parentSpeciesId != null && !parentSpeciesId.isBlank()) {
                this.parents.add(parentSpeciesId);
            }
            return this;
        }

        public Builder displayNameKey(String value) {
            this.displayNameKey = value;
            return this;
        }

        public Builder defaultGene(String geneId) {
            if (geneId != null && !geneId.isBlank()) {
                this.defaultGenes.add(geneId);
            }
            return this;
        }

        public Builder attribute(String key, String value) {
            if (key != null && !key.isBlank() && value != null) {
                this.attributes.put(key, value);
            }
            return this;
        }

        public CreatureSpeciesSpec build() {
            return new CreatureSpeciesSpec(this.id, this.entityTypes, this.parents,
                    this.displayNameKey, this.defaultGenes, this.attributes);
        }
    }
}
