package com.genecore.extension;

import com.genecore.api.AddonContext;
import com.genecore.api.AddonDescriptor;
import com.genecore.api.BehaviorSpec;
import com.genecore.api.ConfigQuery;
import com.genecore.api.ConfigSchemaSpec;
import com.genecore.api.ContentOrigin;
import com.genecore.api.ContentQuery;
import com.genecore.api.DataService;
import com.genecore.api.Diagnostic;
import com.genecore.api.ExtensionDataType;
import com.genecore.api.ExtensionOverrides;
import com.genecore.api.GeneCategorySpec;
import com.genecore.api.GeneEffectContribution;
import com.genecore.api.GeneSpec;
import com.genecore.api.GuideChapterSpec;
import com.genecore.api.GuidePageSpec;
import com.genecore.api.InheritanceRuleSpec;
import com.genecore.api.MachineSpec;
import com.genecore.api.MechanicHook;
import com.genecore.api.MechanicPoint;
import com.genecore.api.OrganSpec;
import com.genecore.api.ProcessingRecipeSpec;
import com.genecore.api.ScriptExtensionSpec;
import com.genecore.api.SpeciesSpec;
import com.genecore.api.TextureTarget;
import com.genecore.api.WorldgenSpec;
import com.genecore.extension.AddonJsonCodec;
import com.genecore.extension.ExtensionPlatform;
import com.genecore.extension.OverrideRegistry;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AddonSession
implements AddonContext {
    private final ExtensionPlatform platform;
    private final AddonDescriptor descriptor;
    private final ContentOrigin origin;
    private boolean closed;
    private boolean handlerError;
    final Map<String, GeneCategorySpec> geneCategories = new LinkedHashMap<String, GeneCategorySpec>();
    final Map<String, GeneSpec> genes = new LinkedHashMap<String, GeneSpec>();
    final Map<String, GeneEffectContribution> contributions = new LinkedHashMap<String, GeneEffectContribution>();
    final Map<String, SpeciesSpec> species = new LinkedHashMap<String, SpeciesSpec>();
    final Map<String, OrganSpec> organs = new LinkedHashMap<String, OrganSpec>();
    final Map<String, ExtensionDataType<?>> dataTypes = new LinkedHashMap();
    final Map<String, BehaviorSpec> behaviors = new LinkedHashMap<String, BehaviorSpec>();
    final Map<String, InheritanceRuleSpec> inheritanceRules = new LinkedHashMap<String, InheritanceRuleSpec>();
    final Map<String, MachineSpec> machines = new LinkedHashMap<String, MachineSpec>();
    final Map<String, ProcessingRecipeSpec> recipes = new LinkedHashMap<String, ProcessingRecipeSpec>();
    final Map<String, GuideChapterSpec> guideChapters = new LinkedHashMap<String, GuideChapterSpec>();
    final Map<String, WorldgenSpec> worldgen = new LinkedHashMap<String, WorldgenSpec>();
    final Map<String, ScriptExtensionSpec> scripts = new LinkedHashMap<String, ScriptExtensionSpec>();
    final Map<String, ConfigSchemaSpec> configSchemas = new LinkedHashMap<String, ConfigSchemaSpec>();
    final Map<String, Set<String>> tags = new LinkedHashMap<String, Set<String>>();
    final List<StagedTexture> textureOverrides = new ArrayList<StagedTexture>();
    final List<StagedDescription> descriptionOverrides = new ArrayList<StagedDescription>();
    final List<StagedMechanic> mechanicOverrides = new ArrayList<StagedMechanic>();
    private final ExtensionOverrides overrides = new SessionOverrides();

    record StagedTexture(TextureTarget target, String targetKey, String replacementKey, int priority) {
    }

    record StagedDescription(String translationKey, String text, int priority) {
    }

    record StagedMechanic(MechanicPoint point, String hookId, int priority, boolean replacesDefault,
            MechanicHook hook) {
    }

    AddonSession(ExtensionPlatform platform, AddonDescriptor descriptor) {
        this.platform = platform;
        this.descriptor = descriptor;
        this.origin = ContentOrigin.addonOrigin(descriptor.id(), descriptor.name());
    }

    @Override
    public String namespace() {
        return this.descriptor.id();
    }

    @Override
    public AddonDescriptor descriptor() {
        return this.descriptor;
    }

    @Override
    public ContentOrigin origin() {
        return this.origin;
    }

    @Override
    public ContentQuery content() {
        return this.platform.content();
    }

    @Override
    public ConfigQuery config() {
        return this.platform.config();
    }

    @Override
    public DataService data() {
        return this.platform.data();
    }

    @Override
    public ExtensionOverrides extensions() {
        return this.overrides;
    }

    /** Commits staged overrides after this session passed validation; called by ExtensionPlatform.freeze. */
    void commitOverrides(int order) {
        for (StagedTexture entry : this.textureOverrides) {
            OverrideRegistry.registerTexture(this.descriptor.id(), order, entry.target(), entry.targetKey(),
                    entry.replacementKey(), entry.priority());
        }
        for (StagedDescription entry : this.descriptionOverrides) {
            OverrideRegistry.registerDescription(this.descriptor.id(), order, entry.translationKey(), entry.text(),
                    entry.priority());
        }
        for (StagedMechanic entry : this.mechanicOverrides) {
            OverrideRegistry.registerMechanic(this.descriptor.id(), order, entry.point(), entry.hookId(),
                    entry.priority(), entry.replacesDefault(), entry.hook());
        }
    }

    private final class SessionOverrides implements ExtensionOverrides {
        @Override
        public String owner() {
            return AddonSession.this.descriptor.id();
        }

        @Override
        public void texture(TextureTarget target, String targetKey, String replacementKey, int priority) {
            if (!AddonSession.this.checkOpen("texture override")) {
                return;
            }
            if (target == null || targetKey == null || !ExtensionPlatform.isNamespacedId(targetKey.trim())) {
                AddonSession.this.reject("INVALID_TEXTURE_OVERRIDE", "texture target key must be namespace:path: " + targetKey);
                return;
            }
            if (replacementKey == null || !ExtensionPlatform.isNamespacedId(replacementKey.trim())) {
                AddonSession.this.reject("INVALID_TEXTURE_OVERRIDE", "replacement texture must be namespace:path: " + replacementKey);
                return;
            }
            AddonSession.this.textureOverrides.add(new StagedTexture(target, targetKey.trim(),
                    replacementKey.trim(), priority));
        }

        @Override
        public void description(String translationKey, String text, int priority) {
            if (!AddonSession.this.checkOpen("description override")) {
                return;
            }
            if (translationKey == null || translationKey.isBlank() || text == null) {
                AddonSession.this.reject("INVALID_DESCRIPTION_OVERRIDE", "description key and literal text are required");
                return;
            }
            AddonSession.this.descriptionOverrides.add(new StagedDescription(translationKey.trim(), text, priority));
        }

        @Override
        public void mechanic(MechanicPoint point, String hookId, int priority, MechanicHook hook,
                boolean replacesDefault) {
            if (!AddonSession.this.checkOpen("mechanic hook")) {
                return;
            }
            if (point == null || hookId == null || hookId.isBlank() || hook == null) {
                AddonSession.this.reject("INVALID_MECHANIC_OVERRIDE", "mechanic point, hook id and handler are required");
                return;
            }
            AddonSession.this.mechanicOverrides.add(new StagedMechanic(point, hookId.trim(), priority,
                    replacesDefault, hook));
        }
    }

    void close() {
        this.closed = true;
    }

    boolean handlerError() {
        return this.handlerError;
    }

    private boolean reject(String code, String message) {
        this.platform.diagnosticLog().error(code, this.descriptor.id(), message);
        return false;
    }

    private boolean uniqueId(String id, Map<String, ?> stageMap, String what) {
        if (this.closed) {
            return this.reject("ADDON_SESSION_CLOSED", "late registration of " + what + " after freeze/ready: " + id);
        }
        if (!ExtensionPlatform.isNamespacedId(id)) {
            return this.reject("INVALID_ID", what + " id must be namespace:path: " + id);
        }
        String namespace = id.substring(0, id.indexOf(58));
        if (!namespace.equals(this.descriptor.id())) {
            if (namespace.equals("genecore") || namespace.equals("minecraft")) {
                return this.reject("CORE_NAMESPACE_PROTECTED", what + " cannot use reserved namespace: " + id);
            }
            return this.reject("FOREIGN_NAMESPACE", what + " must live in addon namespace " + this.descriptor.id() + ": " + id);
        }
        if (stageMap.containsKey(id)) {
            return this.reject("DUPLICATE_ID", what + " already registered in this addon: " + id);
        }
        return true;
    }

    private boolean checkOpen(String what) {
        if (this.closed) {
            return this.reject("ADDON_SESSION_CLOSED", "late registration of " + what + " after freeze/ready");
        }
        return true;
    }

    @Override
    public boolean registerGeneCategory(GeneCategorySpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.geneCategories, "gene category")) {
            return false;
        }
        if (spec.displayNameKey().isBlank()) {
            return this.reject("INVALID_GENE_CATEGORY", "gene category displayNameKey is blank: " + spec.id());
        }
        this.geneCategories.put(spec.id(), spec);
        return true;
    }

    @Override
    public boolean registerGene(GeneSpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.genes, "gene")) {
            return false;
        }
        if (spec.category().isBlank()) {
            return this.reject("INVALID_GENE", "gene category is blank: " + spec.id());
        }
        if (spec.bandSize() < 1 || spec.bandSize() > 100) {
            return this.reject("INVALID_GENE", "bandSize must be in [1,100]: " + spec.id());
        }
        for (GeneSpec.EffectSpec effect : spec.effects()) {
            if (!ExtensionPlatform.isValidGeneEffectKind(effect.kind())) {
                return this.reject("INVALID_GENE_EFFECT", "unknown effect kind " + effect.kind() + " in " + spec.id());
            }
            if (Float.isFinite(effect.amount())) continue;
            return this.reject("INVALID_GENE_EFFECT", "non-finite amount in " + spec.id());
        }
        for (GeneSpec.ProductionSpec production : spec.production()) {
            if (!production.id().isBlank() && !production.proteinId().isBlank() && !production.outputItemId().isBlank() && production.outputCount() >= 1 && production.cycleTicks() >= 1 && production.nutrientCost() >= 0) continue;
            return this.reject("INVALID_PRODUCTION", "invalid production capability in gene " + spec.id());
        }
        this.genes.put(spec.id(), spec);
        return true;
    }

    @Override
    public boolean addGeneEffect(GeneEffectContribution contribution) {
        if (contribution == null || !this.uniqueId(contribution.id(), this.contributions, "gene effect")) {
            return false;
        }
        if (contribution.targetGeneId().isBlank()) {
            return this.reject("INVALID_GENE_EFFECT", "target gene is blank: " + contribution.id());
        }
        if (!ExtensionPlatform.isValidGeneEffectKind(contribution.kind())) {
            return this.reject("INVALID_GENE_EFFECT", "unknown effect kind " + contribution.kind());
        }
        if (!Float.isFinite(contribution.amount())) {
            return this.reject("INVALID_GENE_EFFECT", "non-finite amount: " + contribution.id());
        }
        this.contributions.put(contribution.id(), contribution);
        return true;
    }

    @Override
    public boolean registerSpecies(SpeciesSpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.species, "species")) {
            return false;
        }
        if (!ExtensionPlatform.isNamespacedId(spec.entityTypeId())) {
            return this.reject("INVALID_SPECIES", "entityTypeId must be namespace:path: " + spec.id());
        }
        if (spec.defaultGenes().isEmpty()) {
            return this.reject("INVALID_SPECIES", "species needs at least one default gene: " + spec.id());
        }
        this.species.put(spec.id(), spec);
        return true;
    }

    @Override
    public boolean registerOrgan(OrganSpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.organs, "organ")) {
            return false;
        }
        if (spec.slot().isBlank()) {
            return this.reject("INVALID_ORGAN", "organ slot is blank: " + spec.id());
        }
        this.organs.put(spec.id(), spec);
        return true;
    }

    @Override
    public boolean registerDataType(ExtensionDataType<?> dataType) {
        if (dataType == null || !this.uniqueId(dataType.id(), this.dataTypes, "data type")) {
            return false;
        }
        if (dataType.currentVersion() < 1) {
            return this.reject("INVALID_DATA_VERSION", "data type version must be >= 1: " + dataType.id());
        }
        this.dataTypes.put(dataType.id(), dataType);
        return true;
    }

    @Override
    public boolean registerBehavior(BehaviorSpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.behaviors, "behavior")) {
            return false;
        }
        if (spec.handler() == null) {
            return this.reject("INVALID_BEHAVIOR", "behavior handler is null: " + spec.id());
        }
        this.behaviors.put(spec.id(), spec);
        return true;
    }

    @Override
    public boolean registerInheritanceRule(InheritanceRuleSpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.inheritanceRules, "inheritance rule")) {
            return false;
        }
        if (spec.speciesIds().isEmpty()) {
            return this.reject("INVALID_INHERITANCE_RULE", "inheritance rule must name explicit species: " + spec.id());
        }
        if (!Float.isFinite(spec.chanceDelta())) {
            return this.reject("INVALID_INHERITANCE_RULE", "non-finite chanceDelta: " + spec.id());
        }
        this.inheritanceRules.put(spec.id(), spec);
        return true;
    }

    @Override
    public boolean registerMachine(MachineSpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.machines, "machine")) {
            return false;
        }
        if (spec.energyCapacity() <= 0 || spec.maxReceivePerTick() <= 0 || spec.idleEnergyPerTick() < 0 || spec.inputSlots() < 0 || spec.outputSlots() < 0) {
            return this.reject("INVALID_MACHINE", "invalid energy/slot values on machine " + spec.id());
        }
        this.machines.put(spec.id(), spec);
        return true;
    }

    @Override
    public boolean registerProcessingRecipe(ProcessingRecipeSpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.recipes, "processing recipe")) {
            return false;
        }
        if (spec.machineId().isBlank() || spec.inputs().isEmpty() || spec.outputs().isEmpty() || spec.energyTotal() < 0 || spec.durationTicks() < 1) {
            return this.reject("INVALID_RECIPE", "recipe needs machine, inputs, outputs, non-negative FE and duration >= 1: " + spec.id());
        }
        for (Map.Entry<String, Integer> entry : spec.inputs().entrySet()) {
            if (ExtensionPlatform.isNamespacedId(entry.getKey()) && entry.getValue() != null && entry.getValue() >= 1) continue;
            return this.reject("INVALID_RECIPE", "invalid input entry in " + spec.id());
        }
        for (Map.Entry<String, Integer> entry : spec.outputs().entrySet()) {
            if (ExtensionPlatform.isNamespacedId(entry.getKey()) && entry.getValue() != null && entry.getValue() >= 1) continue;
            return this.reject("INVALID_RECIPE", "invalid output entry in " + spec.id());
        }
        this.recipes.put(spec.id(), spec);
        return true;
    }

    @Override
    public boolean registerGuideChapter(GuideChapterSpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.guideChapters, "guide chapter")) {
            return false;
        }
        if (spec.pages().isEmpty()) {
            return this.reject("INVALID_GUIDE_CHAPTER", "guide chapter needs at least one page: " + spec.id());
        }
        LinkedHashSet<String> pageIds = new LinkedHashSet<String>();
        for (GuidePageSpec page : spec.pages()) {
            if (page == null || !this.uniqueId(page.id(), AddonSession.mapView(pageIds), "guide page")) {
                return false;
            }
            if (page.titleKey().isBlank() || page.bodyKey().isBlank()) {
                return this.reject("INVALID_GUIDE_CHAPTER", "guide page title/body keys must not be blank: " + page.id());
            }
            pageIds.add(page.id());
        }
        for (String prerequisite : spec.prerequisiteChapterIds()) {
            if (prerequisite != null && !prerequisite.isBlank() && !prerequisite.startsWith("genecore:")) continue;
            return this.reject("INVALID_GUIDE_CHAPTER", "guide chapter prerequisite must be an addon chapter id: " + prerequisite);
        }
        this.guideChapters.put(spec.id(), spec);
        return true;
    }

    private static Map<String, Object> mapView(Set<String> ids) {
        LinkedHashMap<String, Object> map = new LinkedHashMap<String, Object>();
        for (String id : ids) {
            map.put(id, Boolean.TRUE);
        }
        return map;
    }

    @Override
    public boolean registerWorldgen(WorldgenSpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.worldgen, "worldgen")) {
            return false;
        }
        if (spec.weight() <= 0) {
            return this.reject("INVALID_WORLDGEN", "worldgen weight must be positive: " + spec.id());
        }
        switch (spec.kind()) {
            case "STRUCTURE": 
            case "BIOME": 
            case "FEATURE": 
            case "SPAWN_RULE": {
                break;
            }
            default: {
                return this.reject("INVALID_WORLDGEN", "unknown worldgen kind " + spec.kind() + " for " + spec.id());
            }
        }
        this.worldgen.put(spec.id(), spec);
        return true;
    }

    @Override
    public boolean registerConfig(ConfigSchemaSpec spec) {
        if (spec == null || !this.checkOpen("config schema")) {
            return false;
        }
        if (!ExtensionPlatform.isNamespacedId(spec.schemaId())) {
            return this.reject("INVALID_CONFIG_SCHEMA_ID", "config schema must be namespace:path: " + spec.schemaId());
        }
        String ns = spec.schemaId().substring(0, spec.schemaId().indexOf(58));
        if (!ns.equals(this.descriptor.id())) {
            return this.reject("FOREIGN_NAMESPACE", "config schema must live in addon namespace: " + spec.schemaId());
        }
        if (this.configSchemas.containsKey(spec.schemaId())) {
            return this.reject("DUPLICATE_CONFIG_SCHEMA", "duplicate config schema: " + spec.schemaId());
        }
        this.configSchemas.put(spec.schemaId(), spec);
        return true;
    }

    @Override
    public boolean registerScript(ScriptExtensionSpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.scripts, "script")) {
            return false;
        }
        if (spec.entrypoint().isBlank()) {
            return this.reject("INVALID_SCRIPT", "script entrypoint is blank: " + spec.id());
        }
        this.scripts.put(spec.id(), spec);
        this.platform.diagnosticLog().warn("SCRIPT_ENGINE_UNAVAILABLE", this.descriptor.id(), "script descriptor " + spec.id() + " indexed only; no script engine is bundled in API 1.x");
        return true;
    }

    @Override
    public boolean registerTag(String tag, Set<String> contentIds) {
        if (tag == null || !this.checkOpen("tag")) {
            return false;
        }
        if (!ExtensionPlatform.isNamespacedId(tag)) {
            return this.reject("INVALID_TAG", "tag must be namespace:path: " + tag);
        }
        if (!tag.substring(0, tag.indexOf(58)).equals(this.descriptor.id())) {
            return this.reject("FOREIGN_NAMESPACE", "tag must live in addon namespace: " + tag);
        }
        if (this.tags.containsKey(tag)) {
            return this.reject("DUPLICATE_TAG", "duplicate tag: " + tag);
        }
        this.tags.put(tag, contentIds == null ? Set.of() : Set.copyOf(contentIds));
        return true;
    }

    @Override
    public boolean registerJsonData(String fileName, JsonObject data) {
        if (!this.checkOpen("JSON data")) {
            return false;
        }
        try {
            return AddonJsonCodec.decode(this, fileName, data);
        }
        catch (RuntimeException ex) {
            return this.reject("JSON_INVALID", (fileName == null ? "<json>" : fileName) + ": " + ex.getClass().getSimpleName() + ": " + ex.getMessage());
        }
    }

    @Override
    public boolean registerJson(String fileName, String json) {
        if (!this.checkOpen("JSON data")) {
            return false;
        }
        try {
            JsonObject object = JsonParser.parseString(json == null ? "" : json).getAsJsonObject();
            return this.registerJsonData(fileName, object);
        }
        catch (RuntimeException ex) {
            return this.reject("JSON_PARSE_ERROR", (fileName == null ? "<json>" : fileName) + ": " + ex.getMessage());
        }
    }

    @Override
    public void report(Diagnostic diagnostic) {
        if (diagnostic != null) {
            this.platform.diagnostics().add(diagnostic.source().isBlank() ? new Diagnostic(diagnostic.severity(), diagnostic.code(), this.descriptor.id(), diagnostic.message()) : diagnostic);
        }
    }

    void markHandlerError() {
        this.handlerError = true;
    }
}

