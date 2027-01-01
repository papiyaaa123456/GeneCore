package com.genecore.api;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public record SpeciesSpec(String id, String entityTypeId, String displayNameKey, Set<String> defaultGenes, List<String> growthStages, List<String> organs, List<String> behaviors, String inheritanceRuleId, String sampleItemId, Set<String> tags) {
    public SpeciesSpec {
        id = id == null ? "" : id.trim();
        entityTypeId = entityTypeId == null ? "" : entityTypeId.trim();
        displayNameKey = displayNameKey == null || ((String)displayNameKey).isBlank() ? "species." + id.replace(':', '.') : ((String)displayNameKey).trim();
        defaultGenes = defaultGenes == null ? Set.of() : Set.copyOf(defaultGenes);
        growthStages = growthStages == null || growthStages.isEmpty() ? List.of("baby", "adult") : List.copyOf(growthStages);
        organs = organs == null ? List.of() : List.copyOf(organs);
        behaviors = behaviors == null ? List.of() : List.copyOf(behaviors);
        inheritanceRuleId = inheritanceRuleId == null ? "" : inheritanceRuleId.trim();
        sampleItemId = sampleItemId == null ? "" : sampleItemId.trim();
        tags = tags == null ? Set.of() : Set.copyOf(tags);
    }

    public static Builder builder(String id, String entityTypeId) {
        return new Builder(id, entityTypeId);
    }

    public static final class Builder {
        private final String id;
        private final String entityTypeId;
        private String displayNameKey = "";
        private final Set<String> defaultGenes = new LinkedHashSet<String>();
        private final List<String> growthStages = new ArrayList<String>();
        private final List<String> organs = new ArrayList<String>();
        private final List<String> behaviors = new ArrayList<String>();
        private String inheritanceRuleId = "";
        private String sampleItemId = "";
        private final Set<String> tags = new LinkedHashSet<String>();

        private Builder(String id, String entityTypeId) {
            this.id = id;
            this.entityTypeId = entityTypeId;
        }

        public Builder displayNameKey(String value) {
            this.displayNameKey = value;
            return this;
        }

        public Builder defaultGene(String geneId) {
            this.defaultGenes.add(geneId);
            return this;
        }

        public Builder growthStages(String ... stages) {
            if (stages != null) {
                for (String stage : stages) {
                    if (stage == null || stage.isBlank()) continue;
                    this.growthStages.add(stage.trim());
                }
            }
            return this;
        }

        public Builder organ(String organId) {
            this.organs.add(organId);
            return this;
        }

        public Builder behavior(String behaviorId) {
            this.behaviors.add(behaviorId);
            return this;
        }

        public Builder inheritanceRule(String ruleId) {
            this.inheritanceRuleId = ruleId;
            return this;
        }

        public Builder sampleItem(String itemId) {
            this.sampleItemId = itemId;
            return this;
        }

        public Builder tag(String tag) {
            this.tags.add(tag);
            return this;
        }

        public SpeciesSpec build() {
            return new SpeciesSpec(this.id, this.entityTypeId, this.displayNameKey, this.defaultGenes, this.growthStages, this.organs, this.behaviors, this.inheritanceRuleId, this.sampleItemId, this.tags);
        }
    }
}

