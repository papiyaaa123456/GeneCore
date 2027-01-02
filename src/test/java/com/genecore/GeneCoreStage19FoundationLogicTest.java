package com.genecore;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.genecore.foundation.animal.AnimalData;
import com.genecore.foundation.animal.AnimalMigration;
import com.genecore.foundation.animal.GrowthStageId;
import com.genecore.foundation.biology.MetabolismProfile;
import com.genecore.foundation.biology.ProteinAmount;
import com.genecore.foundation.biology.ProteinDefinition;
import com.genecore.foundation.biology.ProteinRegistry;
import com.genecore.foundation.biology.RnaTransientPool;
import com.genecore.foundation.biology.RnaTranscript;
import com.genecore.foundation.core.EnvironmentRequirement;
import com.genecore.foundation.core.FoundationVersion;
import com.genecore.foundation.core.GeneCategory;
import com.genecore.foundation.core.ItemAmount;
import com.genecore.foundation.core.ProductionCapability;
import com.genecore.foundation.core.ProductionState;
import com.genecore.foundation.dna.DnaSample;
import com.genecore.foundation.dna.DnaSampleService;
import com.genecore.foundation.expression.AppearanceProfile;
import com.genecore.foundation.expression.ExpressionCache;
import com.genecore.foundation.expression.ExpressionCacheKey;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.expression.ExpressionService;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneMetadata;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.gene.Genome;
import com.genecore.foundation.production.ChamberLocation;
import com.genecore.foundation.production.HostedAnimalData;
import com.genecore.foundation.production.HostingRegistry;
import com.genecore.foundation.production.ProductionEnvironment;
import com.genecore.foundation.production.ProductionSettlement;
import com.genecore.foundation.runtime.GenomeBridge;
import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;
import com.genecore.genecore.GeneInstance;
import com.genecore.genecore.GeneType;
import com.genecore.genecore.GeneticProfile;
import com.genecore.genecore.GrowthStage;
import com.genecore.genecore.MutationRiskEngine;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;

import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Stage 19 Foundation Refactor pure-Java logic tests. No Minecraft launch, no world, no registries
 * beyond codecs/IO. Covers the unified gene registry + metadata, DNA/RNA/protein models, unified
 * expression service + cache invalidation, removed stability model, animal data migration, legacy profile
 * codec/stream compatibility, hosting registry and event-driven production settlement.
 */
public final class GeneCoreStage19FoundationLogicTest {
    private static int passed;

    private GeneCoreStage19FoundationLogicTest() {
    }

    private static void check(boolean condition, String name) {
        if (!condition) {
            throw new AssertionError("Stage 19 check failed: " + name);
        }
        passed++;
    }

    private static void eq(Object expected, Object actual, String name) {
        check(expected == null ? actual == null : expected.equals(actual),
                name + " (expected " + expected + ", got " + actual + ")");
    }

    public static void main(String[] args) {
        // Mirror mod startup: item registration loads the legacy gene catalog, whose static
        // initialiser wires the 21 built-in genes into the unified GeneRegistry.
        GeneCatalog.all();
        geneRegistryChecks();
        genomeAndDnaChecks();
        proteinAndRnaChecks();
        expressionAndCacheChecks();
        removedStabilityChecks();
        animalDataAndMigrationChecks();
        hostingRegistryChecks();
        productionSettlementChecks();
        legacyIntegrationChecks();
        System.out.println("Stage19FoundationLogicTest passed: " + passed + " checks");
    }

    // ------------------------------------------------------------------ registry
    private static void geneRegistryChecks() {
        eq(50, GeneRegistry.size(), "registry holds the 50 v1.0 P1 genes");
        eq(50, GeneCatalog.all().size(), "legacy catalog holds 50 v1.0 P1 genes");
        eq(50, GeneRegistry.ids().size(), "registry ids list size");
        eq("crystal", GeneRegistry.ids().get(8), "registry preserves catalog registration order");

        for (Gene gene : GeneCatalog.all()) {
            GeneDefinition def = GeneRegistry.get(gene.id());
            check(def != null, "definition mirrored for " + gene.id());
            eq(gene.id(), def.id(), "id parity " + gene.id());
            eq(gene.sourceSpecies(), def.sourceSpecies(), "species parity " + gene.id());
            eq(gene.compatibleSpecies(), def.compatibleSpecies(), "compatibility parity " + gene.id());
            eq(gene.conflicts(), def.conflicts(), "conflict set parity " + gene.id());
            eq(gene.bandSize(), def.bandSize(), "band size parity " + gene.id());
            eq(gene.bandColor(), def.bandColor(), "band color parity " + gene.id());
            eq(gene.mutation(), def.mutationOnly(), "mutation-only parity " + gene.id());
            eq(gene.category(), def.category(), "category parity " + gene.id());
            eq(gene.metadata(), def.metadata(), "metadata parity " + gene.id());
            eq(gene.definition(), def, "definition() equals registered definition " + gene.id());
            eq(gene.id(), GeneCatalog.normalize(gene.fullId()), "full id normalisation " + gene.id());
            eq(gene.fullId(), def.fullId(), "full id parity " + gene.id());
            check(def.metadata() != null, "metadata present " + gene.id());
            for (ProductionCapability cap : def.productionCapabilities()) {
                eq(gene.id(), cap.sourceGene(), "production capability owned by " + gene.id());
                check(cap.cycleTicks() >= ProductionCapability.MIN_CYCLE_TICKS, "cycleTicks bounded " + cap.id());
            }
        }
        check(GeneRegistry.get("genecore:crystal") != null, "registry resolves namespaced id");
        eq(GeneRegistry.get("crystal"), GeneRegistry.require("genecore:crystal"), "require == get");

        // metadata spot checks
        check(GeneRegistry.get("crystal").mutationCandidate(), "crystal metadata marks a mutation candidate");
        eq(GeneMetadata.DEFAULT, new GeneMetadata(false, java.util.List.of(), java.util.List.of(),
                java.util.List.of(), java.util.List.of()), "empty metadata equals default");
        check(GeneRegistry.get("crystal").appearanceTraits().contains("crystal"), "crystal appearance trait");
        check(GeneRegistry.get("crystal").productionCapabilities().stream()
                        .anyMatch(c -> c.outputItemId().equals("minecraft:amethyst_shard")),
                "crystal production capability retained after organ runtime removal");
        check(GeneRegistry.get("chicken_lay_egg").effects().stream()
                .anyMatch(e -> e.kind() == com.genecore.foundation.core.GeneEffect.Kind.ABILITY
                        && e.target().equals("lay_egg")), "chicken_lay_egg ability effect");
        eq(13, countGenesWithProduction(), "exactly thirteen genes grant a production capability");
        eq(13, totalProductionCapabilities(), "thirteen production capabilities in total");

        // mutation pool / natural genes / categories parity with the legacy facade
        Set<String> legacyPool = new HashSet<>();
        for (Gene g : GeneCatalog.mutationPool()) {
            legacyPool.add(g.id());
        }
        Set<String> registryPool = new HashSet<>();
        for (GeneDefinition d : GeneRegistry.mutationPool()) {
            registryPool.add(d.id());
        }
        eq(legacyPool, registryPool, "mutation pool parity");
        eq(20, registryPool.size(), "mutation pool size 20 (11 mutation-class + 6 core + 3 variants)");
        for (String species : GeneCatalog.SUPPORTED_SPECIES) {
            Set<String> legacyNatural = new HashSet<>();
            for (Gene g : GeneCatalog.naturalGenesOf(species)) {
                legacyNatural.add(g.id());
            }
            Set<String> registryNatural = new HashSet<>();
            for (GeneDefinition d : GeneRegistry.naturalGenesOf(species)) {
                registryNatural.add(d.id());
            }
            eq(legacyNatural, registryNatural, "natural genes parity " + species);
        }
        for (Gene gene : GeneCatalog.all()) {
            eq(GeneCatalog.isMutationCandidate(gene.id()), GeneRegistry.get(gene.id()).mutationCandidate(),
                    "mutationCandidate parity " + gene.id());
        }
        eq(11, GeneRegistry.byCategory(GeneCategory.fromLegacyName("MUTATION")).size(), "mutation-only category size");
        Set<String> chickenCompatible = new HashSet<>();
        for (GeneDefinition d : GeneRegistry.compatibleWith("minecraft:chicken")) {
            chickenCompatible.add(d.id());
        }
        check(chickenCompatible.contains("luminous") && chickenCompatible.contains("crystal")
                        && chickenCompatible.contains("thorn_armor"),
                "chicken-compatible set includes luminous, crystal and all-species thorn_armor");
        check(!chickenCompatible.contains("sheep_wool"),
                "chicken-compatible set excludes sheep-restricted genes");

        // conflict declarations are symmetric in the merged view
        for (GeneDefinition def : GeneRegistry.all()) {
            for (String other : def.conflicts()) {
                GeneDefinition otherDef = GeneRegistry.get(other);
                check(otherDef != null, "conflicted gene exists " + other);
                check(def.conflictsWith(other) || otherDef.conflictsWith(def.id()),
                        "conflict pair resolvable " + def.id() + "/" + other);
            }
        }

        // back-compat 8-arg Gene constructor defaults to empty metadata
        Gene plain = new Gene("legacy_probe", "minecraft:cow", GeneType.PHYSICAL, Set.of(), Set.of(),
                500, 0xFFFFFF, false);
        eq(GeneMetadata.DEFAULT, plain.metadata(), "8-arg Gene constructor uses default metadata");
        eq(GeneCategory.PHYSICAL, plain.category(), "category from GeneType");
    }

    private static int countGenesWithProduction() {
        int n = 0;
        for (GeneDefinition d : GeneRegistry.all()) {
            if (!d.productionCapabilities().isEmpty()) {
                n++;
            }
        }
        return n;
    }

    private static int totalProductionCapabilities() {
        int n = 0;
        for (GeneDefinition d : GeneRegistry.all()) {
            n += d.productionCapabilities().size();
        }
        return n;
    }

    // ------------------------------------------------------------------ genome + DNA
    private static void genomeAndDnaChecks() {
        Genome genome = new Genome(List.of(
                new GeneAllele("crystal", true),
                new GeneAllele("luminous", false)));
        eq(2, genome.size(), "genome size");
        eq(1, genome.activeCount(), "genome active count");
        check(genome.hasGene("crystal"), "genome hasGene");
        check(genome.hasGene("luminous"), "genome hasGene luminous");
        check(genome.fingerprint().contains("crystal"), "fingerprint mentions genes");
        check(!genome.fingerprint().equals(genome.withAllele(new GeneAllele("luminous", true)).fingerprint()),
                "allele active flag changes fingerprint");
        check(Genome.empty().isEmpty(), "empty genome has no alleles");
        eq(genome, new Genome(List.of(new GeneAllele("crystal", true), new GeneAllele("luminous", false))),
                "genome value equality");
        eq(1, genome.withoutGene("luminous").size(), "withoutGene");
        check(genome.withAllele(new GeneAllele("luminous", true)).allele("luminous").active(),
                "withAllele replaces");
        // DNA sample extraction + codec round trips (NBT and JSON)
        DnaSample sample = DnaSample.extract("minecraft:chicken", genome, "gene_editing", "luminous");
        eq(genome, sample.toGenome(), "DNA sample toGenome round trip");
        check(sample.hasMutationTrace(), "DNA sample mutation trace");
        check(sample.hasGene("crystal"), "DNA sample hasGene");
        eq(2, sample.geneCount(), "DNA sample gene count");
        DnaSample nbtRoundTrip = DnaSample.CODEC.parse(NbtOps.INSTANCE,
                DnaSample.CODEC.encodeStart(NbtOps.INSTANCE, sample).getOrThrow()).getOrThrow();
        eq(sample, nbtRoundTrip, "DnaSample CODEC NBT round trip");
        DnaSample jsonRoundTrip = DnaSample.CODEC.parse(JsonOps.INSTANCE,
                DnaSample.CODEC.encodeStart(JsonOps.INSTANCE, sample).getOrThrow()).getOrThrow();
        eq(sample, jsonRoundTrip, "DnaSample CODEC JSON round trip");
        eq(sample, DnaSampleService.copy(sample), "DnaSample copy is identity");
        eq(FoundationVersion.DNA_SAMPLE_SCHEMA, sample.schemaVersion(), "DNA sample schema version");

        // DNA edits follow the unified registry rules
        DnaSample cow = DnaSample.extract("minecraft:cow", Genome.empty());
        DnaSampleService.EditResult added = DnaSampleService.addGene(cow, "crystal");
        check(added.success(), "add crystal to cow sample");
        check(added.sample().hasGene("crystal"), "edited sample contains crystal");
        check(!cow.hasGene("crystal"), "original sample is not mutated by edit");
        eq(DnaSampleService.EditStatus.DUPLICATE_GENE, DnaSampleService.addGene(added.sample(), "crystal").status(),
                "duplicate gene rejected");
        eq(DnaSampleService.EditStatus.UNKNOWN_GENE, DnaSampleService.addGene(cow, "not_a_gene").status(),
                "unknown gene rejected");
        DnaSample chickenSample = DnaSample.extract("minecraft:chicken", Genome.empty());
        eq(DnaSampleService.EditStatus.INCOMPATIBLE_SPECIES,
                DnaSampleService.addGene(chickenSample, "ruminant_stomach").status(),
                "ruminant-restricted gene rejected for chicken");
        DnaSample withFeather = DnaSampleService.addGene(cow, "chicken_feather").sample();
        eq(DnaSampleService.EditStatus.CONFLICT, DnaSampleService.addGene(withFeather, "cow_hide").status(),
                "conflicting gene rejected for cow");
        DnaSampleService.EditResult removed = DnaSampleService.removeGene(withFeather, "chicken_feather");
        check(removed.success() && !removed.sample().hasGene("chicken_feather"), "removeGene works");
        eq(DnaSampleService.EditStatus.GENE_ABSENT, DnaSampleService.removeGene(cow, "crystal").status(),
                "remove absent gene reported");
        DnaSample full = cow;
        for (String id : List.of("crystal", "armor", "giant", "glow", "spike", "chicken_lay_egg", "cow_milk",
                "horse_speed")) {
            DnaSampleService.EditResult step = DnaSampleService.addGene(full, id);
            check(step.success(), "sequential add " + id);
            full = step.sample();
        }
        eq(8, full.geneCount(), "eight genes reached cap");
        eq(DnaSampleService.EditStatus.GENE_LIMIT_REACHED, DnaSampleService.addGene(full, "cow_hide").status(),
                "gene limit enforced");
        eq(List.of("crystal", "glow"),
                DnaSampleService.withGeneIds(cow, List.of("crystal", "glow", "unknown", "crystal")).geneIds(),
                "withGeneIds keeps order and drops invalid/duplicate ids");
    }

    // ------------------------------------------------------------------ proteins + RNA
    private static void proteinAndRnaChecks() {
        eq(50, ProteinRegistry.internal().size(), "one internal protein per gene");
        eq(13, ProteinRegistry.industrial().size(), "thirteen industrial proteins");
        Set<String> allowedIndustrialItems = Set.of("minecraft:amethyst_shard", "minecraft:glow_ink_sac",
                "minecraft:glowstone_dust", "genecore:protein_sample_tube",
                "genecore:bio_mass", "genecore:bio_fiber", "minecraft:fermented_spider_eye",
                "minecraft:bone", "minecraft:gunpowder", "minecraft:iron_nugget");
        int genesWithIndustrial = 0;
        for (GeneDefinition def : GeneRegistry.all()) {
            ProteinDefinition internal = ProteinRegistry.internalOfGene(def.id());
            check(internal != null, "internal protein for " + def.id());
            eq(def.id(), internal.sourceGene(), "internal protein source " + def.id());
            for (String trait : def.appearanceTraits()) {
                // appearance traits have no dedicated protein requirement
                check(trait != null && !trait.isEmpty(), "appearance trait non-empty " + def.id());
            }
            check(internal.organRole() != null, "structure role retained as API compatibility field " + def.id());
            ProteinDefinition industrial = ProteinRegistry.industrialForGene(def.id());
            if (!def.productionCapabilities().isEmpty()) {
                genesWithIndustrial++;
                check(industrial != null, "industrial protein for producer " + def.id());
                eq(def.productionCapabilities().get(0).proteinId(), industrial.id(),
                        "capability references its industrial protein " + def.id());
                check(allowedIndustrialItems.contains(industrial.itemId()), "industrial item whitelisted " + def.id());
                check(industrial.isIndustrial() && industrial.producesItem(), "industrial flags " + def.id());
                check(ProteinRegistry.get(internal.id()) != null, "internal protein registered " + def.id());
            } else {
                check(industrial == null, "no industrial protein for non-producer " + def.id());
            }
        }
        eq(13, genesWithIndustrial, "thirteen genes produce industrial proteins");
        eq(63, ProteinRegistry.all().size(), "protein registry total");

        // RNA transcription lifecycle
        RnaTransientPool pool = new RnaTransientPool();
        List<GeneAllele> active = List.of(new GeneAllele("crystal", true),
                new GeneAllele("luminous", true));
        List<RnaTranscript> transcripts = pool.transcribeGenome(active, 0L);
        eq(2, transcripts.size(), "two transcripts for two active alleles");
        eq(2, pool.size(), "pool holds transcripts");
        eq(2L, pool.createdTotal(), "pool created counter");
        List<ProteinAmount> proteins = ProteinRegistry.translate(transcripts);
        Set<String> proteinIds = new LinkedHashSet<>();
        for (ProteinAmount amount : proteins) {
            proteinIds.add(amount.proteinId());
        }
        check(proteinIds.contains("crystal_lattice_protein"), "translation yields internal crystal protein");
        check(proteinIds.contains("luminous_luciferase"), "translation yields internal luminous protein");
        check(!proteinIds.contains("crystal_nucleation_enzyme"),
                "industrial enzymes are not produced by internal translation (chamber production only)");
        int released = pool.releaseAll();
        eq(2, released, "releaseAll releases every transcript");
        eq(0, pool.size(), "pool empty after release");
        eq(2L, pool.releasedTotal(), "released counter");

        RnaTransientPool ttlPool = new RnaTransientPool(8, 10);
        ttlPool.transcribeIds(List.of("crystal", "glow"), 0L);
        eq(2, ttlPool.size(), "ttl pool populated");
        eq(0, ttlPool.sweep(5L), "ttl sweep before expiry removes nothing");
        eq(2, ttlPool.size(), "ttl pool still populated");
        eq(2, ttlPool.sweep(11L), "ttl sweep after expiry removes transcripts");
        eq(0, ttlPool.size(), "ttl pool empty after expiry");
        eq(2L, ttlPool.expiredTotal(), "expired counter");

        RnaTransientPool bounded = new RnaTransientPool(2, 20);
        bounded.transcribeIds(List.of("crystal", "glow", "swift"), 0L);
        check(bounded.size() <= 2, "pool capacity is bounded");
        bounded.releaseAll();
    }

    // ------------------------------------------------------------------ expression + cache
    private static void expressionAndCacheChecks() {
        // Every carried, non-conflicting gene expresses deterministically.
        Genome base = new Genome(List.of(new GeneAllele("crystal", false),
                new GeneAllele("luminous", false)));
        ExpressionInput input = ExpressionInput.of("minecraft:chicken", base, "ADULT", 1.0f, "", 1);
        ExpressionResult result = ExpressionService.evaluate(input);
        check(result.hasGene("crystal"), "crystal expressed");
        check(result.hasGene("luminous"), "luminous expressed");
        eq(2, result.activeCount(), "two active genes");
        check(result.hasTrait("crystal") && result.hasTrait("luminous"), "appearance traits derived (organ projection removed)");
        eq("mineral_crystallization", result.primaryProductionCapability().id(), "primary capability follows genome order");
        check(result.environmentNeeds().stream().anyMatch(e -> e.id().equals("dim_light")),
                "environment needs include luminous dim_light");
        eq(base.fingerprint(), result.inputFingerprint(), "result input fingerprint");
        eq(1, result.expressionVersion(), "result expression version");
        eq(FoundationVersion.EXPRESSION_SCHEMA, result.schemaVersion(), "expression schema");
        check(result.proteins().stream().anyMatch(p -> p.proteinId().equals("crystal_lattice_protein")),
                "expression translates internal functional protein");

        // Conflict suppression is deterministic in genome order (first allele wins).
        Genome conflict = new Genome(List.of(new GeneAllele("armor", false),
                new GeneAllele("swift", true)));
        ExpressionResult suppressed = ExpressionService.evaluate(
                ExpressionInput.of("minecraft:cow", conflict, "ADULT", 1.0f, "", 1));
        check(suppressed.hasGene("armor"), "armor expressed");
        check(!suppressed.hasGene("swift"), "swift suppressed by earlier conflicting armor");
        check(suppressed.suppressedGenes().contains("swift"), "suppressed gene recorded");
        check(ExpressionService.evaluate(ExpressionInput.of("minecraft:cow",
                        new Genome(List.of(new GeneAllele("swift", false))), "ADULT", 1.0f, "", 1))
                .hasGene("swift"), "swift expresses when no conflicting gene is ahead");
        check(ExpressionService.evaluate(ExpressionInput.of("minecraft:cow",
                        new Genome(List.of(new GeneAllele("swift", false), new GeneAllele("armor", false))),
                        "ADULT", 1.0f, "", 1))
                .suppressedGenes().contains("armor"), "genome order decides the conflicting winner");
        // Previously stored active flag does not make a suppressed or removed gene randomly express.
        check(!ExpressionService.evaluate(ExpressionInput.of("minecraft:cow",
                new Genome(List.of(new GeneAllele("armor", true), new GeneAllele("swift", true))),
                "ADULT", 1.0f, "", 1)).hasGene("swift"), "stored active flag cannot override suppression");
        // metabolism aggregation: giant nutrient demand, glow energy demand, hyper rate
        Genome metabolic = new Genome(List.of(new GeneAllele("giant", false),
                new GeneAllele("glow", false), new GeneAllele("hyper_metabolism", false)));
        ExpressionResult metabolicResult = ExpressionService.evaluate(
                ExpressionInput.of("minecraft:sheep", metabolic, "ADULT", 1.0f, "", 1));
        MetabolismProfile metabolism = metabolicResult.metabolism();
        check(Math.abs(metabolism.rate() - 1.5f) < 1e-4, "hyper metabolism rate +0.5");
        check(Math.abs(metabolism.nutrientDemand() - 1.25f) < 1e-4, "giant nutrient demand +0.25");
        check(Math.abs(metabolism.energyDemand() - 1.30f) < 1e-4, "glow +0.05 and hyper +0.25 energy demand");
        check(metabolicResult.hasTrait("giant") && metabolicResult.hasTrait("glow"), "metabolic genome traits");
        check(metabolicResult.hasGene("hyper_metabolism"), "hyper metabolism expressed");
        check(!metabolicResult.hasGene("crystal"), "no crystal in metabolic genome");
        // no production capability -> null
        Genome noProd = new Genome(List.of(new GeneAllele("chicken_feather", true)));
        check(ExpressionService.evaluate(ExpressionInput.of("minecraft:chicken", noProd, "ADULT", 1.0f, "", 1))
                .primaryProductionCapability() == null, "no producer -> null capability");
        // empty genome safety
        ExpressionResult empty = ExpressionService.evaluate(
                ExpressionInput.of("minecraft:chicken", Genome.empty(), "ADULT", 1.0f, "", 1));
        eq(0, empty.activeCount(), "empty genome has no active genes");
        check(empty.appearance().isEmpty(), "empty genome has empty derived appearance profile");
        eq(AppearanceProfile.EMPTY, empty.appearance(), "empty appearance constant");

        // cache behaviour
        ExpressionCache cache = new ExpressionCache(2);
        check(cache.capacity() == 2 && cache.size() == 0, "fresh cache empty");
        long before = ExpressionService.evaluationCount();
        ExpressionResult first = ExpressionService.evaluateCached(cache, "owner-1", input);
        ExpressionResult second = ExpressionService.evaluateCached(cache, "owner-1", input);
        eq(first.evaluationId(), second.evaluationId(), "cache hit returns identical result");
        eq(1L, cache.hits(), "cache hit counted");
        eq(1L, cache.misses(), "cache miss counted on first call");
        eq(1, cache.size(), "cache holds one entry");
        eq(before + 1, ExpressionService.evaluationCount(), "only one evaluation performed for repeated key");
        // version bump -> miss + recompute
        ExpressionResult versioned = ExpressionService.evaluateCached(cache, "owner-1", input.withVersion(2));
        check(versioned.evaluationId() != first.evaluationId(), "version change recomputes");
        eq(2L, cache.misses(), "version change is a miss");
        // genome change -> key change -> miss
        ExpressionInput changed = input.withGenome(base.withAllele(new GeneAllele("luminous", true)));
        ExpressionResult changedResult = ExpressionService.evaluateCached(cache, "owner-1", changed);
        check(changedResult.evaluationId() != versioned.evaluationId(), "genome change recomputes");
        eq(3L, cache.misses(), "genome change is a miss");
        // capacity 2: the least recently used entry was evicted
        eq(2, cache.size(), "cache bounded by capacity");
        check(cache.evictions() >= 1, "eviction counted");
        // LRU order check on a dedicated cache
        ExpressionCache lru = new ExpressionCache(2);
        ExpressionCacheKey ka = ExpressionCacheKey.of("a", input.withVersion(1));
        ExpressionCacheKey kb = ExpressionCacheKey.of("b", input.withVersion(1));
        ExpressionCacheKey kc = ExpressionCacheKey.of("c", input.withVersion(1));
        ExpressionResult ra = ExpressionService.evaluate(input);
        lru.put(ka, ra);
        lru.put(kb, ra);
        check(lru.get(ka) != null, "LRU: touch a");
        lru.put(kc, ra);
        check(lru.get(kb) == null, "LRU: b evicted");
        check(lru.get(ka) != null && lru.get(kc) != null, "LRU: a and c remain");
        eq(1, lru.invalidateOwner("a"), "invalidateOwner removes owner entries");
        check(lru.get(ka) == null, "owner entry invalidated");
        // cache is not the source of truth: rebuild after clear yields the same expression
        ExpressionResult cached = ExpressionService.evaluateCached(cache, "owner-1", input);
        cache.clear();
        eq(0, cache.size(), "clear empties cache");
        ExpressionResult rebuilt = ExpressionService.evaluateCached(cache, "owner-1", input);
        eq(cached.activeGenes(), rebuilt.activeGenes(), "rebuilt result has identical active genes");
        check(rebuilt.evaluationId() != cached.evaluationId(), "rebuild is a fresh evaluation");
        check(ExpressionCache.shared() != null && ExpressionCache.shared().capacity() == ExpressionCache.DEFAULT_CAPACITY,
                "shared cache default capacity");
        check(cache.hitRate() >= 0.0, "hit rate computable");
        cache.resetStats();
        eq(0L, cache.hits(), "stats reset");
    }

    // ------------------------------------------------------------------ removed stability model
    private static void removedStabilityChecks() throws RuntimeException {
        for (String name : List.of(
                "com.genecore.genecore.GeneStability",
                "com.genecore.foundation.expression.StabilityReport",
                "com.genecore.foundation.core.Dominance",
                "com.genecore.foundation.expression.ExpressionRolls",
                "com.genecore.foundation.analysis.AnalysisService",
                "com.genecore.foundation.analysis.AnalysisReport",
                "com.genecore.foundation.cell.CellCultureService")) {
            boolean missing = false;
            try {
                Class.forName(name);
            } catch (ClassNotFoundException expected) {
                missing = true;
            }
            check(missing, "removed stability type absent: " + name);
        }
        for (var method : Genome.class.getDeclaredMethods()) {
            check(!method.getName().toLowerCase().contains("stability"), "Genome exposes no stability API");
        }
        for (var method : GeneDefinition.class.getDeclaredMethods()) {
            check(!method.getName().toLowerCase().contains("stability"), "GeneDefinition exposes no stability API");
        }
        for (var method : GeneMetadata.class.getDeclaredMethods()) {
            check(!method.getName().toLowerCase().contains("stability"), "GeneMetadata exposes no stability API");
        }
        check(MutationRiskEngine.BASE_MUTATION_CHANCE == 0.04D, "fixed mutation chance replaces stability curve");
        check(MutationRiskEngine.MUTATION_CATALYST_CHANCE == 0.10D, "mutation catalyst uses a fixed 10% chance");
        check(MutationRiskEngine.chanceForSource(MutationRiskEngine.SOURCE_MUTATION_CATALYST) == 0.10D,
                "catalyst source resolves to 10%");
        check(MutationRiskEngine.chanceForSource(MutationRiskEngine.SOURCE_BREEDING) == 0.04D,
                "non-catalyst sources keep 4%");
    }

    // ------------------------------------------------------------------ animal data + migration
    private static void animalDataAndMigrationChecks() {
        Genome genome = new Genome(List.of(new GeneAllele("crystal", true),
                new GeneAllele("cow_milk", false)));
        AnimalData data = AnimalData.of("uuid-1", "minecraft:cow", genome);
        check(data.hasIndividualId(), "animal data has individual id");
        eq(GrowthStageId.ADULT, data.growthStage(), "default stage adult");
        eq(1, data.expressionVersion(), "default expression version");
        eq(ProductionState.INITIAL, data.productionState(), "default production state");
        check(data.appearance().has("crystal"), "animal data derives appearance");

        DataResult<Tag> encoded = AnimalData.CODEC.encodeStart(NbtOps.INSTANCE, data);
        AnimalData decoded = AnimalData.CODEC.parse(NbtOps.INSTANCE, encoded.getOrThrow()).getOrThrow();
        eq(data, decoded, "AnimalData CODEC NBT round trip");
        String json = AnimalData.CODEC.encodeStart(JsonOps.INSTANCE, data).getOrThrow().toString();
        AnimalData decodedJson = AnimalData.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
        eq(data, decodedJson, "AnimalData CODEC JSON round trip");

        // legacy/missing fields decode with safe defaults
        CompoundTag minimal = new CompoundTag();
        minimal.putString("species", "minecraft:chicken");
        AnimalData legacy = AnimalData.CODEC.parse(NbtOps.INSTANCE, minimal).getOrThrow();
        eq("", legacy.individualId(), "legacy missing id defaults to empty");
        check(legacy.genome().isEmpty(), "legacy missing genome defaults to empty");
        eq(GrowthStageId.ADULT, legacy.growthStage(), "legacy missing stage defaults to adult");
        eq(ProductionState.INITIAL, legacy.productionState(), "legacy missing production state defaults");

        // version bumps on real genetic/growth changes, untouched by production state changes
        Genome changedGenome = genome.withAllele(new GeneAllele("cow_milk", false));
        AnimalData evolved = data.withGenome(changedGenome);
        eq(2, evolved.expressionVersion(), "withGenome bumps expression version");
        eq(changedGenome, evolved.genome(), "withGenome replaces genome");
        check(changedGenome != genome, "changed genome is distinct instance");
        AnimalData grown = data.withGrowth("JUVENILE", 0.30f);
        eq(2, grown.expressionVersion(), "withGrowth bumps expression version");
        eq(GrowthStageId.JUVENILE, grown.growthStage(), "withGrowth stores stage");
        AnimalData produced = data.withProductionState(new ProductionState(500L, 2, List.of(new ItemAmount("minecraft:amethyst_shard", 2))));
        eq(data.expressionVersion(), produced.expressionVersion(), "production state does not bump expression version");
        eq(2, produced.productionState().completedCycles(), "production state stored");
        eq(data.appearance(), produced.appearance(), "production state keeps derived appearance");

        // migration helpers
        check(AnimalMigration.isLegacy(1), "schema 1 is legacy");
        check(!AnimalMigration.isLegacy(FoundationVersion.GENETIC_PROFILE_SCHEMA), "current schema is not legacy");
        eq(2, AnimalMigration.migrateProfileSchema(0), "missing schema migrates to current");
        eq(2, AnimalMigration.migrateProfileSchema(1), "legacy schema migrates to current");
        eq(5, AnimalMigration.migrateProfileSchema(5), "newer schema is never downgraded");
        eq("uuid-fallback", AnimalMigration.resolveIndividualId("", "uuid-fallback"), "missing id adopts entity uuid");
        eq("stored-id", AnimalMigration.resolveIndividualId("stored-id", "uuid-fallback"), "stored id is kept");
        eq("", AnimalMigration.resolveIndividualId(null, null), "unresolvable id stays empty");
        eq(1, AnimalMigration.resolveExpressionVersion(0), "legacy expression version defaults to 1");
        eq(7, AnimalMigration.resolveExpressionVersion(7), "stored expression version kept");
        eq(GrowthStageId.ADULT, AnimalMigration.resolveGrowthStage("nonsense"), "unknown stage falls back to adult");
        eq(GrowthStageId.JUVENILE, AnimalMigration.resolveGrowthStage("juvenile"), "stage name normalised");
        check(Math.abs(AnimalMigration.resolveGrowthFactor("JUVENILE", 0f) - 0.30f) < 1e-4, "missing factor uses stage factor");
        check(Math.abs(AnimalMigration.resolveGrowthFactor("ADULT", 0.5f) - 0.5f) < 1e-4, "stored factor kept");
        eq(ProductionState.INITIAL, AnimalMigration.resolveProductionState(null), "missing production state safe default");
        eq("", AnimalMigration.resolveSpecies(null), "missing species resolves empty");
        eq("minecraft:cow", AnimalMigration.resolveSpecies(" minecraft:cow "), "species trimmed");

        // plant-restore: profile from animal data keeps identity, genome, combination, mutation trace
        GeneticProfile seed = new GeneticProfile();
        seed.setIndividualId("uuid-1");
        seed.addInherited("crystal");
        seed.addInherited("glow");
        seed.addMutationCount(1);
        seed.recordMutationResult("glow", "gene_editing");
        AnimalData fromSeed = AnimalData.of(FoundationVersion.ANIMAL_DATA_SCHEMA, seed.individualId(), "minecraft:cow",
                seed.genome(), GrowthStageId.ADOLESCENT, 0.65f, seed.expressionVersion() + 3, seed.combinationId(),
                seed.combinationSource(), seed.mutationCount(), seed.mutationSources(), seed.lastMutationGene(),
                ProductionState.INITIAL);
        GeneticProfile restored = com.genecore.foundation.runtime.AnimalDataService.restoreProfile(fromSeed);
        eq("uuid-1", restored.individualId(), "restored profile keeps individual id");
        eq(seed.genome(), restored.genome(), "restored profile keeps genome");
        eq(seed.mutationCount(), restored.mutationCount(), "restored profile keeps mutation count");
        eq("gene_editing", restored.mutationSource("glow"), "restored profile keeps mutation source");
        eq(seed.combinationId(), restored.combinationId(), "restored profile keeps combination id");
        eq(fromSeed.expressionVersion(), restored.expressionVersion(), "restored profile keeps expression version");
        check(restored.forceRefresh, "restored profile requests a refresh");
    }

    // ------------------------------------------------------------------ hosting registry
    private static void hostingRegistryChecks() {
        HostingRegistry registry = new HostingRegistry();
        ChamberLocation c1 = ChamberLocation.of("minecraft:overworld", 10, 64, -4);
        ChamberLocation c2 = ChamberLocation.of("minecraft:overworld", 11, 64, -4);
        ChamberLocation c3 = ChamberLocation.of("minecraft:the_nether", 10, 64, -4);
        eq(c1, ChamberLocation.decodeKey(c1.toEncodedKey()), "chamber key round trip");
        eq(c1, ChamberLocation.fromKey(c1.key()), "chamber legacy key round trip");
        check(ChamberLocation.decodeKey("garbage") == null, "invalid chamber key -> null");

        Genome genome = new Genome(List.of(new GeneAllele("crystal", true)));
        AnimalData a = AnimalData.of("uuid-a", "minecraft:cow", genome);
        AnimalData b = AnimalData.of("uuid-b", "minecraft:sheep", genome);
        HostedAnimalData ra = HostedAnimalData.of(c1, a, 100L);
        HostedAnimalData rb = HostedAnimalData.of(c2, b, 100L);
        check(ra.isValid(), "record valid");
        eq(c1.toEncodedKey(), ra.chamberKey(), "record chamber key");
        check(registry.tryHost(c1, ra).ok(), "first host ok");
        eq(HostingRegistry.HostStatus.DUPLICATE_UUID,
                registry.tryHost(c2, HostedAnimalData.of(c2, a, 5L)).status(), "duplicate uuid rejected");
        eq(HostingRegistry.HostStatus.CHAMBER_OCCUPIED, registry.tryHost(c1, HostedAnimalData.of(c1, b, 100L)).status(),
                "occupied chamber rejected");
        eq(HostingRegistry.HostStatus.INVALID_DATA,
                registry.tryHost(c2, HostedAnimalData.of(c2, AnimalData.empty(), 1L)).status(), "invalid record rejected");
        eq(HostingRegistry.HostStatus.INVALID_DATA,
                registry.tryHost(c1, HostedAnimalData.of(c2, b, 1L)).status(), "mismatched chamber rejected");
        check(registry.isHosted("uuid-a"), "uuid indexed");
        eq(c1, registry.locationOf("uuid-a"), "location index");
        eq(1, registry.size(), "one hosted animal");
        eq(1, registry.indexSize(), "index size matches");
        check(registry.isConsistent(), "registry consistent");

        // update keeps uuid immutable and stores new state
        ProductionState progressed = new ProductionState(600L, 1, List.of(new ItemAmount("minecraft:amethyst_shard", 1)));
        check(registry.update(c1, ra.withAnimal(a.withProductionState(progressed))), "update production state");
        eq(progressed, registry.get(c1).animal().productionState(), "updated state stored");
        check(!registry.update(c1, ra.withAnimal(b)), "update cannot change individual id");

        // codec round trip
        Tag enc = HostingRegistry.CODEC.encodeStart(NbtOps.INSTANCE, registry).getOrThrow();
        HostingRegistry decoded = HostingRegistry.CODEC.parse(NbtOps.INSTANCE, enc).getOrThrow();
        eq(1, decoded.size(), "decoded registry size");
        eq(registry.get(c1), decoded.get(c1), "decoded record equals original");
        check(decoded.isConsistent(), "decoded registry consistent");

        // duplicate ids in a backing store are dropped during decode
        CompoundTag duplicated = ((CompoundTag) enc).copy();
        duplicated.put(c2.toEncodedKey(), duplicated.get(c1.toEncodedKey()));
        HostingRegistry deduped = HostingRegistry.CODEC.parse(NbtOps.INSTANCE, duplicated).getOrThrow();
        eq(1, deduped.size(), "duplicate records dropped on decode");

        // atomic release
        HostedAnimalData released = registry.release(c1);
        check(released != null && released.animal().individualId().equals("uuid-a"), "release returns record");
        eq(0, registry.size(), "released chamber empty");
        eq(0, registry.indexSize(), "released uuid index empty");
        check(registry.isConsistent(), "registry consistent after release");
        check(registry.release(c1) == null, "second release returns null");
        check(registry.tryHost(c3, HostedAnimalData.of(c3, a, 9L)).ok(), "released uuid can be hosted again");
        registry.clear();
        eq(0, registry.size(), "clear empties registry");
    }

    // ------------------------------------------------------------------ production settlement
    private static void productionSettlementChecks() {
        // crystal cow: mineral_crystallization, 600 ticks, 2 nutrients, amethyst shard x1
        Genome crystalGenome = new Genome(List.of(new GeneAllele("crystal", true)));
        AnimalData cow = AnimalData.of("uuid-crystal", "minecraft:cow", crystalGenome);
        ExpressionResult crystalExpr = AnimalData.deriveExpression("minecraft:cow", crystalGenome,
                GrowthStageId.ADULT, 1.0f, "", 1);
        ProductionCapability cap = crystalExpr.primaryProductionCapability();
        check(cap != null, "crystal grants capability");
        eq("mineral_crystallization", cap.id(), "crystal capability id");
        eq("minecraft:amethyst_shard", cap.outputItemId(), "crystal output item");
        eq(600, cap.cycleTicks(), "crystal cycle length");
        eq(2, cap.nutrientCost(), "crystal nutrient cost");
        check(!cap.requiresEnvironment(), "crystal needs no special environment");

        ProductionEnvironment powered = new ProductionEnvironment(true, 1000, 15.0f, 0.8f, false);
        ProductionSettlement.Result anchored = ProductionSettlement.settle(cow, crystalExpr, powered, 1000L);
        eq(ProductionSettlement.Status.CLOCK_ANCHORED, anchored.status(), "first settlement anchors the clock");
        eq(0, anchored.cycles(), "anchor produces nothing");
        eq(1000L, anchored.newState().lastSettleGameTime(), "anchor stores clock");
        AnimalData producing = cow.withProductionState(anchored.newState());

        // partial cycle preserves the clock
        ProductionSettlement.Result partial = ProductionSettlement.settle(producing, crystalExpr, powered, 1599L);
        eq(ProductionSettlement.Status.SETTLED, partial.status(), "partial cycle status settled");
        eq(0, partial.cycles(), "partial cycle produces nothing");
        eq(1000L, partial.newState().lastSettleGameTime(), "partial cycle keeps clock");

        // full cycle via time difference (event-driven, no per-tick simulation)
        ProductionSettlement.Result oneCycle = ProductionSettlement.settle(producing, crystalExpr, powered, 1600L);
        eq(ProductionSettlement.Status.SETTLED, oneCycle.status(), "one cycle settled");
        eq(1, oneCycle.cycles(), "one cycle counted");
        eq(2, oneCycle.nutrientsConsumed(), "nutrients consumed per cycle");
        eq(List.of(new ItemAmount("minecraft:amethyst_shard", 1)), oneCycle.produced(), "one amethyst produced");
        eq(1600L, oneCycle.newState().lastSettleGameTime(), "clock advances by consumed cycles");
        eq(1, oneCycle.newState().completedCycles(), "completed cycles recorded");
        eq(1, oneCycle.newState().storedCount("minecraft:amethyst_shard"), "output stored in buffer");
        AnimalData afterOne = producing.withProductionState(oneCycle.newState());

        // idempotent at the same game time
        ProductionSettlement.Result same = ProductionSettlement.settle(afterOne, crystalExpr, powered, 1600L);
        eq(0, same.cycles(), "same time produces nothing");
        eq(oneCycle.newState(), same.newState(), "same time leaves state unchanged");
        // world time going backwards never credits time
        ProductionSettlement.Result backwards = ProductionSettlement.settle(afterOne, crystalExpr, powered, 1200L);
        eq(0, backwards.cycles(), "backwards time produces nothing");
        eq(oneCycle.newState(), backwards.newState(), "backwards time leaves state unchanged");

        // blocking conditions reset the clock without banking idle time
        ProductionEnvironment unpowered = new ProductionEnvironment(false, 1000, 15.0f, 0.8f, false);
        ProductionSettlement.Result noPower = ProductionSettlement.settle(afterOne, crystalExpr, unpowered, 4000L);
        eq(ProductionSettlement.Status.BLOCKED_NO_POWER, noPower.status(), "unpowered blocked");
        eq(0, noPower.cycles(), "unpowered produces nothing");
        eq(4000L, noPower.newState().lastSettleGameTime(), "blocked settlement re-anchors clock");
        ProductionEnvironment noNutrients = new ProductionEnvironment(true, 0, 15.0f, 0.8f, false);
        ProductionSettlement.Result starved = ProductionSettlement.settle(afterOne, crystalExpr, noNutrients, 4000L);
        eq(ProductionSettlement.Status.BLOCKED_NO_NUTRIENTS, starved.status(), "no nutrients blocked");

        // catch-up is bounded to 64 cycles; from an empty buffer it fills the 64-item output cap
        ProductionSettlement.Result catchUpEmpty = ProductionSettlement.settle(producing, crystalExpr, powered,
                1000L + 600L * 100L);
        eq(ProductionSettlement.Status.SETTLED, catchUpEmpty.status(), "catch-up settled from empty buffer");
        eq(ProductionSettlement.MAX_CATCHUP_CYCLES, catchUpEmpty.cycles(), "catch-up capped at 64 cycles");
        eq(64, catchUpEmpty.newState().storedCount("minecraft:amethyst_shard"), "catch-up fills output to cap");
        eq(1000L + 600L * 100L, catchUpEmpty.newState().lastSettleGameTime(), "capped catch-up re-anchors clock");

        // with one item already stored only 63 more cycles fit into the output cap
        ProductionSettlement.Result catchUp = ProductionSettlement.settle(afterOne, crystalExpr, powered, 1600L + 600L * 100L);
        eq(ProductionSettlement.Status.SETTLED, catchUp.status(), "catch-up settled");
        eq(63, catchUp.cycles(), "catch-up bounded by remaining output room");
        eq(64, catchUp.newState().storedCount("minecraft:amethyst_shard"), "output buffer capped at 64");
        eq(1600L + 600L * 100L, catchUp.newState().lastSettleGameTime(), "capped catch-up re-anchors clock");
        AnimalData full = afterOne.withProductionState(catchUp.newState());
        ProductionSettlement.Result outputFull = ProductionSettlement.settle(full, crystalExpr, powered, 1600L + 600L * 200L);
        eq(ProductionSettlement.Status.OUTPUT_FULL, outputFull.status(), "full output buffer blocks production");

        // no capability -> idle
        Genome noProdGenome = new Genome(List.of(new GeneAllele("chicken_feather", true)));
        AnimalData plain = AnimalData.of("uuid-plain", "minecraft:chicken", noProdGenome);
        ExpressionResult noProd = AnimalData.deriveExpression("minecraft:chicken", noProdGenome, GrowthStageId.ADULT,
                1.0f, "", 1);
        eq(ProductionSettlement.Status.IDLE_NO_CAPABILITY,
                ProductionSettlement.settle(plain, noProd, powered, 100L).status(), "no capability is idle");

        // luminous chicken: dim light environment requirement, glow ink sac, 500 ticks
        Genome luminousGenome = new Genome(List.of(new GeneAllele("luminous", true)));
        AnimalData chicken = AnimalData.of("uuid-luminous", "minecraft:chicken", luminousGenome);
        ExpressionResult luminousExpr = AnimalData.deriveExpression("minecraft:chicken", luminousGenome,
                GrowthStageId.ADULT, 1.0f, "", 1);
        ProductionCapability luminousCap = luminousExpr.primaryProductionCapability();
        eq("photoprotein_secretion", luminousCap.id(), "luminous capability id");
        eq("minecraft:glow_ink_sac", luminousCap.outputItemId(), "luminous output item");
        eq(500, luminousCap.cycleTicks(), "luminous cycle length");
        check(luminousCap.requiresEnvironment(), "luminous requires dim light");
        EnvironmentRequirement requirement = ProductionSettlement.requirementOf(luminousCap);
        eq("dim_light", requirement.id(), "luminous environment requirement id");
        check(requirement.test(5, 0.8f, false), "dim light accepted at block light 5");
        check(!requirement.test(15, 0.8f, false), "bright light rejected");
        AnimalData luminousAnchored = chicken.withProductionState(
                ProductionSettlement.settle(chicken, luminousExpr, powered, 0L).newState());
        ProductionEnvironment bright = new ProductionEnvironment(true, 100, 15.0f, 0.8f, false);
        ProductionSettlement.Result blockedEnv = ProductionSettlement.settle(luminousAnchored, luminousExpr, bright, 5000L);
        eq(ProductionSettlement.Status.BLOCKED_ENVIRONMENT, blockedEnv.status(), "bright chamber blocks luminous line");
        ProductionEnvironment dim = new ProductionEnvironment(true, 100, 5.0f, 0.8f, false);
        AnimalData luminousDimStart = chicken.withProductionState(
                ProductionSettlement.settle(chicken, luminousExpr, dim, 5000L).newState());
        ProductionSettlement.Result luminousRun = ProductionSettlement.settle(luminousDimStart, luminousExpr, dim, 5500L);
        eq(ProductionSettlement.Status.SETTLED, luminousRun.status(), "dim chamber settles luminous line");
        eq(1, luminousRun.cycles(), "luminous one cycle");
        eq("minecraft:glow_ink_sac", luminousRun.produced().get(0).itemId(), "luminous produces glow ink sac");

        // hyper metabolism + giant: nutrient cost scales with the gene-driven metabolism (4 * 1.25 = 5)
        Genome hyperGenome = new Genome(List.of(new GeneAllele("hyper_metabolism", true),
                new GeneAllele("giant", true)));
        ExpressionResult hyperExpr = AnimalData.deriveExpression("minecraft:cow", hyperGenome, GrowthStageId.ADULT,
                1.0f, "", 1);
        ProductionCapability hyperCap = hyperExpr.primaryProductionCapability();
        eq("thermostable_enzyme_secretion", hyperCap.id(), "hyper metabolism capability id");
        eq("genecore:protein_sample_tube", hyperCap.outputItemId(), "hyper metabolism output item");
        eq(2, hyperCap.outputCount(), "hyper metabolism output count");
        eq(5, ProductionSettlement.nutrientCostPerCycle(hyperCap, hyperExpr), "nutrient cost scaled by metabolism");
        eq(4, hyperCap.nutrientCost(), "declared nutrient cost stays 4");

        // bounded output merge
        List<ItemAmount> merged = ProductionState.mergeOutputs(List.of(new ItemAmount("minecraft:amethyst_shard", 60)),
                List.of(new ItemAmount("minecraft:amethyst_shard", 20)));
        eq(64, merged.get(0).count(), "mergeOutputs caps per-item count at 64");
        eq(ProductionSettlement.Status.IDLE_NO_CAPABILITY,
                ProductionSettlement.settle(plain, noProd, null, 10L).status(), "null environment safe for idle");
        ProductionState never = ProductionState.INITIAL;
        check(!never.started(), "initial production state is not started");
        eq(0, never.totalStored(), "initial production state stores nothing");
    }

    // ------------------------------------------------------------------ legacy integration
    private static void legacyIntegrationChecks() {
        GeneticProfile fresh = new GeneticProfile();
        eq(FoundationVersion.GENETIC_PROFILE_SCHEMA, fresh.schemaVersion(), "fresh profile schema");
        eq(1, fresh.expressionVersion(), "fresh profile expression version 1");
        eq("", fresh.individualId(), "fresh profile has no individual id yet");

        // legacy JSON row without the new fields migrates with safe defaults
        JsonObject legacyRow = JsonParser.parseString("{\"genes\":[{\"gene\":\"crystal\",\"integrity\":1.0,"
                + "\"active\":true}],\"mutations\":2,\"stability\":90}").getAsJsonObject();
        GeneticProfile migrated = GeneticProfile.CODEC.parse(JsonOps.INSTANCE, legacyRow).getOrThrow();
        eq(FoundationVersion.GENETIC_PROFILE_SCHEMA, migrated.schemaVersion(), "legacy row migrated to current schema");
        eq(1, migrated.expressionVersion(), "legacy row gets expression version 1");
        eq("", migrated.individualId(), "legacy row has empty individual id");
        // Old rows carrying a removed stability field still decode; the field is ignored.
        eq(2, migrated.mutationCount(), "legacy row mutation count preserved");
        check(migrated.hasGene("crystal") && migrated.isActive("crystal"), "legacy row genes preserved");

        // mutations and edits bump the expression version and request a refresh
        GeneticProfile profile = new GeneticProfile();
        int v0 = profile.expressionVersion();
        check(profile.addGene("crystal", "minecraft:chicken"), "addGene accepts compatible gene");
        check(!profile.addGene("ruminant_stomach", "minecraft:chicken"), "addGene rejects incompatible species");
        check(profile.expressionVersion() > v0, "genetic change bumps expression version");
        profile.addInherited("bioluminescence");
        int v2 = profile.expressionVersion();
        profile.recordMutationResult("bioluminescence", "gene_editing");
        check(profile.expressionVersion() > v2, "mutation result bumps expression version");
        eq("gene_editing", profile.mutationSource("bioluminescence"), "mutation source stored");
        eq("bioluminescence", profile.lastMutationGene(), "last mutation gene stored");
        check(profile.forceRefresh, "genetic change requests a refresh");

        // individual id binding
        check(profile.setIndividualId("uuid-bound"), "individual id bound");
        check(!profile.setIndividualId("uuid-bound"), "same individual id is a no-op");
        eq("uuid-bound", profile.individualId(), "individual id kept");

        // full codec + stream codec round trip including the new fields
        profile.addInherited("glow");
        profile.setCombination(null, "");
        GeneticProfile decoded = GeneticProfile.CODEC.parse(NbtOps.INSTANCE,
                GeneticProfile.CODEC.encodeStart(NbtOps.INSTANCE, profile).getOrThrow()).getOrThrow();
        eq(profile.individualId(), decoded.individualId(), "codec keeps individual id");
        eq(profile.expressionVersion(), decoded.expressionVersion(), "codec keeps expression version");
        eq(profile.schemaVersion(), decoded.schemaVersion(), "codec keeps schema version");
        eq(profile.allGeneIds(), decoded.allGeneIds(), "codec keeps genes");
        eq(profile.lastMutationGene(), decoded.lastMutationGene(), "codec keeps mutation trace");

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        GeneticProfile.STREAM_CODEC.encode(buf, profile);
        GeneticProfile fromStream = GeneticProfile.STREAM_CODEC.decode(buf);
        eq(profile.individualId(), fromStream.individualId(), "stream keeps individual id");
        eq(profile.expressionVersion(), fromStream.expressionVersion(), "stream keeps expression version");
        eq(profile.schemaVersion(), fromStream.schemaVersion(), "stream keeps schema version");
        eq(profile.allGeneIds(), fromStream.allGeneIds(), "stream keeps genes");
        eq(profile.mutationSource("bioluminescence"), fromStream.mutationSource("bioluminescence"),
                "stream keeps mutation source");
        eq(profile.combinationId(), fromStream.combinationId(), "stream keeps combination id");
        eq(profile.combinationSource(), fromStream.combinationSource(), "stream keeps combination source");

        // genome views
        Genome viaGenome = profile.genome();
        eq(profile.size(), viaGenome.size(), "profile.genome() size");
        GeneticProfile fromGenome = GeneticProfile.fromGenome(viaGenome);
        eq(profile.allGeneIds(), fromGenome.allGeneIds(), "fromGenome restores genes");
        eq(viaGenome, fromGenome.genome(), "fromGenome genome round trip");

        // copy keeps the new fields
        GeneticProfile copy = profile.copy();
        eq(profile.individualId(), copy.individualId(), "copy keeps individual id");
        eq(profile.expressionVersion(), copy.expressionVersion(), "copy keeps expression version");
        eq(profile.schemaVersion(), copy.schemaVersion(), "copy keeps schema version");
        copy.addGene("giant", "minecraft:chicken");
        check(profile.expressionVersion() < copy.expressionVersion(), "copy version diverges independently");

        // mutation -> genome -> profile keeps the traced mutation
        GeneticProfile bridgeProfile = GenomeBridge.profileOf(GenomeBridge.sampleOf("minecraft:chicken", profile));
        eq(profile.genome(), bridgeProfile.genome(), "GenomeBridge profile -> DNA -> profile genome");
        check(bridgeProfile.mutationCount() >= 1, "GenomeBridge restores mutation count");
        eq("gene_editing", bridgeProfile.mutationSource("bioluminescence"), "GenomeBridge restores mutation source");
        // growth stage parity with the legacy enum
        eq(GrowthStage.JUVENILE.expressionFactor(), GrowthStageId.expressionFactor(GrowthStageId.JUVENILE),
                "juvenile factor parity");
        eq(GrowthStage.ADOLESCENT.expressionFactor(), GrowthStageId.expressionFactor(GrowthStageId.ADOLESCENT),
                "adolescent factor parity");
        eq(GrowthStage.ADULT.expressionFactor(), GrowthStageId.expressionFactor(GrowthStageId.ADULT),
                "adult factor parity");

        // legacy mutation risk engine still works against the mirrored registry
        List<Gene> eligible = MutationRiskEngine.eligiblePool("minecraft:chicken", List.of());
        check(!eligible.isEmpty(), "mutation risk engine still resolves its eligible pool");
        // 12-arg legacy Gene construction + definition view
        GeneCatalog.register(new Gene("zz_probe_gene", "genecore:mutation", GeneType.MUTATION,
                Set.of(), Set.of(), 100, 0x000000, true));
        check(GeneRegistry.get("zz_probe_gene") != null, "registering through legacy facade mirrors into registry");
    }
}
