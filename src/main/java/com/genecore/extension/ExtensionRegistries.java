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
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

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

    private static <T> boolean putUnique(Map<String, Sourced<T>> target, String id, T value, ContentOrigin origin, List<Diagnostic> out) {
        if (target.containsKey(id)) {
            if (out != null) {
                out.add(Diagnostic.error("DUPLICATE_ID", origin.id(), "content id already registered: " + id));
            }
            return false;
        }
        target.put(id, new Sourced<T>(value, origin));
        return true;
    }

    public boolean putGeneCategory(GeneCategorySpec value, ContentOrigin origin, List<Diagnostic> out) {
        return ExtensionRegistries.putUnique(this.geneCategories, value.id(), value, origin, out);
    }

    public boolean putGene(GeneSpec value, ContentOrigin origin, List<Diagnostic> out) {
        return ExtensionRegistries.putUnique(this.genes, value.id(), value, origin, out);
    }

    public boolean putContribution(GeneEffectContribution value, ContentOrigin origin, List<Diagnostic> out) {
        return ExtensionRegistries.putUnique(this.geneContributions, value.id(), value, origin, out);
    }

    public boolean putSpecies(SpeciesSpec value, ContentOrigin origin, List<Diagnostic> out) {
        return ExtensionRegistries.putUnique(this.species, value.id(), value, origin, out);
    }

    public boolean putOrgan(OrganSpec value, ContentOrigin origin, List<Diagnostic> out) {
        return ExtensionRegistries.putUnique(this.organs, value.id(), value, origin, out);
    }

    public boolean putDataType(ExtensionDataType<?> value, ContentOrigin origin, List<Diagnostic> out) {
        if (value == null || value.id() == null || value.id().isBlank()) {
            if (out != null) {
                out.add(Diagnostic.error("INVALID_DATA_TYPE", origin.id(), "data type id is blank"));
            }
            return false;
        }
        return ExtensionRegistries.putUnique(this.dataTypes, value.id(), value, origin, out);
    }

    public boolean putBehavior(BehaviorSpec value, ContentOrigin origin, List<Diagnostic> out) {
        return ExtensionRegistries.putUnique(this.behaviors, value.id(), value, origin, out);
    }

    public boolean putInheritanceRule(InheritanceRuleSpec value, ContentOrigin origin, List<Diagnostic> out) {
        return ExtensionRegistries.putUnique(this.inheritanceRules, value.id(), value, origin, out);
    }

    public boolean putMachine(MachineSpec value, ContentOrigin origin, List<Diagnostic> out) {
        return ExtensionRegistries.putUnique(this.machines, value.id(), value, origin, out);
    }

    public boolean putRecipe(ProcessingRecipeSpec value, ContentOrigin origin, List<Diagnostic> out) {
        return ExtensionRegistries.putUnique(this.recipes, value.id(), value, origin, out);
    }

    public boolean putGuideChapter(GuideChapterSpec value, ContentOrigin origin, List<Diagnostic> out) {
        return ExtensionRegistries.putUnique(this.guideChapters, value.id(), value, origin, out);
    }

    public boolean putWorldgen(WorldgenSpec value, ContentOrigin origin, List<Diagnostic> out) {
        return ExtensionRegistries.putUnique(this.worldgen, value.id(), value, origin, out);
    }

    public boolean putScript(ScriptExtensionSpec value, ContentOrigin origin, List<Diagnostic> out) {
        return ExtensionRegistries.putUnique(this.scripts, value.id(), value, origin, out);
    }

    public boolean putTag(String tag, Set<String> contentIds, ContentOrigin origin, List<Diagnostic> out) {
        String key;
        String string = key = tag == null ? "" : tag.trim();
        if (this.tags.containsKey(key)) {
            if (out != null) {
                out.add(Diagnostic.error("DUPLICATE_TAG", origin.id(), "tag already registered: " + key));
            }
            return false;
        }
        this.tags.put(key, new Sourced(contentIds == null ? Set.of() : Set.copyOf(contentIds), origin));
        return true;
    }

    public Map<String, Sourced<GeneCategorySpec>> geneCategories() {
        return Collections.unmodifiableMap(this.geneCategories);
    }

    public Map<String, Sourced<GeneSpec>> genes() {
        return Collections.unmodifiableMap(this.genes);
    }

    public Map<String, Sourced<GeneEffectContribution>> geneContributions() {
        return Collections.unmodifiableMap(this.geneContributions);
    }

    public Map<String, Sourced<SpeciesSpec>> species() {
        return Collections.unmodifiableMap(this.species);
    }

    public Map<String, Sourced<OrganSpec>> organs() {
        return Collections.unmodifiableMap(this.organs);
    }

    public Map<String, Sourced<ExtensionDataType<?>>> dataTypes() {
        return Collections.unmodifiableMap(this.dataTypes);
    }

    public Map<String, Sourced<BehaviorSpec>> behaviors() {
        return Collections.unmodifiableMap(this.behaviors);
    }

    public Map<String, Sourced<InheritanceRuleSpec>> inheritanceRules() {
        return Collections.unmodifiableMap(this.inheritanceRules);
    }

    public Map<String, Sourced<MachineSpec>> machines() {
        return Collections.unmodifiableMap(this.machines);
    }

    public Map<String, Sourced<ProcessingRecipeSpec>> recipes() {
        return Collections.unmodifiableMap(this.recipes);
    }

    public Map<String, Sourced<GuideChapterSpec>> guideChapters() {
        return Collections.unmodifiableMap(this.guideChapters);
    }

    public Map<String, Sourced<WorldgenSpec>> worldgen() {
        return Collections.unmodifiableMap(this.worldgen);
    }

    public Map<String, Sourced<ScriptExtensionSpec>> scripts() {
        return Collections.unmodifiableMap(this.scripts);
    }

    public Map<String, Sourced<Set<String>>> tags() {
        return Collections.unmodifiableMap(this.tags);
    }

    public Optional<SpeciesSpec> species(String id) {
        Sourced<SpeciesSpec> entry = this.species.get(id);
        return entry == null ? Optional.empty() : Optional.of(entry.value());
    }

    public boolean hasSpecies(String id) {
        return this.species.containsKey(id);
    }

    public Optional<BehaviorSpec> behavior(String id) {
        Sourced<BehaviorSpec> entry = this.behaviors.get(id);
        return entry == null ? Optional.empty() : Optional.of(entry.value());
    }

    public Optional<InheritanceRuleSpec> inheritanceRule(String id) {
        Sourced<InheritanceRuleSpec> entry = this.inheritanceRules.get(id);
        return entry == null ? Optional.empty() : Optional.of(entry.value());
    }

    public Optional<MachineSpec> machine(String id) {
        Sourced<MachineSpec> entry = this.machines.get(id);
        return entry == null ? Optional.empty() : Optional.of(entry.value());
    }

    public Optional<ProcessingRecipeSpec> recipe(String id) {
        Sourced<ProcessingRecipeSpec> entry = this.recipes.get(id);
        return entry == null ? Optional.empty() : Optional.of(entry.value());
    }

    public Optional<GuideChapterSpec> guideChapter(String id) {
        Sourced<GuideChapterSpec> entry = this.guideChapters.get(id);
        return entry == null ? Optional.empty() : Optional.of(entry.value());
    }

    public List<InheritanceRuleSpec> inheritanceRulesFor(String speciesId, String geneId, String mode) {
        ArrayList<InheritanceRuleSpec> result = new ArrayList<InheritanceRuleSpec>();
        for (Sourced<InheritanceRuleSpec> sourced : this.inheritanceRules.values()) {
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

    public List<GuideChapterSpec> guideChapterValues() {
        return this.guideChapters.values().stream().map(Sourced::value).toList();
    }

    public List<WorldgenSpec> worldgenValues() {
        return this.worldgen.values().stream().map(Sourced::value).toList();
    }

    public void clear() {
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
            Map<String, Sourced<Set<String>>> tags) {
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
        }
    }

    public Snapshot snapshotState() {
        return new Snapshot(this.geneCategories, this.genes, this.geneContributions, this.species, this.organs,
                this.dataTypes, this.behaviors, this.inheritanceRules, this.machines, this.recipes,
                this.guideChapters, this.worldgen, this.scripts, this.tags);
    }

    public void restoreState(Snapshot snapshot) {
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
    }
}

