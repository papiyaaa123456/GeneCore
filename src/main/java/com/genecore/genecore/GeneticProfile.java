package com.genecore.genecore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.genecore.foundation.animal.AnimalMigration;
import com.genecore.foundation.core.FoundationVersion;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.Genome;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
/**
 * Mutable genetic profile attached to a living entity. Stored server side, synchronised to clients
 * for rendering layers and serialised to NBT through {@link #CODEC}.
 *
 * <p>Stage 19 (unified animal data): the profile is also the persisted animal genetic record. It now
 * carries an explicit {@code schema_version}, the biological unique id ({@code individual_id}, bound
 * to the entity UUID on join) and a monotonic {@code expression_version} that is bumped on every
 * genetic change (edit, mutation, combination change, growth stage change) and
 * acts as the expression cache invalidation key. Old saves without these fields decode with safe
 * defaults and are migrated to the current schema in the constructor.</p>
 */
public final class GeneticProfile {
    public static final Codec<GeneticProfile> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            GeneInstance.CODEC.listOf().fieldOf("genes").forGetter(GeneticProfile::copyGenes),
            Codec.INT.optionalFieldOf("mutations", 0).forGetter(GeneticProfile::mutationCount),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("mutation_sources", Map.of())
                    .forGetter(GeneticProfile::copyMutationSources),
            Codec.STRING.optionalFieldOf("last_mutation_gene", "").forGetter(GeneticProfile::lastMutationGene),
            Codec.STRING.optionalFieldOf("combination_id", "").forGetter(GeneticProfile::combinationId),
            Codec.STRING.optionalFieldOf("combination_source", "").forGetter(GeneticProfile::combinationSource),
            // ---- Stage 19 unified animal data fields (optional for legacy saves) ----
            Codec.INT.optionalFieldOf("schema_version", FoundationVersion.LEGACY_PROFILE_SCHEMA)
                    .forGetter(GeneticProfile::schemaVersion),
            Codec.STRING.optionalFieldOf("individual_id", "").forGetter(GeneticProfile::individualId),
            Codec.INT.optionalFieldOf("expression_version", 0).forGetter(GeneticProfile::expressionVersion),
            // ---- Stage 20 individual traits (optional for old saves) ----
            Codec.STRING.optionalFieldOf("personality", "GENTLE").forGetter(GeneticProfile::personalityName)
    ).apply(inst, GeneticProfile::new));

    public static final StreamCodec<FriendlyByteBuf, GeneticProfile> STREAM_CODEC = StreamCodec.of(
            (buf, profile) -> {
                buf.writeVarInt(profile.genes.size());
                for (GeneInstance gi : profile.genes) {
                    buf.writeUtf(gi.geneId());
                    buf.writeBoolean(gi.active());
                }
                buf.writeVarInt(profile.mutationCount);
                buf.writeVarInt(profile.mutationSources.size());
                for (Map.Entry<String, String> entry : profile.mutationSources.entrySet()) {
                    buf.writeUtf(entry.getKey(), 128);
                    buf.writeUtf(entry.getValue(), 64);
                }
                buf.writeUtf(profile.lastMutationGene, 128);
                buf.writeUtf(profile.combinationId, 64);
                buf.writeUtf(profile.combinationSource, 64);
                // Stage 19 unified animal data fields.
                buf.writeUtf(profile.individualId, 64);
                buf.writeVarInt(profile.expressionVersion);
                buf.writeVarInt(profile.schemaVersion);
                // Stage 20 individual traits (organ states removed in v1.0 P2).
                buf.writeUtf(profile.personality, 32);
                // Stage 01: server-authoritative resolved phenotype synchronized as one immutable object.
                buf.writeBoolean(profile.resolvedPhenotype != null);
                if (profile.resolvedPhenotype != null) {
                    com.genecore.foundation.phenotype.PhenotypeWireCodec.encode(buf, profile.resolvedPhenotype);
                }
            },
            buf -> {
                int n = readStreamCount(buf, 4096, "genes");
                List<GeneInstance> genes = new ArrayList<>(n);
                for (int i = 0; i < n; i++) {
                    genes.add(new GeneInstance(buf.readUtf(), buf.readBoolean()));
                }
                int mutations = buf.readVarInt();
                int mapSize = readStreamCount(buf, 64, "mutation_sources");
                Map<String, String> sources = new LinkedHashMap<>();
                for (int i = 0; i < mapSize; i++) {
                    sources.put(buf.readUtf(128), buf.readUtf(64));
                }
                String lastGene = buf.readUtf(128);
                String comboId = buf.readUtf(64);
                String comboSource = buf.readUtf(64);
                String individualId = buf.readUtf(64);
                int expressionVersion = buf.readVarInt();
                int schemaVersion = buf.readVarInt();
                String personality = buf.readUtf(32);
                GeneticProfile decoded = new GeneticProfile(genes, mutations, sources, lastGene, comboId, comboSource,
                        schemaVersion, individualId, expressionVersion, personality);
                if (buf.readBoolean()) {
                    decoded.resolvedPhenotype = com.genecore.foundation.phenotype.PhenotypeWireCodec.decode(buf);
                }
                return decoded;
            });

    private final List<GeneInstance> genes;
    private final Map<String, String> mutationSources;
    private int mutationCount;
    /** Persisted last explicit mutation event. */
    private String lastMutationGene = "";
    /** Stage 12 combination id and the traceable event that produced/observed it. */
    private String combinationId = "";
    private String combinationSource = "";
    /** Stage 19: persisted schema version of this profile (migrated on load). */
    private final int schemaVersion;
    /** Stage 19: biological unique id (bound to the entity UUID); "" while unbound. */
    private String individualId = "";
    /** Stage 19: monotonic expression version; bumps on every genetic change. */
    private int expressionVersion = 1;

    /** Stage 20: individual personality (stored as enum name; never derived from genes). */
    private String personality = "GENTLE";

    /** Transient runtime counters (not serialised). */
    public transient int tickCounter;
    public transient boolean forceRefresh = true;
    /** Stage 02: transient per-entity ability cooldown/last-run state (never serialised). */
    private transient final com.genecore.foundation.ability.AbilityRuntimeState abilityRuntime =
            new com.genecore.foundation.ability.AbilityRuntimeState();

    public com.genecore.foundation.ability.AbilityRuntimeState abilityRuntime() {
        return this.abilityRuntime;
    }
    /** Stage 01: last resolved phenotype (server computed, client received through STREAM_CODEC). */
    private transient com.genecore.foundation.phenotype.ResolvedPhenotype resolvedPhenotype;

    public com.genecore.foundation.phenotype.ResolvedPhenotype resolvedPhenotype() {
        return this.resolvedPhenotype;
    }

    public void setResolvedPhenotype(com.genecore.foundation.phenotype.ResolvedPhenotype phenotype) {
        this.resolvedPhenotype = phenotype;
    }

    public com.genecore.foundation.phenotype.ResolvedAppearance resolvedAppearance() {
        return this.resolvedPhenotype == null ? null : this.resolvedPhenotype.appearance();
    }

    public GeneticProfile() {
        this(new ArrayList<>(), 0);
    }

    public GeneticProfile(List<GeneInstance> genes, int mutationCount) {
        this(genes, mutationCount, Map.of());
    }

    public GeneticProfile(List<GeneInstance> genes, int mutationCount, Map<String, String> mutationSources) {
        this(genes, mutationCount, mutationSources, "", "", "", FoundationVersion.LEGACY_PROFILE_SCHEMA, "", 1);
    }

    public GeneticProfile(List<GeneInstance> genes, int mutationCount, Map<String, String> mutationSources,
            String lastMutationGene, String combinationId, String combinationSource, int schemaVersion,
            String individualId, int expressionVersion) {
        this(genes, mutationCount, mutationSources, lastMutationGene, combinationId, combinationSource,
                schemaVersion, individualId, expressionVersion, "GENTLE");
    }

    /** Canonical constructor: also used by {@link #CODEC} and {@link #STREAM_CODEC}. */
    public GeneticProfile(List<GeneInstance> genes, int mutationCount, Map<String, String> mutationSources,
            String lastMutationGene, String combinationId, String combinationSource, int schemaVersion,
            String individualId, int expressionVersion, String personality) {
        this.genes = new ArrayList<>(genes);
        this.mutationCount = mutationCount;
        this.mutationSources = new LinkedHashMap<>();
        if (mutationSources != null) {
            for (Map.Entry<String, String> entry : mutationSources.entrySet()) {
                Gene gene = GeneCatalog.get(entry.getKey());
                if (gene != null && entry.getValue() != null && !entry.getValue().isBlank()) {
                    this.mutationSources.put(gene.id(), entry.getValue());
                }
            }
        }
        Gene lastGene = GeneCatalog.get(lastMutationGene);
        if (lastGene != null) {
            this.lastMutationGene = lastGene.id();
        }
        // ---- Stage 19 animal data migration: safe defaults for legacy rows ----
        int rawSchemaVersion = schemaVersion;
        this.schemaVersion = AnimalMigration.migrateProfileSchema(schemaVersion);
        this.individualId = individualId == null ? "" : individualId.trim();
        this.expressionVersion = AnimalMigration.resolveExpressionVersion(expressionVersion);
        com.genecore.compat.CombinationGene combo = com.genecore.compat.CombinationGeneRegistry.get(combinationId);
        if (combo != null && combo.matches(this.allGeneIds())) {
            this.combinationId = combo.id();
            String safeSource = combinationSource == null || combinationSource.isBlank()
                    ? com.genecore.compat.CombinationEngine.SOURCE_LEGACY_LOAD
                    : (combinationSource.length() <= 64 ? combinationSource : combinationSource.substring(0, 64));
            this.combinationSource = safeSource;
        } else if (combo != null || (combinationId != null && !combinationId.isBlank())) {
            // Stored combination no longer matches the loaded genotype; never keep stale data.
            this.combinationId = "";
            this.combinationSource = "";
        } else if (rawSchemaVersion < com.genecore.foundation.core.FoundationVersion.GENETIC_PROFILE_SCHEMA) {
            // Backwards-compatible load of pre-Stage-12 / pre-Stage-19 profiles: derive a real match if one
            // exists. Current-schema rows keep their stored (possibly empty) combination untouched so that
            // decoding is side-effect free and does not bump the expression version.
            com.genecore.compat.CombinationEngine.apply(this,
                    com.genecore.compat.CombinationEngine.SOURCE_LEGACY_LOAD);
        }
        this.personality = com.genecore.foundation.animal.Personality.byName(personality).name();
    }

    /** Persisted personality name. */
    public String personalityName() {
        return this.personality;
    }

    public com.genecore.foundation.animal.Personality personality() {
        return com.genecore.foundation.animal.Personality.byName(this.personality);
    }

    public void setPersonality(com.genecore.foundation.animal.Personality value) {
        this.personality = (value == null ? com.genecore.foundation.animal.Personality.DEFAULT : value).name();
    }

    private List<GeneInstance> copyGenes() {
        return new ArrayList<>(this.genes);
    }

    private Map<String, String> copyMutationSources() {
        return new LinkedHashMap<>(this.mutationSources);
    }

    /** Persisted schema version (legacy rows are migrated to the current schema on load). */
    public int schemaVersion() {
        return this.schemaVersion;
    }

    /** Biological unique id of the animal; "" while not yet bound to an entity. */
    public String individualId() {
        return this.individualId;
    }

    /** Binds the biological unique id (entity UUID). Returns true when the id changed. */
    public boolean setIndividualId(String id) {
        String safe = id == null ? "" : id.trim();
        if (safe.equals(this.individualId)) {
            return false;
        }
        this.individualId = safe;
        return true;
    }

    /** Monotonic expression version; part of the expression cache key. */
    public int expressionVersion() {
        return this.expressionVersion;
    }

    /** Explicitly bumps the expression version (used after growth stage changes etc.). */
    public int bumpExpressionVersion() {
        this.expressionVersion = Math.max(1, this.expressionVersion + 1);
        this.forceRefresh = true;
        return this.expressionVersion;
    }

    /** Marks the genome as changed: bumps the expression version and requests a refresh. */
    private void markGenomeChanged() {
        this.expressionVersion = Math.max(1, this.expressionVersion + 1);
        this.forceRefresh = true;
    }

    /** Snapshot of the genome (alleles) in the unified foundation model. */
    public Genome genome() {
        List<GeneAllele> alleles = new ArrayList<>(this.genes.size());
        for (GeneInstance gi : this.genes) {
            alleles.add(new GeneAllele(gi.geneId(), gi.active()));
        }
        return new Genome(alleles);
    }

    /** Builds a profile from a unified genome snapshot (e.g. when releasing a hosted animal). */
    public static GeneticProfile fromGenome(Genome genome) {
        Genome safe = genome == null ? Genome.empty() : genome;
        List<GeneInstance> instances = new ArrayList<>(safe.size());
        for (GeneAllele allele : safe.alleles()) {
            instances.add(new GeneInstance(allele.geneId(), allele.active()));
        }
        return new GeneticProfile(instances, 0, Map.of());
    }


    public String combinationId() {
        return this.combinationId;
    }

    public String combinationSource() {
        return this.combinationSource;
    }

    public boolean hasCombination(String id) {
        return id != null && !id.isEmpty() && this.combinationId.equals(id);
    }

    /** Stores a validated combination id and its traceable source; null clears both fields. */
    public void setCombination(String id, String source) {
        String newId = "";
        String newSource = "";
        if (id != null && com.genecore.compat.CombinationGeneRegistry.exists(id)) {
            newId = id;
            String safeSource = source == null || source.isBlank()
                    ? com.genecore.compat.CombinationEngine.SOURCE_LEGACY_LOAD : source;
            newSource = safeSource.length() <= 64 ? safeSource : safeSource.substring(0, 64);
        }
        if (!newId.equals(this.combinationId) || !newSource.equals(this.combinationSource)) {
            this.combinationId = newId;
            this.combinationSource = newSource;
            this.markGenomeChanged();
        }
    }

    public Map<String, String> mutationSources() {
        return Collections.unmodifiableMap(this.mutationSources);
    }

    public String mutationSource(String geneId) {
        Gene gene = GeneCatalog.get(geneId);
        return gene == null ? "" : this.mutationSources.getOrDefault(gene.id(), "");
    }

    /** Records which explicit event introduced a mutation gene (for traceability). */
    public void recordMutationResult(String geneId, String source) {
        Gene gene = GeneCatalog.get(geneId);
        if (gene == null || source == null || source.isBlank()) {
            return;
        }
        this.mutationSources.put(gene.id(), source);
        this.lastMutationGene = gene.id();
        this.markGenomeChanged();
    }

    public String lastMutationGene() {
        return this.lastMutationGene;
    }


    public void clearLastMutationInfo() {
        this.lastMutationGene = "";
    }

    public List<GeneInstance> genes() {
        return Collections.unmodifiableList(this.genes);
    }

    public boolean isEmpty() {
        return this.genes.isEmpty();
    }

    public int size() {
        return this.genes.size();
    }

    public int mutationCount() {
        return this.mutationCount;
    }

    public void addMutationCount(int delta) {
        this.mutationCount = Math.max(0, this.mutationCount + delta);
    }

    public GeneInstance get(String geneId) {
        String path = GeneCatalog.normalize(geneId);
        for (GeneInstance gi : this.genes) {
            if (gi.geneId().equals(path)) {
                return gi;
            }
        }
        return null;
    }

    public boolean hasGene(String geneId) {
        return this.get(geneId) != null;
    }

    public boolean isActive(String geneId) {
        GeneInstance gi = this.get(geneId);
        return gi != null && gi.active();
    }

    /**
     * Active and allowed to affect the visual appearance/3D model. Function-only genes are
     * deliberately excluded so embryo previews and living models ignore them.
     */
    public boolean isAppearanceActive(String geneId) {
        if (!this.isActive(geneId)) {
            return false;
        }
        com.genecore.foundation.gene.GeneDefinition definition =
                com.genecore.foundation.gene.GeneRegistry.get(geneId);
        return definition == null || definition.changesAppearance();
    }

    /**
     * Active and allowed to affect gameplay functions (attributes, effects, production,
     * environment, metabolism). Appearance-only genes are deliberately excluded.
     */
    public boolean isFunctionActive(String geneId) {
        if (!this.isActive(geneId)) {
            return false;
        }
        com.genecore.foundation.gene.GeneDefinition definition =
                com.genecore.foundation.gene.GeneRegistry.get(geneId);
        return definition == null || definition.changesFunction();
    }

    public List<String> activeGeneIds() {
        List<String> list = new ArrayList<>();
        for (GeneInstance gi : this.genes) {
            if (gi.active()) {
                list.add(gi.geneId());
            }
        }
        return list;
    }

    public List<String> allGeneIds() {
        List<String> list = new ArrayList<>(this.genes.size());
        for (GeneInstance gi : this.genes) {
            list.add(gi.geneId());
        }
        return list;
    }

    /**
     * Adds a gene if compatible with the species and not already present. Returns false if rejected
     * (unknown gene, incompatible species, conflict with an already present gene, or duplicate).
     */
    public boolean addGene(String geneId, String speciesId) {
        Gene gene = GeneCatalog.get(geneId);
        if (gene == null || this.hasGene(gene.id())) {
            return false;
        }
        if (speciesId != null && !gene.isCompatibleWith(speciesId)) {
            return false;
        }
        for (GeneInstance existing : this.genes) {
            if (conflicts(gene.id(), existing.geneId())) {
                return false;
            }
        }
        this.genes.add(new GeneInstance(gene.id(), false));
        this.markGenomeChanged();
        com.genecore.compat.CombinationEngine.apply(this, com.genecore.compat.CombinationEngine.SOURCE_GENE_EDITING);
        return true;
    }

    /**
     * Adds a gene without the conflict check (used for breeding / embryos): conflicting genes may
     * coexist in the genotype, expression then resolves them deterministically in genome order.
     */
    public boolean addInherited(String geneId) {
        Gene gene = GeneCatalog.get(geneId);
        if (gene == null || this.hasGene(gene.id())) {
            return false;
        }
        this.genes.add(new GeneInstance(gene.id(), false));
        this.markGenomeChanged();
        com.genecore.compat.CombinationEngine.apply(this, com.genecore.compat.CombinationEngine.SOURCE_GENE_EDITING);
        return true;
    }

    public boolean removeGene(String geneId) {
        String path = GeneCatalog.normalize(geneId);
        boolean removed = this.genes.removeIf(gi -> gi.geneId().equals(path));
        if (removed) {
            this.markGenomeChanged();
            com.genecore.compat.CombinationEngine.apply(this, com.genecore.compat.CombinationEngine.SOURCE_GENE_EDITING);
        }
        return removed;
    }

    public void clear() {
        this.genes.clear();
        this.mutationCount = 0;
        this.mutationSources.clear();
        this.clearLastMutationInfo();
        this.combinationId = "";
        this.combinationSource = "";
        this.markGenomeChanged();
    }

    public boolean conflictsWithAny(String geneId) {
        for (GeneInstance gi : this.genes) {
            if (conflicts(geneId, gi.geneId())) {
                return true;
            }
        }
        return false;
    }

    public static boolean conflicts(String geneA, String geneB) {
        // Stage 12: all pair compatibility lives in GeneCompatibilityRules.
        return com.genecore.compat.GeneCompatibilityRules.isConflict(geneA, geneB);
    }

    /** Replaces the active flag of genes; returns true if any flag changed. */
    boolean updateActiveStates(Set<String> activeIds) {
        boolean changed = false;
        for (int i = 0; i < this.genes.size(); i++) {
            GeneInstance gi = this.genes.get(i);
            boolean shouldBeActive = activeIds.contains(gi.geneId());
            if (gi.active() != shouldBeActive) {
                this.genes.set(i, gi.withActive(shouldBeActive));
                changed = true;
            }
        }
        return changed;
    }

    /** Returns a deep copy. */
    public GeneticProfile copy() {
        GeneticProfile copy = new GeneticProfile(this.copyGenes(), this.mutationCount,
                this.copyMutationSources());
        copy.tickCounter = this.tickCounter;
        copy.forceRefresh = this.forceRefresh;
        copy.lastMutationGene = this.lastMutationGene;
        copy.combinationId = this.combinationId;
        copy.combinationSource = this.combinationSource;
        copy.individualId = this.individualId;
        copy.expressionVersion = this.expressionVersion;
        copy.personality = this.personality;
        copy.resolvedPhenotype = this.resolvedPhenotype;
        return copy;
    }

    /** Unique signature used for codex record de-duplication. */
    public String signature() {
        Set<String> ids = new LinkedHashSet<>(this.allGeneIds());
        List<String> sorted = new ArrayList<>(ids);
        Collections.sort(sorted);
        return String.join(",", sorted);
    }

    private static int readStreamCount(FriendlyByteBuf buf, int max, String field) {
        int n = buf.readVarInt();
        if (n < 0 || n > max) {
            throw new io.netty.handler.codec.DecoderException(
                    "GeneticProfile payload " + field + " count out of bounds: " + n + " (max " + max + ")");
        }
        return n;
    }
}
