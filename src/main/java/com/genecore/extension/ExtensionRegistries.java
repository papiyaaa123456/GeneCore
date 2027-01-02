package com.genecore.extension;

import com.genecore.api.BehaviorSpec;
import com.genecore.api.ContentOrigin;
import com.genecore.api.Diagnostic;
import com.genecore.api.ExtensionDataType;
import com.genecore.api.GeneCategorySpec;
import com.genecore.api.GeneEffectContribution;
import com.genecore.api.GeneSpec;
import com.genecore.api.GuideChapterSpec;
import com.genecore.api.InheritanceRuleSpec;
import com.genecore.api.MachineSpec;
import com.genecore.api.OrganSpec;
import com.genecore.api.ProcessingRecipeSpec;
import com.genecore.api.ScriptExtensionSpec;
import com.genecore.api.SpeciesSpec;
import com.genecore.api.WorldgenSpec;
import com.genecore.extension.Sourced;
import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.extension.ExtensionRegistry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Addon content index with Stage 04 contribution ownership. Logical content views hide rows whose
 * owning extension/contribution is disabled; disabling does not delete the indexed definitions so
 * re-enabling restores them and uninstall removes them physically.
 */
public final class ExtensionRegistries {
    private final Map<String, Sourced<GeneCategorySpec>> geneCategories = new LinkedHashMap<String, Sourced<GeneCategorySpec>>();
    private final Map<String, Sourced<GeneSpec>> genes = new LinkedHashMap<String, Sourced<GeneSpec>>();
    private final Map<String, Sourced<GeneEffectContribution>> geneContributions = new LinkedHashMap<String, Sourced<GeneEffectContribution>>();
    private final Map<String, Sourced<SpeciesSpec>> species = new LinkedHashMap<String, Sourced<SpeciesSpec>>();
    private final Map<String, Sourced<OrganSpec>> organs = new LinkedHashMap<String, Sourced<OrganSpec>>();
    private final Map<String, Sourced<ExtensionDataType<?>>> dataTypes = new LinkedHashMap();
    private final Map<String, Sourced<BehaviorSpec>> behaviors = new LinkedHashMap<String, Sourced<BehaviorSpec>>();
    private final Map<String, Sourced<InheritanceRuleSpec>> inheritanceRules = new LinkedHashMap<String, Sourced<InheritanceRuleSpec>>();
    private final Map<String, Sourced<MachineSpec>> machines = new LinkedHashMap<String, Sourced<MachineSpec>>();
    private final Map<String, Sourced<ProcessingRecipeSpec>> recipes = new LinkedHashMap<String, Sourced<ProcessingRecipeSpec>>();
    private final Map<String, Sourced<GuideChapterSpec>> guideChapters = new LinkedHashMap<String, Sourced<GuideChapterSpec>>();
    private final Map<String, Sourced<WorldgenSpec>> worldgen = new LinkedHashMap<String, Sourced<WorldgenSpec>>();
    private final Map<String, Sourced<ScriptExtensionSpec>> scripts = new LinkedHashMap<String, Sourced<ScriptExtensionSpec>>();
    private final Map<String, Sourced<Set<String>>> tags = new TreeMap<String, Sourced<Set<String>>>();
    private final Map<String, String> contributionIds = new LinkedHashMap<>();
    private final Map<String, String> extensionIds = new LinkedHashMap<>();
    private volatile long localVersion = 1L;
    private final Map<String, View<?>> views = new ConcurrentHashMap<>();

    private record View<T>(long key, Map<String, Sourced<T>> map) {
    }

    private static String key(String type, String id) {
        return type + "\u0000" + id;
    }

    private synchronized boolean active(String type, String id) {
        String key = key(type, id);
        String contributionId = this.contributionIds.get(key);
        if (contributionId != null && !contributionId.isEmpty()) {
            return ContributionRegistry.isActive(contributionId);
        }
        String extensionId = this.extensionIds.get(key);
        return extensionId == null || extensionId.isEmpty() || ExtensionRegistry.isActive(extensionId);
    }

    private static <T> boolean putUnique(Map<String, Sourced<T>> target, String id, T value,
            ContentOrigin origin, List<Diagnostic> out) {
        if (target.containsKey(id)) {
            if (out != null) {
                out.add(Diagnostic.error("DUPLICATE_ID", origin.id(), "content id already registered: " + id));
            }
            return false;
        }
        target.put(id, new Sourced<T>(value, origin));
        return true;
    }

    private synchronized <T> boolean putTracked(Map<String, Sourced<T>> target, String type, String id, T value,
            ContentOrigin origin, List<Diagnostic> out, String extensionId, String contributionId) {
        if (!ExtensionRegistries.putUnique(target, id, value, origin, out)) {
            return false;
        }
        String key = key(type, id);
        if (extensionId != null && !extensionId.isBlank()) {
            this.extensionIds.put(key, extensionId);
        }
        if (contributionId != null && !contributionId.isBlank()) {
            this.contributionIds.put(key, contributionId);
        }
        this.localVersion++;
        return true;
    }

    @SuppressWarnings("unchecked")
    private synchronized <T> Map<String, Sourced<T>> visible(String type, Map<String, Sourced<T>> source) {
        long key = this.localVersion * 1_000_003L + ContributionRegistry.version() * 31L
                + ExtensionRegistry.version();
        View<?> cached = this.views.get(type);
        if (cached != null && cached.key() == key) {
            return (Map<String, Sourced<T>>) (Map<?, ?>) cached.map();
        }
        LinkedHashMap<String, Sourced<T>> result = new LinkedHashMap<>();
        for (Map.Entry<String, Sourced<T>> entry : source.entrySet()) {
            if (active(type, entry.getKey())) {
                result.put(entry.getKey(), entry.getValue());
            }
        }
        Map<String, Sourced<T>> snapshot = Collections.unmodifiableMap(result);
        this.views.put(type, new View<T>(key, snapshot));
        return snapshot;
    }

    public boolean putGeneCategory(GeneCategorySpec value, ContentOrigin origin, List<Diagnostic> out) {
        return putGeneCategory(value, origin, out, "", "");
    }

    public boolean putGeneCategory(GeneCategorySpec value, ContentOrigin origin, List<Diagnostic> out,
            String extensionId, String contributionId) {
        return this.putTracked(this.geneCategories, "gene_category", value.id(), value, origin, out,
                extensionId, contributionId);
    }

    public boolean putGene(GeneSpec value, ContentOrigin origin, List<Diagnostic> out) {
        return putGene(value, origin, out, "", "");
    }

    public boolean putGene(GeneSpec value, ContentOrigin origin, List<Diagnostic> out,
            String extensionId, String contributionId) {
        return this.putTracked(this.genes, "gene", value.id(), value, origin, out, extensionId, contributionId);
    }

    public boolean putContribution(GeneEffectContribution value, ContentOrigin origin, List<Diagnostic> out) {
        return putContribution(value, origin, out, "", "");
    }

    public boolean putContribution(GeneEffectContribution value, ContentOrigin origin, List<Diagnostic> out,
            String extensionId, String contributionId) {
        return this.putTracked(this.geneContributions, "gene_effect", value.id(), value, origin, out,
                extensionId, contributionId);
    }

    public boolean putSpecies(SpeciesSpec value, ContentOrigin origin, List<Diagnostic> out) {
        return putSpecies(value, origin, out, "", "");
    }

    public boolean putSpecies(SpeciesSpec value, ContentOrigin origin, List<Diagnostic> out,
            String extensionId, String contributionId) {
        return this.putTracked(this.species, "species", value.id(), value, origin, out, extensionId, contributionId);
    }

    public boolean putOrgan(OrganSpec value, ContentOrigin origin, List<Diagnostic> out) {
        return putOrgan(value, origin, out, "", "");
    }

    public boolean putOrgan(OrganSpec value, ContentOrigin origin, List<Diagnostic> out,
            String extensionId, String contributionId) {
        return this.putTracked(this.organs, "organ", value.id(), value, origin, out, extensionId, contributionId);
    }

    public boolean putDataType(ExtensionDataType<?> value, ContentOrigin origin, List<Diagnostic> out) {
        return putDataType(value, origin, out, "", "");
    }

    public boolean putDataType(ExtensionDataType<?> value, ContentOrigin origin, List<Diagnostic> out,
            String extensionId, String contributionId) {
        if (value == null || value.id() == null || value.id().isBlank()) {
            if (out != null) {
                out.add(Diagnostic.error("INVALID_DATA_TYPE", origin.id(), "data type id is blank"));
            }
            return false;
        }
        return this.putTracked(this.dataTypes, "data_type", value.id(), value, origin, out,
                extensionId, contributionId);
    }

    public boolean putBehavior(BehaviorSpec value, ContentOrigin origin, List<Diagnostic> out) {
        return putBehavior(value, origin, out, "", "");
    }

    public boolean putBehavior(BehaviorSpec value, ContentOrigin origin, List<Diagnostic> out,
            String extensionId, String contributionId) {
        return this.putTracked(this.behaviors, "behavior", value.id(), value, origin, out,
                extensionId, contributionId);
    }

    public boolean putInheritanceRule(InheritanceRuleSpec value, ContentOrigin origin, List<Diagnostic> out) {
        return putInheritanceRule(value, origin, out, "", "");
    }

    public boolean putInheritanceRule(InheritanceRuleSpec value, ContentOrigin origin, List<Diagnostic> out,
            String extensionId, String contributionId) {
        return this.putTracked(this.inheritanceRules, "inheritance_rule", value.id(), value, origin, out,
                extensionId, contributionId);
    }

    public boolean putMachine(MachineSpec value, ContentOrigin origin, List<Diagnostic> out) {
        return putMachine(value, origin, out, "", "");
    }

    public boolean putMachine(MachineSpec value, ContentOrigin origin, List<Diagnostic> out,
            String extensionId, String contributionId) {
        return this.putTracked(this.machines, "machine", value.id(), value, origin, out,
                extensionId, contributionId);
    }

    public boolean putRecipe(ProcessingRecipeSpec value, ContentOrigin origin, List<Diagnostic> out) {
        return putRecipe(value, origin, out, "", "");
    }

    public boolean putRecipe(ProcessingRecipeSpec value, ContentOrigin origin, List<Diagnostic> out,
            String extensionId, String contributionId) {
        return this.putTracked(this.recipes, "recipe", value.id(), value, origin, out,
                extensionId, contributionId);
    }

    public boolean putGuideChapter(GuideChapterSpec value, ContentOrigin origin, List<Diagnostic> out) {
        return putGuideChapter(value, origin, out, "", "");
    }

    public boolean putGuideChapter(GuideChapterSpec value, ContentOrigin origin, List<Diagnostic> out,
            String extensionId, String contributionId) {
        return this.putTracked(this.guideChapters, "guide_chapter", value.id(), value, origin, out,
                extensionId, contributionId);
    }

    public boolean putWorldgen(WorldgenSpec value, ContentOrigin origin, List<Diagnostic> out) {
        return putWorldgen(value, origin, out, "", "");
    }

    public boolean putWorldgen(WorldgenSpec value, ContentOrigin origin, List<Diagnostic> out,
            String extensionId, String contributionId) {
        return this.putTracked(this.worldgen, "worldgen", value.id(), value, origin, out,
                extensionId, contributionId);
    }

    public boolean putScript(ScriptExtensionSpec value, ContentOrigin origin, List<Diagnostic> out) {
        return putScript(value, origin, out, "", "");
    }

    public boolean putScript(ScriptExtensionSpec value, ContentOrigin origin, List<Diagnostic> out,
            String extensionId, String contributionId) {
        return this.putTracked(this.scripts, "script", value.id(), value, origin, out,
                extensionId, contributionId);
    }

    public boolean putTag(String tag, Set<String> contentIds, ContentOrigin origin, List<Diagnostic> out) {
        return putTag(tag, contentIds, origin, out, "", "");
    }

    public synchronized boolean putTag(String tag, Set<String> contentIds, ContentOrigin origin, List<Diagnostic> out,
            String extensionId, String contributionId) {
        String key = tag == null ? "" : tag.trim();
        if (this.tags.containsKey(key)) {
            if (out != null) {
                out.add(Diagnostic.error("DUPLICATE_TAG", origin.id(), "tag already registered: " + key));
            }
            return false;
        }
        this.tags.put(key, new Sourced(contentIds == null ? Set.of() : Set.copyOf(contentIds), origin));
        if (extensionId != null && !extensionId.isBlank()) {
            this.extensionIds.put(key("tag", key), extensionId);
        }
        if (contributionId != null && !contributionId.isBlank()) {
            this.contributionIds.put(key("tag", key), contributionId);
        }
        this.localVersion++;
        return true;
    }

    public Map<String, Sourced<GeneCategorySpec>> geneCategories() {
        return visible("gene_category", this.geneCategories);
    }

    public Map<String, Sourced<GeneSpec>> genes() {
        return visible("gene", this.genes);
    }

    public Map<String, Sourced<GeneEffectContribution>> geneContributions() {
        return visible("gene_effect", this.geneContributions);
    }

    public Map<String, Sourced<SpeciesSpec>> species() {
        return visible("species", this.species);
    }

    public Map<String, Sourced<OrganSpec>> organs() {
        return visible("organ", this.organs);
    }

    public Map<String, Sourced<ExtensionDataType<?>>> dataTypes() {
        return visible("data_type", this.dataTypes);
    }

    public Map<String, Sourced<BehaviorSpec>> behaviors() {
        return visible("behavior", this.behaviors);
    }

    public Map<String, Sourced<InheritanceRuleSpec>> inheritanceRules() {
        return visible("inheritance_rule", this.inheritanceRules);
    }

    public Map<String, Sourced<MachineSpec>> machines() {
        return visible("machine", this.machines);
    }

    public Map<String, Sourced<ProcessingRecipeSpec>> recipes() {
        return visible("recipe", this.recipes);
    }

    public Map<String, Sourced<GuideChapterSpec>> guideChapters() {
        return visible("guide_chapter", this.guideChapters);
    }

    public Map<String, Sourced<WorldgenSpec>> worldgen() {
        return visible("worldgen", this.worldgen);
    }

    public Map<String, Sourced<ScriptExtensionSpec>> scripts() {
        return visible("script", this.scripts);
    }

    public Map<String, Sourced<Set<String>>> tags() {
        return visible("tag", this.tags);
    }

    public synchronized Optional<SpeciesSpec> species(String id) {
        Sourced<SpeciesSpec> entry = active("species", id) ? this.species.get(id) : null;
        return entry == null ? Optional.empty() : Optional.of(entry.value());
    }

    public synchronized boolean hasSpecies(String id) {
        return active("species", id) && this.species.containsKey(id);
    }

    public synchronized Optional<BehaviorSpec> behavior(String id) {
        Sourced<BehaviorSpec> entry = active("behavior", id) ? this.behaviors.get(id) : null;
        return entry == null ? Optional.empty() : Optional.of(entry.value());
    }

    public synchronized Optional<InheritanceRuleSpec> inheritanceRule(String id) {
        Sourced<InheritanceRuleSpec> entry = active("inheritance_rule", id) ? this.inheritanceRules.get(id) : null;
        return entry == null ? Optional.empty() : Optional.of(entry.value());
    }

    public synchronized Optional<MachineSpec> machine(String id) {
        Sourced<MachineSpec> entry = active("machine", id) ? this.machines.get(id) : null;
        return entry == null ? Optional.empty() : Optional.of(entry.value());
    }

    public synchronized Optional<ProcessingRecipeSpec> recipe(String id) {
        Sourced<ProcessingRecipeSpec> entry = active("recipe", id) ? this.recipes.get(id) : null;
        return entry == null ? Optional.empty() : Optional.of(entry.value());
    }

    public synchronized Optional<GuideChapterSpec> guideChapter(String id) {
        Sourced<GuideChapterSpec> entry = active("guide_chapter", id) ? this.guideChapters.get(id) : null;
        return entry == null ? Optional.empty() : Optional.of(entry.value());
    }

    public synchronized List<InheritanceRuleSpec> inheritanceRulesFor(String speciesId, String geneId, String mode) {
        ArrayList<InheritanceRuleSpec> result = new ArrayList<InheritanceRuleSpec>();
        for (Map.Entry<String, Sourced<InheritanceRuleSpec>> mapEntry : this.inheritanceRules.entrySet()) {
            if (!active("inheritance_rule", mapEntry.getKey())) {
                continue;
            }
            Sourced<InheritanceRuleSpec> sourced = mapEntry.getValue();
            boolean modeMatch;
            InheritanceRuleSpec rule = sourced.value();
            boolean speciesMatch = rule.speciesIds().isEmpty() || rule.speciesIds().contains(speciesId);
            boolean geneMatch = rule.geneIds().isEmpty() || rule.geneIds().contains(geneId);
            boolean bl = modeMatch = "default".equals(rule.breedingMode()) || rule.breedingMode().equalsIgnoreCase(mode);
            if (!speciesMatch || !geneMatch || !modeMatch) continue;
            result.add(rule);
        }
        return result;
    }

    public synchronized List<GuideChapterSpec> guideChapterValues() {
        ArrayList<GuideChapterSpec> result = new ArrayList<>();
        for (Map.Entry<String, Sourced<GuideChapterSpec>> entry : this.guideChapters.entrySet()) {
            if (active("guide_chapter", entry.getKey())) {
                result.add(entry.getValue().value());
            }
        }
        return result;
    }

    public synchronized List<WorldgenSpec> worldgenValues() {
        ArrayList<WorldgenSpec> result = new ArrayList<>();
        for (Map.Entry<String, Sourced<WorldgenSpec>> entry : this.worldgen.entrySet()) {
            if (active("worldgen", entry.getKey())) {
                result.add(entry.getValue().value());
            }
        }
        return result;
    }

    public synchronized boolean removeExtension(String extensionId) {
        if (extensionId == null || extensionId.isEmpty()) {
            return false;
        }
        boolean changed = false;
        changed |= removeTracked(this.geneCategories, "gene_category", extensionId);
        changed |= removeTracked(this.genes, "gene", extensionId);
        changed |= removeTracked(this.geneContributions, "gene_effect", extensionId);
        changed |= removeTracked(this.species, "species", extensionId);
        changed |= removeTracked(this.organs, "organ", extensionId);
        changed |= removeTracked(this.dataTypes, "data_type", extensionId);
        changed |= removeTracked(this.behaviors, "behavior", extensionId);
        changed |= removeTracked(this.inheritanceRules, "inheritance_rule", extensionId);
        changed |= removeTracked(this.machines, "machine", extensionId);
        changed |= removeTracked(this.recipes, "recipe", extensionId);
        changed |= removeTracked(this.guideChapters, "guide_chapter", extensionId);
        changed |= removeTracked(this.worldgen, "worldgen", extensionId);
        changed |= removeTracked(this.scripts, "script", extensionId);
        changed |= removeTracked(this.tags, "tag", extensionId);
        if (changed) {
            this.localVersion++;
        }
        return changed;
    }

    public synchronized boolean removeContribution(String contributionId) {
        if (contributionId == null || contributionId.isEmpty()) {
            return false;
        }
        boolean changed = false;
        changed |= removeContributionFrom(this.geneCategories, "gene_category", contributionId);
        changed |= removeContributionFrom(this.genes, "gene", contributionId);
        changed |= removeContributionFrom(this.geneContributions, "gene_effect", contributionId);
        changed |= removeContributionFrom(this.species, "species", contributionId);
        changed |= removeContributionFrom(this.organs, "organ", contributionId);
        changed |= removeContributionFrom(this.dataTypes, "data_type", contributionId);
        changed |= removeContributionFrom(this.behaviors, "behavior", contributionId);
        changed |= removeContributionFrom(this.inheritanceRules, "inheritance_rule", contributionId);
        changed |= removeContributionFrom(this.machines, "machine", contributionId);
        changed |= removeContributionFrom(this.recipes, "recipe", contributionId);
        changed |= removeContributionFrom(this.guideChapters, "guide_chapter", contributionId);
        changed |= removeContributionFrom(this.worldgen, "worldgen", contributionId);
        changed |= removeContributionFrom(this.scripts, "script", contributionId);
        changed |= removeContributionFrom(this.tags, "tag", contributionId);
        if (changed) {
            this.localVersion++;
        }
        return changed;
    }

    private <T> boolean removeContributionFrom(Map<String, Sourced<T>> map, String type,
            String contributionId) {
        boolean changed = false;
        java.util.Iterator<Map.Entry<String, Sourced<T>>> iterator = map.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Sourced<T>> entry = iterator.next();
            String key = key(type, entry.getKey());
            if (contributionId.equals(this.contributionIds.get(key))) {
                iterator.remove();
                this.contributionIds.remove(key);
                this.extensionIds.remove(key);
                changed = true;
            }
        }
        return changed;
    }

    private <T> boolean removeTracked(Map<String, Sourced<T>> map, String type, String extensionId) {
        boolean changed = false;
        java.util.Iterator<Map.Entry<String, Sourced<T>>> iterator = map.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Sourced<T>> entry = iterator.next();
            String key = key(type, entry.getKey());
            if (extensionId.equals(this.extensionIds.get(key))) {
                iterator.remove();
                this.extensionIds.remove(key);
                this.contributionIds.remove(key);
                changed = true;
            }
        }
        return changed;
    }

    public synchronized void clear() {
        this.geneCategories.clear();
        this.genes.clear();
        this.geneContributions.clear();
        this.species.clear();
        this.organs.clear();
        this.dataTypes.clear();
        this.behaviors.clear();
        this.inheritanceRules.clear();
        this.machines.clear();
        this.recipes.clear();
        this.guideChapters.clear();
        this.worldgen.clear();
        this.scripts.clear();
        this.tags.clear();
        this.contributionIds.clear();
        this.extensionIds.clear();
        this.localVersion++;
        this.views.clear();
    }

    /** Full copy of every registry map, used to roll back a failed addon batch commit. */
    public record Snapshot(Map<String, Sourced<GeneCategorySpec>> geneCategories,
            Map<String, Sourced<GeneSpec>> genes,
            Map<String, Sourced<GeneEffectContribution>> geneContributions,
            Map<String, Sourced<SpeciesSpec>> species,
            Map<String, Sourced<OrganSpec>> organs,
            Map<String, Sourced<ExtensionDataType<?>>> dataTypes,
            Map<String, Sourced<BehaviorSpec>> behaviors,
            Map<String, Sourced<InheritanceRuleSpec>> inheritanceRules,
            Map<String, Sourced<MachineSpec>> machines,
            Map<String, Sourced<ProcessingRecipeSpec>> recipes,
            Map<String, Sourced<GuideChapterSpec>> guideChapters,
            Map<String, Sourced<WorldgenSpec>> worldgen,
            Map<String, Sourced<ScriptExtensionSpec>> scripts,
            Map<String, Sourced<Set<String>>> tags,
            Map<String, String> contributionIds,
            Map<String, String> extensionIds) {
        public Snapshot {
            geneCategories = Collections.unmodifiableMap(new LinkedHashMap<>(geneCategories));
            genes = Collections.unmodifiableMap(new LinkedHashMap<>(genes));
            geneContributions = Collections.unmodifiableMap(new LinkedHashMap<>(geneContributions));
            species = Collections.unmodifiableMap(new LinkedHashMap<>(species));
            organs = Collections.unmodifiableMap(new LinkedHashMap<>(organs));
            dataTypes = Collections.unmodifiableMap(new LinkedHashMap<>(dataTypes));
            behaviors = Collections.unmodifiableMap(new LinkedHashMap<>(behaviors));
            inheritanceRules = Collections.unmodifiableMap(new LinkedHashMap<>(inheritanceRules));
            machines = Collections.unmodifiableMap(new LinkedHashMap<>(machines));
            recipes = Collections.unmodifiableMap(new LinkedHashMap<>(recipes));
            guideChapters = Collections.unmodifiableMap(new LinkedHashMap<>(guideChapters));
            worldgen = Collections.unmodifiableMap(new LinkedHashMap<>(worldgen));
            scripts = Collections.unmodifiableMap(new LinkedHashMap<>(scripts));
            tags = Collections.unmodifiableMap(new TreeMap<>(tags));
            contributionIds = Collections.unmodifiableMap(new LinkedHashMap<>(contributionIds));
            extensionIds = Collections.unmodifiableMap(new LinkedHashMap<>(extensionIds));
        }
    }

    public synchronized Snapshot snapshotState() {
        return new Snapshot(this.geneCategories, this.genes, this.geneContributions, this.species, this.organs,
                this.dataTypes, this.behaviors, this.inheritanceRules, this.machines, this.recipes,
                this.guideChapters, this.worldgen, this.scripts, this.tags,
                this.contributionIds, this.extensionIds);
    }

    public synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        this.clear();
        this.geneCategories.putAll(snapshot.geneCategories());
        this.genes.putAll(snapshot.genes());
        this.geneContributions.putAll(snapshot.geneContributions());
        this.species.putAll(snapshot.species());
        this.organs.putAll(snapshot.organs());
        this.dataTypes.putAll(snapshot.dataTypes());
        this.behaviors.putAll(snapshot.behaviors());
        this.inheritanceRules.putAll(snapshot.inheritanceRules());
        this.machines.putAll(snapshot.machines());
        this.recipes.putAll(snapshot.recipes());
        this.guideChapters.putAll(snapshot.guideChapters());
        this.worldgen.putAll(snapshot.worldgen());
        this.scripts.putAll(snapshot.scripts());
        this.tags.putAll(snapshot.tags());
        this.contributionIds.putAll(snapshot.contributionIds());
        this.extensionIds.putAll(snapshot.extensionIds());
    }
}
