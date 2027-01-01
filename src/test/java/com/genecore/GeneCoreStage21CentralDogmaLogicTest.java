package com.genecore;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.genecore.foundation.biology.BiologicalTags;
import com.genecore.foundation.biology.ProteinData;
import com.genecore.foundation.biology.ProteinDefinition;
import com.genecore.foundation.biology.ProteinRegistry;
import com.genecore.foundation.biology.ProteinSynthesis;
import com.genecore.foundation.biology.RnaData;
import com.genecore.foundation.biology.RnaTranscriptionService;
import com.genecore.foundation.biology.RnaType;
import com.genecore.foundation.biology.RnaTypeRegistry;
import com.genecore.foundation.dna.BiologicalExtractData;
import com.genecore.foundation.dna.DnaCopyTier;
import com.genecore.foundation.dna.DnaData;
import com.genecore.foundation.dna.DnaDataType;
import com.genecore.foundation.dna.DnaEditorService;
import com.genecore.foundation.dna.DnaGeneEntry;
import com.genecore.foundation.dna.DnaLimits;
import com.genecore.foundation.dna.DnaService;
import com.genecore.foundation.dna.DnaTags;
import com.genecore.foundation.core.FoundationModule;
import com.genecore.foundation.core.FoundationVersion;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.expression.ExpressionService;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.Genome;
import com.genecore.genecore.GeneCatalog;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.RegistryAccess;
import net.minecraft.util.NullOps;

/** Stage 21 Central Dogma pure-Java checks (no Minecraft launch, no game client/server). */
public final class GeneCoreStage21CentralDogmaLogicTest {
    private static int passed;

    private GeneCoreStage21CentralDogmaLogicTest() {
    }

    private static void check(boolean condition, String name) {
        if (!condition) {
            throw new AssertionError("Stage 21 check failed: " + name);
        }
        passed++;
    }

    private static void eq(Object expected, Object actual, String name) {
        check(expected == null ? actual == null : expected.equals(actual),
                name + " (expected " + expected + ", got " + actual + ")");
    }

    private static <T> T jsonRoundTrip(Codec<T> codec, T value) {
        JsonElement json = codec.encodeStart(JsonOps.INSTANCE, value).result().orElseThrow();
        return codec.parse(JsonOps.INSTANCE, json).result().orElseThrow();
    }

    public static void main(String[] args) {
        GeneCatalog.all();
        schemaChecks();
        codecValidationChecks();
        dnaModelChecks();
        dnaLimitAndTagChecks();
        dnaServiceChecks();
        dnaExtractionChecks();
        dnaEditAndCopyChecks();
        rnaChecks();
        proteinChecks();
        expressionIntegrationChecks();
        resourceChecks();
        System.out.println("Stage21CentralDogmaLogicTest passed: " + passed + " checks");
    }

    // ------------------------------------------------------------------ schema
    private static void schemaChecks() {
        eq(1, FoundationVersion.DNA_DATA_SCHEMA, "DNA data schema version");
        eq(1, FoundationVersion.RNA_DATA_SCHEMA, "RNA data schema version");
        eq(1, FoundationVersion.PROTEIN_DATA_SCHEMA, "protein data schema version");
        eq(14, FoundationModule.values().length, "FoundationModule drops removed organ and analysis modules");
        check(FoundationModule.BIOLOGY.dependencies().contains(FoundationModule.DNA),
                "biology may read DNA payloads through the shared module dependency");
    }

    // ------------------------------------------------------------------ network-validation codecs
    private static void codecValidationChecks() {
        // Vanilla ItemStack.validatedStreamCodec re-encodes every decoded stack component with
        // RegistryOps<NullOps>. NullOps rejects map inspection but supports mapBuilder, so payload
        // codecs must not call getMap/set/mergeToMap during encode or creative-slot packets fail
        // with "Not a map". Guard all four versioned data components here.
        var validationOps = RegistryAccess.EMPTY.createSerializationContext(NullOps.INSTANCE);
        DnaData dna = DnaData.single("crystal", "extract_purification", "minecraft:cow", "");
        check(DnaData.CODEC.encodeStart(validationOps, dna).result().isPresent(),
                "DNA codec survives NullOps item-stack validation");
        BiologicalExtractData extract = BiologicalExtractData.single("crystal", "minecraft:cow", "gene_extraction", "");
        check(BiologicalExtractData.CODEC.encodeStart(validationOps, extract).result().isPresent(),
                "extract codec survives NullOps item-stack validation");
        RnaType rnaType = RnaTypeRegistry.all().isEmpty() ? null : RnaTypeRegistry.all().iterator().next();
        if (rnaType != null) {
            RnaData rna = RnaData.of(rnaType, "transcription", 0L, RnaTypeRegistry.DEFAULT_TTL_TICKS);
            check(RnaData.CODEC.encodeStart(validationOps, rna).result().isPresent(),
                    "RNA codec survives NullOps item-stack validation");
        }
        String proteinId = ProteinRegistry.all().isEmpty() ? "x" : ProteinRegistry.all().iterator().next().id();
        ProteinData protein = ProteinData.of(proteinId, "protein_synthesizer");
        check(ProteinData.CODEC.encodeStart(validationOps, protein).result().isPresent(),
                "protein codec survives NullOps item-stack validation");
    }

    // ------------------------------------------------------------------ DNA data model
    private static void dnaModelChecks() {
        DnaData single = DnaData.single("crystal", "animal_extraction", "minecraft:cow", "个体-甲");
        eq(DnaDataType.SINGLE_GENE, single.type(), "single factory type");
        eq(1, single.distinctGenes(), "single distinct genes");
        eq(1, single.totalCopies(), "single total copies");
        eq(1, single.countOf("crystal"), "single gene count");
        check(single.isSingleGene() && !single.isCompleteGenome(), "single flags");
        eq("animal_extraction", single.sourceKind(), "single source kind");
        eq("minecraft:cow", single.sourceSpecies(), "single source species");
        check(single.hasSourceSpecies(), "hasSourceSpecies true");
        eq(FoundationVersion.DNA_DATA_SCHEMA, single.schemaVersion(), "single schema version");

        // canonical collection: duplicate gene entries merge, order independent
        DnaData merged = DnaData.of(null,
                List.of(new DnaGeneEntry("glow", 1), new DnaGeneEntry("crystal", 1), new DnaGeneEntry("glow", 1)),
                "combination", "minecraft:cow", "detail");
        eq(DnaDataType.MULTI_GENE, merged.type(), "null type inferred as multi");
        eq(2, merged.countOf("glow"), "duplicate entries merge counts");
        eq(3, merged.totalCopies(), "merged total copies");
        List<String> ids = merged.geneIds();
        check(ids.indexOf("crystal") < ids.indexOf("glow"), "genes follow registry order deterministically");
        eq(merged, DnaData.of(null, List.of(new DnaGeneEntry("crystal", 1), new DnaGeneEntry("glow", 2)),
                "combination", "minecraft:cow", "detail"), "collection semantics ignore order");

        // complete genome explicit type preserved even with one gene
        DnaData genome = DnaData.genome(List.of(new DnaGeneEntry("crystal", 1)), "minecraft:chicken", "genome-1");
        eq(DnaDataType.COMPLETE_GENOME, genome.type(), "complete genome type kept");
        check(genome.isCompleteGenome(), "complete genome flag");
        eq("animal_genome", genome.sourceKind(), "genome factory source kind");

        // one copy of two genes is multi; one gene with two copies is multi too
        eq(DnaDataType.MULTI_GENE, DnaData.fromGeneIds(List.of("crystal", "glow"), "x", "", "").type(),
                "two distinct genes is multi");
        eq(DnaDataType.MULTI_GENE, DnaData.of(DnaDataType.SINGLE_GENE,
                List.of(new DnaGeneEntry("crystal", 2)), "x", "", "").type(),
                "single-gene type with two copies demotes to multi");
        DnaData empty = DnaData.of(null, List.of(), "unknown", "", "");
        check(empty.isEmpty(), "empty DNA isEmpty");
        eq(0, empty.distinctGenes(), "empty DNA distinct count");

        DnaData round = jsonRoundTrip(DnaData.CODEC, merged);
        eq(merged, round, "DNA codec round trip");
        eq(merged.fingerprint(), round.fingerprint(), "DNA fingerprint stable through codec");
        JsonObject json = DnaData.CODEC.encodeStart(JsonOps.INSTANCE, merged).result().orElseThrow().getAsJsonObject();
        check(json.has("schema_version") && json.has("type") && json.has("genes"), "DNA JSON fields present: " + json);
        JsonObject legacy = new JsonObject();
        legacy.addProperty("type", "single_gene");
        JsonElement gene = JsonParser.parseString("{\"gene\":\"crystal\",\"count\":1}");
        var genes = new com.google.gson.JsonArray();
        genes.add(gene);
        legacy.add("genes", genes);
        DnaData legacyParsed = DnaData.CODEC.parse(JsonOps.INSTANCE, legacy).result().orElseThrow();
        eq(DnaDataType.SINGLE_GENE, legacyParsed.type(), "minimal legacy JSON decodes");
        eq(FoundationVersion.DNA_DATA_SCHEMA, legacyParsed.schemaVersion(), "missing schema defaults");
        eq("unknown", legacyParsed.sourceKind(), "missing source defaults to unknown");
        check(!legacyParsed.hasSourceSpecies(), "missing source species defaults to empty");

        // data structure has no stability/quality/expression-switch fields
        Set<String> fieldNames = new HashSet<>();
        json.keySet().forEach(fieldNames::add);
        check(!fieldNames.contains("stability") && !fieldNames.contains("quality")
                && !fieldNames.contains("order") && !fieldNames.contains("expression_enabled"),
                "DNA payload carries no stability/quality/order/switch fields");
    }

    // ------------------------------------------------------------------ limits + tags
    private static void dnaLimitAndTagChecks() {
        DnaLimits.resetOverrides();
        eq(DnaLimits.DEFAULT_LIMIT, DnaLimits.limitOf("crystal"), "ordinary gene default limit");
        eq(DnaLimits.SPECIAL_LIMIT, DnaLimits.limitOf("bioluminescence"), "mutation-only gene default special limit");
        check(DnaLimits.isSpecial("bioluminescence") && !DnaLimits.isSpecial("crystal"), "special classification");

        eq(2, DnaLimits.configure("crystal", 2), "configure returns clamped limit");
        eq(2, DnaLimits.limitOf("crystal"), "configured limit applied");
        eq(DnaLimits.MAX_LIMIT, DnaLimits.configure("crystal", 999), "configure clamps to MAX_LIMIT");
        eq(1, DnaLimits.configure("crystal", -5), "configure clamps low to 1");
        boolean threwUnknown = false;
        try {
            DnaLimits.configure("not_a_gene", 2);
        } catch (IllegalArgumentException expected) {
            threwUnknown = true;
        }
        check(threwUnknown, "configure unknown gene throws IllegalArgumentException");
        DnaLimits.resetOverrides();
        eq(DnaLimits.DEFAULT_LIMIT, DnaLimits.limitOf("crystal"), "resetOverrides restores default");

        for (String tag : List.of(DnaTags.PHOTOTROPHIC, DnaTags.CRYSTALLIZATION, DnaTags.BIOLUMINESCENCE,
                DnaTags.METABOLISM, DnaTags.STRUCTURE, DnaTags.REPRODUCTION)) {
            check(DnaTags.isKnownTag(tag), "known DNA tag " + tag);
            check(tag.startsWith("genecore:dna/"), "DNA tag namespace " + tag);
        }
        check(!DnaTags.isKnownTag("genecore:dna/not_real"), "unknown DNA tag rejected");
        check(DnaTags.geneHasTag("crystal", DnaTags.CRYSTALLIZATION), "crystal carries crystallization tag");
        check(DnaTags.geneHasTag("glow", DnaTags.BIOLUMINESCENCE)
                && DnaTags.geneHasTag("luminous", DnaTags.BIOLUMINESCENCE)
                && DnaTags.geneHasTag("bioluminescence", DnaTags.BIOLUMINESCENCE), "light genes carry biolum tag");
        check(DnaTags.geneHasTag("chicken_lay_egg", DnaTags.REPRODUCTION), "lay egg carries reproduction tag");
        check(DnaTags.geneHasTag("crystal", DnaTags.STRUCTURE), "structure-bearing gene carries structure tag");
        check(DnaTags.geneHasTag("hyper_metabolism", DnaTags.METABOLISM), "metabolic gene carries metabolism tag");
        check(DnaTags.tagsForGene("crystal").contains(DnaTags.CRYSTALLIZATION), "tagsForGene non-empty");
        check(DnaTags.tagsForGene("unknown_gene").isEmpty(), "unknown gene has no tags");

        DnaData mixed = DnaService.combine(DnaData.single("crystal", "a", "minecraft:cow", ""),
                DnaData.single("glow", "a", "minecraft:cow", "")).data();
        check(DnaTags.hasTag(mixed, DnaTags.CRYSTALLIZATION), "combined DNA keeps crystal tag");
        check(DnaTags.hasTag(mixed, DnaTags.BIOLUMINESCENCE), "combined DNA keeps glow tag");
        check(DnaTags.tagsOf(mixed).size() >= 2, "tagsOf aggregates member gene tags");
        check(DnaTags.tagsOf(DnaData.single("crystal", "a", "", "")).contains(DnaTags.CRYSTALLIZATION),
                "tagsOf single gene");
    }

    // ------------------------------------------------------------------ DNA service core
    private static void dnaServiceChecks() {
        eq(DnaService.Status.OK, DnaService.validate(DnaData.single("crystal", "x", "", "")).status(),
                "single gene validates");
        eq(DnaService.Status.EMPTY, DnaService.validate(null).status(), "null DNA rejected empty");
        eq(DnaService.Status.EMPTY, DnaService.validate(DnaData.of(null, List.of(), "x", "", "")).status(),
                "empty DNA rejected");
        eq(DnaService.Status.UNKNOWN_GENE,
                DnaService.validate(DnaData.fromGeneIds(List.of("crystal", "totally_unknown"), "x", "", "")).status(),
                "unknown gene rejected");
        eq(DnaService.Status.UNKNOWN_GENE, DnaService.single("totally_unknown", "x", "", "").status(),
                "single unknown rejected");

        // per-gene independent copy limits
        DnaLimits.resetOverrides();
        DnaLimits.configure("crystal", 2);
        DnaData twoCrystal = DnaService.addGene(DnaData.single("crystal", "x", "", ""), "crystal", 1).data();
        eq(2, twoCrystal.countOf("crystal"), "increase to configured limit");
        eq(DnaService.Status.MAX_COPIES, DnaService.addGene(twoCrystal, "crystal", 1).status(),
                "over configured limit rejected");
        eq(DnaService.Status.MAX_COPIES,
                DnaService.validate(DnaData.of(null, List.of(new DnaGeneEntry("crystal", 3)), "x", "", "")).status(),
                "validate rejects count over limit");
        DnaData bioFour = DnaData.of(null, List.of(new DnaGeneEntry("bioluminescence", 2)), "x", "", "");
        eq(DnaService.Status.MAX_COPIES, DnaService.validate(bioFour).status(),
                "mutation-only gene default limit 1 enforced");
        DnaLimits.resetOverrides();

        // combination
        DnaData crystal = DnaData.single("crystal", "animal_extraction", "minecraft:cow", "a");
        DnaData glow = DnaData.single("glow", "animal_extraction", "minecraft:cow", "b");
        DnaService.Result combined = DnaService.combine(crystal, glow);
        check(combined.ok(), "compatible DNA combines");
        eq(2, combined.data().distinctGenes(), "combined distinct genes");
        eq(DnaDataType.MULTI_GENE, combined.data().type(), "combined type multi");
        eq("combination", combined.data().sourceKind(), "combined source kind");
        eq("minecraft:cow", combined.data().sourceSpecies(), "combined species preserved");
        check(combined.data().sourceDetail().contains("merge:"), "combined detail traces merge");
        check(crystal.distinctGenes() == 1 && glow.distinctGenes() == 1, "original DNAs untouched by combine");

        DnaService.Result sameGene = DnaService.combine(crystal, DnaData.single("crystal", "x", "minecraft:cow", ""));
        check(sameGene.ok(), "same gene combination allowed");
        eq(2, sameGene.data().countOf("crystal"), "same gene counts add");

        // default crystal limit 4: two copies + two copies reaches the cap, +1 more is rejected
        DnaData crystal4 = DnaService.addGene(twoCrystal, "crystal", 2).data();
        eq(4, crystal4.countOf("crystal"), "reach default cap 4");
        eq(DnaService.Status.MAX_COPIES, DnaService.combine(crystal4, crystal).status(),
                "combine exceeding cap rejected as a whole");
        DnaData bio = DnaData.single("bioluminescence", "x", "", "");
        eq(DnaService.Status.MAX_COPIES, DnaService.combine(bio, bio).status(),
                "special gene duplicated by combine rejected");

        // species
        DnaService.Result diffSpecies = DnaService.combine(
                DnaData.single("crystal", "x", "minecraft:cow", ""),
                DnaData.single("glow", "x", "minecraft:chicken", ""));
        eq(DnaService.Status.INCOMPATIBLE_SPECIES, diffSpecies.status(), "cross-species DNA combine rejected");
        DnaService.Result badSpecies = DnaService.combine(
                DnaData.single("cow_milk", "x", "minecraft:chicken", ""),
                DnaData.single("crystal", "x", "minecraft:chicken", ""));
        // Built-in genes currently have empty compatibleSpecies (compatible with all species), so the
        // species field is provenance; combining within one species succeeds.
        check(badSpecies.ok(), "genes without species restriction combine under the shared species");

        // conflicts: armor <-> swift
        check(DnaService.conflictBetween("armor", "swift") != null, "armor/swift conflict detected both ways");
        check(DnaService.conflictBetween("swift", "armor") != null, "conflict symmetric");
        check(DnaService.conflictBetween("crystal", "glow") == null, "crystal/glow compatible");
        DnaService.Result conflict = DnaService.combine(
                DnaData.single("armor", "x", "minecraft:cow", ""),
                DnaData.single("swift", "x", "minecraft:cow", ""));
        eq(DnaService.Status.CONFLICT, conflict.status(), "conflicting genes cannot combine");
        eq(DnaService.Status.CONFLICT,
                DnaService.validate(DnaData.fromGeneIds(List.of("armor", "swift"), "x", "", "")).status(),
                "conflicting DNA fails validation");
        eq("conflict", DnaService.Status.CONFLICT.id(), "status id stable");
        check(DnaService.Status.CONFLICT.messageKey().startsWith("message.genecore.dna.status."),
                "status message key namespace");
        check(DnaService.normalizeStatusKey(null).equals("malformed"), "normalizeStatusKey null safe");

        // genome combine keeps complete genome type
        DnaData genome = DnaService.fromGenome("minecraft:chicken",
                new Genome(List.of(new GeneAllele("chicken_feather", true),
                        new GeneAllele("chicken_lay_egg", true))), "animal-1").data();
        eq(DnaDataType.COMPLETE_GENOME, genome.type(), "fromGenome builds complete genome");
        DnaService.Result withGenome = DnaService.combine(genome, DnaData.single("crystal", "x", "minecraft:chicken", ""));
        check(withGenome.ok(), "genome + compatible gene combines");
        eq(DnaDataType.COMPLETE_GENOME, withGenome.data().type(), "combining with genome stays complete genome");

        // add / remove / decrease / replace immutability and rules
        DnaData base = DnaService.combine(DnaData.single("crystal", "x", "minecraft:cow", ""),
                DnaData.single("glow", "x", "minecraft:cow", "")).data();
        DnaService.Result addNew = DnaService.addGene(base, "giant", 1);
        check(addNew.ok() && addNew.data().contains("giant") && !base.contains("giant"),
                "addGene appends a new gene without mutating input");
        check(DnaService.addGene(base, "unknown", 1).status() == DnaService.Status.UNKNOWN_GENE,
                "addGene unknown rejected");
        eq(DnaService.Status.EMPTY_GENE, DnaService.addGene(base, "giant", 0).status(), "addGene non-positive rejected");
        eq(DnaService.Status.CONFLICT, DnaService.addGene(
                DnaData.single("armor", "x", "", ""), "swift", 1).status(), "addGene conflict rejected");
        check(DnaService.addGene(base, "cow_milk", 1).ok(),
                "addGene accepts unrestricted built-in gene in shared-species DNA");

        DnaService.Result removed = DnaService.removeGene(base, "glow");
        check(removed.ok() && !removed.data().contains("glow") && removed.data().contains("crystal"),
                "removeGene removes all copies of one gene");
        eq(DnaDataType.SINGLE_GENE, removed.data().type(), "remove leaves single gene type inferred");
        eq(DnaService.Status.GENE_ABSENT, DnaService.removeGene(base, "giant").status(), "remove absent rejected");
        eq(DnaService.Status.EMPTY, DnaService.removeGene(DnaData.single("crystal", "x", "", ""), "crystal").status(),
                "remove last gene yields EMPTY");
        check(base.contains("glow"), "removeGene does not mutate input");

        DnaData doubled = DnaService.addGene(base, "crystal", 1).data();
        eq(2, doubled.countOf("crystal"), "crystal duplicate added");
        DnaService.Result decreased = DnaService.decreaseGene(doubled, "crystal", 1);
        check(decreased.ok() && decreased.data().countOf("crystal") == 1, "decreaseGene removes one copy");
        eq(DnaService.Status.LAST_COPY, DnaService.decreaseGene(base, "crystal", 1).status(),
                "decreaseGene keeps last copy");
        eq(DnaService.Status.INSUFFICIENT_COUNT, DnaService.decreaseGene(doubled, "crystal", 5).status(),
                "decreaseGene large amount rejected");
        eq(DnaService.Status.GENE_ABSENT, DnaService.decreaseGene(base, "giant", 1).status(),
                "decreaseGene absent rejected");

        DnaService.Result replaced = DnaService.replaceGene(base, "glow", "giant");
        check(replaced.ok() && !replaced.data().contains("glow") && replaced.data().contains("giant")
                && replaced.data().contains("crystal"), "replaceGene swaps old for new");
        eq(DnaService.Status.SAME_GENE, DnaService.replaceGene(base, "glow", "glow").status(),
                "replaceGene same gene rejected");
        eq(DnaService.Status.GENE_ABSENT, DnaService.replaceGene(base, "giant", "armor").status(),
                "replaceGene missing old rejected");
        eq(DnaService.Status.CONFLICT, DnaService.replaceGene(
                DnaService.combine(DnaData.single("armor", "x", "", ""), DnaData.single("crystal", "x", "", "")).data(),
                "crystal", "swift").status(), "replaceGene into conflicting gene rejected");
        eq(DnaService.Status.UNKNOWN_GENE, DnaService.replaceGene(base, "glow", "not_real").status(),
                "replaceGene unknown new rejected");
        check(base.contains("glow") && !base.contains("giant"), "replaceGene leaves input unchanged");
    }

    // ------------------------------------------------------------------ extraction + copy
    private static void dnaExtractionChecks() {
        Genome genome = new Genome(List.of(new GeneAllele("crystal", true), new GeneAllele("glow", true),
                new GeneAllele("chicken_feather", true)));
        Random random = new Random(42L);
        Set<String> observed = new HashSet<>();
        for (int i = 0; i < 40; i++) {
            DnaService.Extraction extraction = DnaService.extractRandom(genome, "minecraft:chicken", "individual-7",
                    random);
            check(extraction.ok(), "random extraction succeeds for non-empty genome");
            DnaData data = extraction.data();
            eq(DnaDataType.SINGLE_GENE, data.type(), "extraction yields single-gene DNA");
            eq(1, data.distinctGenes(), "extraction yields exactly one gene");
            eq(1, data.totalCopies(), "extraction yields one copy");
            check(genome.hasGene(extraction.sourceGeneId()), "extracted gene belongs to the real genome");
            check(data.geneIds().get(0).equals(extraction.sourceGeneId()), "extraction gene id consistent");
            eq("animal_extraction", data.sourceKind(), "extraction source kind");
            eq("minecraft:chicken", data.sourceSpecies(), "extraction source species");
            eq("individual-7", data.sourceDetail(), "extraction source detail keeps individual id");
            observed.add(extraction.sourceGeneId());
        }
        check(observed.size() >= 2, "different genes can be extracted from the same animal");
        eq(DnaService.Status.EMPTY, DnaService.extractRandom(Genome.empty(), "minecraft:cow", "x", random).status(),
                "empty genome extraction rejected");
        Genome onlyUnknown = new Genome(List.of(new GeneAllele("not_a_gene", true)));
        eq(DnaService.Status.UNKNOWN_GENE, DnaService.extractRandom(onlyUnknown, "minecraft:cow", "x", random).status(),
                "genome without known genes rejected");

        DnaService.Result fromGenomeEmpty = DnaService.fromGenome("minecraft:cow", Genome.empty(), "");
        eq(DnaService.Status.EMPTY, fromGenomeEmpty.status(), "fromGenome rejects empty genome");
    }

    private static void dnaEditAndCopyChecks() {
        DnaData single = DnaData.single("crystal", "x", "minecraft:cow", "");
        DnaData multi = DnaService.combine(single, DnaData.single("glow", "x", "minecraft:cow", "")).data();
        DnaData genome = DnaData.genome(List.of(new DnaGeneEntry("crystal", 1), new DnaGeneEntry("glow", 1)),
                "minecraft:cow", "g");

        // basic replicator: single-gene only
        check(DnaCopyTier.BASIC_SINGLE_ONLY.canCopy(single), "basic replicator copies single-gene DNA");
        check(!DnaCopyTier.BASIC_SINGLE_ONLY.canCopy(multi), "basic replicator rejects multi-gene DNA");
        check(!DnaCopyTier.BASIC_SINGLE_ONLY.canCopy(genome), "basic replicator rejects complete genome");
        eq(DnaService.Status.COPY_TIER_TOO_LOW, DnaService.copy(multi, DnaCopyTier.BASIC_SINGLE_ONLY).status(),
                "copy returns COPY_TIER_TOO_LOW for basic/multi");
        DnaService.Result singleCopy = DnaService.copy(single, DnaCopyTier.BASIC_SINGLE_ONLY);
        check(singleCopy.ok(), "basic copy succeeds");
        eq(single, singleCopy.data(), "copy content identical");
        check(singleCopy.data() != single, "copy is a new validated instance");
        check(DnaService.sameContent(single, singleCopy.data()), "sameContent true for copy");

        // advanced replicator: all three types
        check(DnaCopyTier.ADVANCED_MULTI_AND_GENOME.canCopy(multi), "advanced copies multi-gene DNA");
        check(DnaCopyTier.ADVANCED_MULTI_AND_GENOME.canCopy(genome), "advanced copies complete genome");
        check(DnaCopyTier.ADVANCED_MULTI_AND_GENOME.canCopy(single), "advanced copies single-gene DNA");
        DnaService.Result multiCopy = DnaService.copy(multi, DnaCopyTier.ADVANCED_MULTI_AND_GENOME);
        check(multiCopy.ok() && multiCopy.data().equals(multi), "advanced multi copy identical");
        DnaService.Result genomeCopy = DnaService.copy(genome, DnaCopyTier.ADVANCED_MULTI_AND_GENOME);
        check(genomeCopy.ok() && genomeCopy.data().equals(genome)
                && genomeCopy.data().type() == DnaDataType.COMPLETE_GENOME, "advanced genome copy identical");
        eq(DnaDataType.MULTI_GENE, multiCopy.data().type(), "multi copy keeps type");
        eq(2, multiCopy.data().totalCopies(), "multi copy keeps total copies");
        DnaData invalid = DnaData.of(null, List.of(new DnaGeneEntry("crystal", 9)), "x", "", "");
        eq(DnaService.Status.MAX_COPIES, DnaService.copy(invalid, DnaCopyTier.ADVANCED_MULTI_AND_GENOME).status(),
                "copy refuses invalid source data");
        eq(DnaService.Status.COPY_TIER_TOO_LOW, DnaService.copy(multi, null).status(),
                "null tier defaults to basic and rejects multi-gene DNA");
        check(DnaService.copy(single, null).ok(), "null tier defaults to basic for single-gene DNA");

        // complex editor modes and consumption rules
        check(DnaEditorService.Mode.ADD.consumesReagent() && !DnaEditorService.Mode.REMOVE.consumesReagent()
                && DnaEditorService.Mode.REPLACE.consumesReagent() && DnaEditorService.Mode.INCREASE.consumesReagent()
                && !DnaEditorService.Mode.DECREASE.consumesReagent(), "editor mode reagent consumption table");
        eq(DnaEditorService.Mode.REPLACE, DnaEditorService.Mode.fromId("replace"), "mode fromId");
        check(DnaEditorService.Mode.fromId("?") == null, "unknown mode id null");
        eq(DnaEditorService.Mode.INCREASE, DnaEditorService.Mode.byOrdinal(3), "mode byOrdinal");
        check(DnaEditorService.Mode.byOrdinal(99) == null && DnaEditorService.Mode.byOrdinal(-1) == null,
                "mode byOrdinal out of range null");

        DnaData giant = DnaData.single("giant", "x", "minecraft:cow", "");
        DnaEditorService.Plan add = DnaEditorService.plan(single, giant, null, DnaEditorService.Mode.ADD);
        check(add.ok() && add.consumesTarget() && add.consumesReagent(), "ADD plan consumes reagent");
        check(add.result().contains("giant") && add.result().contains("crystal"), "ADD result contains both genes");
        eq("giant", add.reagentGene(), "ADD plan reports reagent gene");
        eq(DnaService.Status.DUPLICATE_GENE,
                DnaEditorService.plan(single, single, null, DnaEditorService.Mode.ADD).status(),
                "ADD duplicate gene rejected");
        DnaEditorService.Plan addNoReagent = DnaEditorService.plan(single, null, null, DnaEditorService.Mode.ADD);
        eq(DnaService.Status.NEEDS_REAGENT, addNoReagent.status(), "ADD missing reagent");
        check(!addNoReagent.consumesTarget() && !addNoReagent.consumesReagent(),
                "failed ADD consumes nothing");
        eq(DnaService.Status.REAGENT_NOT_SINGLE,
                DnaEditorService.plan(single, multi, null, DnaEditorService.Mode.ADD).status(),
                "ADD multi-gene reagent rejected");

        DnaEditorService.Plan increase = DnaEditorService.plan(single, single, null, DnaEditorService.Mode.INCREASE);
        check(increase.ok() && increase.consumesReagent() && increase.result().countOf("crystal") == 2,
                "INCREASE adds one copy and consumes reagent");
        eq(DnaService.Status.GENE_ABSENT,
                DnaEditorService.plan(single, giant, null, DnaEditorService.Mode.INCREASE).status(),
                "INCREASE absent gene rejected");

        DnaEditorService.Plan remove = DnaEditorService.plan(multi, null, single, DnaEditorService.Mode.REMOVE);
        check(remove.ok() && !remove.consumesReagent() && !remove.result().contains("crystal")
                && remove.result().contains("glow"), "REMOVE removes selected gene without reagent consumption");
        eq(DnaService.Status.NEEDS_SELECTOR,
                DnaEditorService.plan(multi, null, null, DnaEditorService.Mode.REMOVE).status(),
                "REMOVE requires selector when target has multiple genes");
        eq(DnaService.Status.SELECTOR_NOT_SINGLE,
                DnaEditorService.plan(multi, null, multi, DnaEditorService.Mode.REMOVE).status(),
                "REMOVE rejects multi-gene selector");
        DnaEditorService.Plan removeSingleImplicit =
                DnaEditorService.plan(single, null, null, DnaEditorService.Mode.REMOVE);
        eq(DnaService.Status.EMPTY, removeSingleImplicit.status(), "REMOVE implicit single gene would empty DNA");

        DnaData doubled = DnaService.addGene(single, "crystal", 1).data();
        DnaData crystalSelector = DnaData.single("crystal", "x", "minecraft:cow", "");
        DnaEditorService.Plan decrease = DnaEditorService.plan(doubled, null, crystalSelector, DnaEditorService.Mode.DECREASE);
        check(decrease.ok() && !decrease.consumesReagent() && decrease.result().countOf("crystal") == 1,
                "DECREASE removes one copy without consuming reagent");
        DnaEditorService.Plan decreaseLast = DnaEditorService.plan(single, null, crystalSelector, DnaEditorService.Mode.DECREASE);
        eq(DnaService.Status.LAST_COPY, decreaseLast.status(), "DECREASE last copy rejected");
        check(decreaseLast.result() == null && !decreaseLast.consumesTarget() && !decreaseLast.consumesReagent(),
                "failed DECREASE consumes nothing");

        DnaData selectorGlow = DnaData.single("glow", "x", "minecraft:cow", "");
        DnaEditorService.Plan replace = DnaEditorService.plan(multi, giant, selectorGlow, DnaEditorService.Mode.REPLACE);
        check(replace.ok() && replace.consumesReagent() && !replace.result().contains("glow")
                && replace.result().contains("crystal") && replace.result().contains("giant"),
                "REPLACE swaps selected old gene with reagent gene");
        eq("giant", replace.reagentGene(), "REPLACE reports new gene");
        eq("glow", replace.selectorGene(), "REPLACE reports old selector gene");
        DnaEditorService.Plan replaceSame = DnaEditorService.plan(multi, selectorGlow, selectorGlow, DnaEditorService.Mode.REPLACE);
        eq(DnaService.Status.SAME_GENE, replaceSame.status(), "REPLACE same gene rejected");
        eq(DnaService.Status.NEEDS_SELECTOR,
                DnaEditorService.plan(multi, giant, null, DnaEditorService.Mode.REPLACE).status(),
                "REPLACE requires selector for multi-gene target");
        check(DnaEditorService.singleDistinctGene(single).equals("crystal")
                && DnaEditorService.singleDistinctGene(multi) == null, "singleDistinctGene helper");
    }

    // ------------------------------------------------------------------ RNA
    private static void rnaChecks() {
        eq(60, RnaTypeRegistry.size(), "one natural RNA type per registered protein");
        eq(ProteinRegistry.all().size(), RnaTypeRegistry.size(), "RNA registry matches protein registry");
        RnaType crystalRna = RnaTypeRegistry.forProtein("crystal_nucleation_enzyme");
        RnaType crystalInternal = RnaTypeRegistry.forProtein("crystal_lattice_protein");
        check(crystalRna != null && crystalInternal != null, "crystal RNA types registered");
        eq("crystal", crystalRna.sourceGeneId(), "RNA type keeps source gene");
        eq("crystal_nucleation_enzyme", crystalRna.proteinId(), "RNA type keeps target protein");
        check(crystalRna.fullId().startsWith("genecore:rna_type/"), "RNA type full id namespace");
        eq(2, RnaTypeRegistry.forGene("crystal").size(), "crystal gene has both natural RNA types");
        check(RnaTypeRegistry.forGene("chicken_feather").size() >= 1, "non-industrial gene has internal RNA");
        eq(0, RnaTypeRegistry.forGene("not_a_gene").size(), "unknown gene has no RNA type");
        check(RnaTypeRegistry.get("not_a_type") == null, "unknown RNA type lookup null");
        check(BiologicalTags.tagsForRna(crystalRna).stream().allMatch(BiologicalTags::isKnownRnaTag),
                "RNA tags come from known RNA tag set");
        check(!BiologicalTags.tagsForRna(crystalRna).isEmpty(), "RNA type has at least one tag");
        check(crystalRna.ttlTicks() > 0 && crystalRna.categoryTag().startsWith("genecore:rna/"),
                "RNA type ttl/category valid");

        // separate structure + lifecycle
        RnaData rna = RnaData.of(crystalRna, "test-info", 100L, 50);
        eq(FoundationVersion.RNA_DATA_SCHEMA, rna.schemaVersion(), "RNA schema");
        eq(crystalRna.id(), rna.rnaTypeId(), "RNA type id");
        eq("crystal", rna.sourceGeneId(), "RNA source gene");
        eq("crystal_nucleation_enzyme", rna.proteinId(), "RNA target protein");
        eq("test-info", rna.transcriptionInfo(), "RNA transcription info");
        check(rna.usable(100L) && rna.usable(149L) && !rna.usable(150L), "RNA lifetime boundary");
        check(rna.expired(150L), "RNA expiry");
        RnaData round = jsonRoundTrip(RnaData.CODEC, rna);
        eq(rna, round, "RNA codec round trip");
        RnaData invalidated = rna.withValid(false);
        check(!invalidated.usable(100L) && invalidated.expired(100L) == rna.expired(100L),
                "invalidated RNA is unusable");
        eq(RnaTranscriptionService.RnaStatus.INVALIDATED,
                RnaTranscriptionService.validate(invalidated, 100L, false).status(), "invalidated status");
        eq(RnaTranscriptionService.RnaStatus.EXPIRED,
                RnaTranscriptionService.validate(rna, 150L, false).status(), "expired status");

        // transcription from unified DNA
        DnaData crystal = DnaData.single("crystal", "animal_extraction", "minecraft:cow", "x");
        RnaTranscriptionService.Result result = RnaTranscriptionService.transcribe(crystal, 10L, 100, 64);
        check(result.ok(), "crystal DNA transcribes");
        eq(2, result.rna().size(), "one copy of crystal yields its two natural RNA types");
        Set<String> proteins = new HashSet<>();
        for (RnaData piece : result.rna()) {
            eq("crystal", piece.sourceGeneId(), "transcribed RNA keeps source gene");
            eq(10L, piece.createdAtTick(), "transcription timestamp set");
            eq(100, piece.ttlTicks(), "transcription ttl set");
            check(piece.transcriptionInfo().contains("gene=crystal"), "transcription info records gene");
            check(RnaTypeRegistry.get(piece.rnaTypeId()) != null, "transcribed RNA type registered");
            proteins.add(piece.proteinId());
        }
        eq(Set.of("crystal_lattice_protein", "crystal_nucleation_enzyme"), proteins,
                "transcription covers internal and industrial proteins of the gene");

        DnaData multi = DnaService.combine(crystal, DnaData.single("glow", "x", "minecraft:cow", "")).data();
        RnaTranscriptionService.Result multiResult = RnaTranscriptionService.transcribe(multi, 20L, 100, 64);
        check(multiResult.ok(), "multi-gene DNA transcribes");
        eq(3, multiResult.rna().size(), "each gene yields its own natural RNA only (crystal 2 + glow 1)");
        check(multiResult.rna().stream().anyMatch(r -> r.sourceGeneId().equals("crystal"))
                && multiResult.rna().stream().anyMatch(r -> r.sourceGeneId().equals("glow")),
                "multi-gene transcription keeps per-gene RNA");
        check(multiResult.rna().stream().allMatch(r -> multi.contains(r.sourceGeneId())),
                "no RNA is produced from absent genes");

        DnaData doubled = DnaService.addGene(crystal, "crystal", 1).data();
        eq(4, RnaTranscriptionService.transcribe(doubled, 0L, 100, 64).rna().size(),
                "two DNA copies produce two copies of each natural RNA type");
        eq(RnaTranscriptionService.Status.CAPACITY_EXCEEDED,
                RnaTranscriptionService.transcribe(crystal, 0L, 100, 1).status(),
                "capacity checked before producing RNA");
        check(RnaTranscriptionService.transcribe(crystal, 0L, 100, 1).rna().isEmpty(),
                "capacity failure returns no partial RNA");
        eq(RnaTranscriptionService.Status.EMPTY_DNA,
                RnaTranscriptionService.transcribe(null, 0L, 100, 64).status(), "null DNA rejected");
        eq(RnaTranscriptionService.Status.EMPTY_DNA,
                RnaTranscriptionService.transcribe(DnaData.of(null, List.of(), "x", "", ""), 0L, 100, 64).status(),
                "empty DNA rejected");
        DnaData unknownDna = DnaData.fromGeneIds(List.of("unknown_gene"), "x", "", "");
        eq(RnaTranscriptionService.Status.UNKNOWN_GENE,
                RnaTranscriptionService.transcribe(unknownDna, 0L, 100, 64).status(), "unknown gene DNA rejected");
        DnaData invalidDna = DnaData.of(null, List.of(new DnaGeneEntry("crystal", 9)), "x", "", "");
        eq(RnaTranscriptionService.Status.INVALID_DNA,
                RnaTranscriptionService.transcribe(invalidDna, 0L, 100, 64).status(), "invalid DNA rejected");

        // transcription directly from active gene ids (animal internal expression path)
        RnaTranscriptionService.Result fromGenes = RnaTranscriptionService.transcribeGenes(
                List.of("crystal", "glow", "crystal"), 0L, 100, 64);
        check(fromGenes.ok(), "gene-id transcription works");
        eq(3, fromGenes.rna().size(), "duplicate gene ids de-duplicated, one RNA per natural type");
        check(RnaTranscriptionService.transcribeGenes(List.of(), 0L, 100, 64).status()
                == RnaTranscriptionService.Status.EMPTY_DNA, "empty gene list rejected");
        eq(RnaTranscriptionService.Status.UNKNOWN_GENE,
                RnaTranscriptionService.transcribeGenes(List.of("crystal", "bad_gene"), 0L, 100, 64).status(),
                "unknown active gene rejected");

        // validation tampering
        RnaType crystalInternalType = crystalInternal;
        RnaData wrongSource = new RnaData(1, crystalRna.id(), "glow", crystalRna.proteinId(), "", true, 0L, 100);
        eq(RnaTranscriptionService.RnaStatus.SOURCE_MISMATCH,
                RnaTranscriptionService.validate(wrongSource, 0L, false).status(), "source mismatch detected");
        RnaData wrongTarget = new RnaData(1, crystalRna.id(), "crystal", "glow_protein", "", true, 0L, 100);
        eq(RnaTranscriptionService.RnaStatus.TARGET_MISMATCH,
                RnaTranscriptionService.validate(wrongTarget, 0L, false).status(), "target mismatch detected");
        RnaData badType = new RnaData(1, "not_a_type", "crystal", crystalRna.proteinId(), "", true, 0L, 100);
        eq(RnaTranscriptionService.RnaStatus.UNKNOWN_RNA_TYPE,
                RnaTranscriptionService.validate(badType, 0L, false).status(), "unknown RNA type detected");
        eq(RnaTranscriptionService.RnaStatus.INVALID_DATA,
                RnaTranscriptionService.validate(null, 0L, false).status(), "null RNA rejected");
        RnaData internalRna = RnaData.of(crystalInternalType, "x", 100L, 100);
        check(RnaTranscriptionService.validate(internalRna, 0L, false).ok(),
                "internal RNA valid for in-vivo translation");
        eq(RnaTranscriptionService.RnaStatus.NOT_MATERIALIZABLE,
                RnaTranscriptionService.validate(internalRna, 0L, true).status(),
                "internal RNA cannot be materialized");
        RnaData industrialRna = RnaData.of(crystalRna, "x", 0L, 100);
        check(RnaTranscriptionService.validate(industrialRna, 0L, true).ok(),
                "industrial RNA valid for protein synthesis");
        eq(2, RnaTranscriptionService.usableRna(List.of(rna, rna.withValid(false), internalRna), 100L).size(),
                "usableRna filters only invalid entries (internal/industrial both usable)");
        check(RnaTranscriptionService.Status.CAPACITY_EXCEEDED.messageKey()
                .startsWith("message.genecore.rna.status."), "RNA status message key");
        check(RnaTranscriptionService.RnaStatus.EXPIRED.messageKey()
                .startsWith("message.genecore.rna.validation."), "RNA validation message key");
    }

    // ------------------------------------------------------------------ proteins
    private static void proteinChecks() {
        eq(12, ProteinRegistry.industrial().size(), "twelve natural industrial proteins remain");
        eq(48, ProteinRegistry.internal().size(), "forty-eight v1.0 P1 internal proteins remain");
        eq(12L, ProteinRegistry.all().stream().filter(ProteinRegistry::materializable).count(),
                "only industrial proteins are materializable");
        for (String id : List.of("crystal_nucleation_enzyme", "biofluorescein_synthase", "luminous_photoprotein",
                "cryo_industrial_enzyme", "thermostable_industrial_enzyme", "venom_industrial_enzyme")) {
            ProteinDefinition def = ProteinRegistry.get(id);
            check(def != null && ProteinRegistry.materializable(id), "industrial protein registered " + id);
            ProteinSynthesis.Profile profile = ProteinSynthesis.profileOf(id);
            check(profile != null && profile.energy() > 0 && profile.ticks() > 0,
                    "protein synthesis profile positive " + id);
            eq(def.id(), profile.proteinId(), "profile protein id matches " + id);
            check(profile.energy() >= 1000 && profile.ticks() >= 60, "profile within designed range " + id);
        }
        check(!ProteinRegistry.materializable("crystal_lattice_protein"), "internal protein not materializable");
        check(ProteinSynthesis.energy("crystal_nucleation_enzyme") == 1200
                && ProteinSynthesis.ticks("crystal_nucleation_enzyme") == 100, "crystal enzyme profile exact");
        check(ProteinSynthesis.energy("crystal_nucleation_enzyme")
                != ProteinSynthesis.energy("biofluorescein_synthase"), "different proteins have different energy");
        check(ProteinSynthesis.profileOf("crystal_lattice_protein") == null
                || ProteinSynthesis.profileOf("crystal_lattice_protein").ticks() > 0,
                "profileOf unknown/internal returns null or safe fallback");
        for (ProteinDefinition def : ProteinRegistry.all()) {
            Set<String> tags = BiologicalTags.tagsForProtein(def);
            check(!tags.isEmpty(), "protein has category tags " + def.id());
            check(tags.stream().allMatch(BiologicalTags::isKnownProteinTag),
                    "protein tags are from known set " + def.id());
        }
        for (String tag : List.of(BiologicalTags.PROTEIN_STRUCTURAL, BiologicalTags.PROTEIN_FUNCTIONAL,
                BiologicalTags.PROTEIN_METABOLIC, BiologicalTags.PROTEIN_ENZYME, BiologicalTags.PROTEIN_INDUSTRIAL,
                BiologicalTags.PROTEIN_RESEARCH, BiologicalTags.PROTEIN_SPECIAL)) {
            check(BiologicalTags.isKnownProteinTag(tag), "known protein tag " + tag);
        }
        check(!BiologicalTags.isKnownProteinTag("genecore:protein/nope"), "unknown protein tag rejected");
        eq(BiologicalTags.RNA_STRUCTURAL, BiologicalTags.rnaTagForProteinTag(BiologicalTags.PROTEIN_STRUCTURAL),
                "structural protein maps to structural RNA tag");
        eq(BiologicalTags.RNA_ENZYMATIC, BiologicalTags.rnaTagForProteinTag(BiologicalTags.PROTEIN_ENZYME),
                "enzyme protein maps to enzymatic RNA tag");
        eq("", BiologicalTags.rnaTagForProteinTag("unknown"), "unknown protein tag maps to empty RNA tag");

        ProteinData data = ProteinData.of("crystal_nucleation_enzyme", "protein_synthesizer");
        eq(FoundationVersion.PROTEIN_DATA_SCHEMA, data.schemaVersion(), "protein data schema");
        eq("crystal_nucleation_enzyme", data.proteinId(), "protein data id");
        eq("protein_synthesizer", data.sourceKind(), "protein data source");
        check(data.refersToRegisteredProtein() && data.isMaterializable(), "protein data materializable");
        eq(data, jsonRoundTrip(ProteinData.CODEC, data), "protein data codec round trip");
        ProteinData unknown = ProteinData.of("not_a_protein", "x");
        check(!unknown.refersToRegisteredProtein() && !unknown.isMaterializable(),
                "unknown protein data not materializable");
        ProteinData internal = ProteinData.of("crystal_lattice_protein", "x");
        check(internal.refersToRegisteredProtein() && !internal.isMaterializable(),
                "internal protein data not materializable");

        // translation consumes RNA, never DNA
        DnaData crystal = DnaData.single("crystal", "x", "minecraft:cow", "");
        RnaTranscriptionService.Result transcription = RnaTranscriptionService.transcribe(crystal, 0L, 100, 64);
        List<com.genecore.foundation.biology.ProteinAmount> internalTranslation =
                ProteinRegistry.translateInternalRna(transcription.rna());
        check(internalTranslation.stream().anyMatch(p -> p.proteinId().equals("crystal_lattice_protein")),
                "internal translation yields internal protein");
        check(internalTranslation.stream().noneMatch(p -> p.proteinId().equals("crystal_nucleation_enzyme")),
                "internal translation excludes industrial proteins");
        List<com.genecore.foundation.biology.ProteinAmount> allTranslation =
                ProteinRegistry.translateAllRna(transcription.rna());
        check(allTranslation.stream().anyMatch(p -> p.proteinId().equals("crystal_nucleation_enzyme")),
                "full translation yields industrial protein");
        List<com.genecore.foundation.biology.ProteinAmount> expiredTranslation =
                ProteinRegistry.translateAllRna(transcription.rna().stream()
                        .map(r -> r.withCreatedAt(0L, 100)).toList());
        check(!expiredTranslation.isEmpty(), "RNA translated at its creation tick");
        RnaData invalidated = transcription.rna().get(0).withValid(false);
        check(ProteinRegistry.translateAllRna(List.of(invalidated)).isEmpty(),
                "invalidated RNA cannot be translated");
        RnaData tampered = new RnaData(1, transcription.rna().get(0).rnaTypeId(), "glow",
                transcription.rna().get(0).proteinId(), "", true, 0L, 100);
        check(ProteinRegistry.translateAllRna(List.of(tampered)).isEmpty(),
                "tampered RNA is rejected by translation");
        check(ProteinRegistry.translateAllRna(List.of()).isEmpty(), "empty RNA list yields no proteins");
    }

    // ------------------------------------------------------------------ animal internal expression reuses central dogma
    private static void expressionIntegrationChecks() {
        Genome genome = new Genome(List.of(new GeneAllele("crystal", true),
                new GeneAllele("luminous", true), new GeneAllele("chicken_lay_egg", true)));
        ExpressionInput input = ExpressionInput.of("minecraft:chicken", genome, "ADULT", 1.0f, "", 1);
        ExpressionResult result = ExpressionService.evaluate(input);
        check(result.hasGene("crystal") && result.hasGene("luminous"), "genes expressed");
        check(result.proteins().stream().anyMatch(p -> p.proteinId().equals("crystal_lattice_protein")),
                "expression outputs crystal internal protein through RNA");
        check(result.proteins().stream().anyMatch(p -> p.proteinId().equals("luminous_luciferase"))
                || result.proteins().stream().anyMatch(p -> p.proteinId().equals("photophore_glow_protein")),
                "expression outputs luminous internal protein through RNA");
        check(result.proteins().stream().anyMatch(p -> p.proteinId().equals("oviposition_factor")),
                "expression outputs lay-egg internal protein through RNA");
        check(result.proteins().stream().noneMatch(p -> p.proteinId().equals("crystal_nucleation_enzyme")
                || p.proteinId().equals("luminous_photoprotein")),
                "animal internal expression never produces industrial proteins");
        check(result.proteins().stream().allMatch(p -> ProteinRegistry.get(p.proteinId()) != null
                && !ProteinRegistry.materializable(p.proteinId())),
                "all expression proteins are registered internal proteins");
        check(!result.appearance().traits().isEmpty(),
                "expression still updates appearance from genome (organ runtime removed)");
    }

    // ------------------------------------------------------------------ resources / registrations
    private static JsonObject loadJson(String path) {
        InputStream stream = GeneCoreStage21CentralDogmaLogicTest.class.getClassLoader().getResourceAsStream(path);
        check(stream != null, "resource present: " + path);
        try (InputStream in = stream; InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (Exception e) {
            throw new AssertionError("cannot read resource " + path, e);
        }
    }

    private static void resourceChecks() {
        JsonObject en = loadJson("assets/genecore/lang/en_us.json");
        JsonObject zh = loadJson("assets/genecore/lang/zh_cn.json");
        eq(846, en.size(), "English language key count");
        eq(846, zh.size(), "Chinese language key count");
        for (String key : List.of("container.genecore.dna_editor", "container.genecore.pcr_cycler",
                "container.genecore.dna_transcriber",
                "container.genecore.protein_synthesizer", "gui.genecore.status.copy_tier_too_low",
                "gui.genecore.status.rna_unavailable", "gui.genecore.status.rna_expired",
                "gui.genecore.status.protein_not_defined", "gui.genecore.status.protein_not_materializable",
                "gui.genecore.status.needs_reagent", "gui.genecore.status.reagent_not_single",
                "gui.genecore.status.selector_required", "gui.genecore.status.selector_not_single",
                "gui.genecore.status.last_copy", "gui.genecore.status.gene_limit_reached",
                "gui.genecore.status.same_gene", "tooltip.genecore.dna.contains", "tooltip.genecore.dna.empty",
                "tooltip.genecore.dna.type_line", "tooltip.genecore.protein.untyped", "protein.genecore.crystal_nucleation_enzyme",
                "protein.genecore.crystal_nucleation_enzyme.desc", "gui.genecore.dna_editor.mode.add",
                "gui.genecore.dna_editor.current_mode", "gui.genecore.dna_transcriber.buffer",
                "gui.genecore.protein_synthesizer.protein")) {
            check(en.has(key) && zh.has(key), "bilingual language key " + key);
            check(!en.get(key).getAsString().isBlank() && !zh.get(key).getAsString().isBlank(),
                    "non-empty translation " + key);
        }
        for (DnaService.Status status : DnaService.Status.values()) {
            check(en.has(status.messageKey()) && zh.has(status.messageKey()),
                    "DNA status translation " + status.id());
        }
        for (RnaTranscriptionService.Status status : RnaTranscriptionService.Status.values()) {
            check(en.has(status.messageKey()) && zh.has(status.messageKey()),
                    "RNA status translation " + status.id());
        }
        for (RnaTranscriptionService.RnaStatus status : RnaTranscriptionService.RnaStatus.values()) {
            check(en.has(status.messageKey()) && zh.has(status.messageKey()),
                    "RNA validation translation " + status.id());
        }

        String[] machines = {"dna_editor", "pcr_cycler", "dna_transcriber", "protein_synthesizer"};
        for (String id : machines) {
            check(loadJson("assets/genecore/blockstates/" + id + ".json").has("variants"), "blockstate " + id);
            JsonObject variants = loadJson("assets/genecore/blockstates/" + id + ".json").getAsJsonObject("variants");
            eq(8, variants.size(), "blockstate variants " + id);
            check(variants.has("active=false,facing=north") && variants.has("active=true,facing=west"),
                    "active/facing variants " + id);
            check(loadJson("assets/genecore/models/block/" + id + ".json").getAsJsonObject("textures").has("north"),
                    "block model " + id);
            check(loadJson("assets/genecore/models/block/" + id + "_active.json").getAsJsonObject("textures")
                    .get("north").getAsString().endsWith("_front_active"), "active block model " + id);
            eq("genecore:block/" + id,
                    loadJson("assets/genecore/models/item/" + id + ".json").get("parent").getAsString(),
                    "item model " + id);
            JsonObject loot = loadJson("data/genecore/loot_table/blocks/" + id + ".json");
            eq("genecore:" + id, loot.getAsJsonArray("pools").get(0).getAsJsonObject()
                    .getAsJsonArray("entries").get(0).getAsJsonObject().get("name").getAsString(), "loot table " + id);
            JsonObject recipe = loadJson("data/genecore/recipe/" + id + ".json");
            eq("genecore:" + id, recipe.getAsJsonObject("result").get("id").getAsString(), "recipe output " + id);
            check(recipe.getAsJsonArray("ingredients").size() >= 1, "recipe ingredients " + id);
            check(GeneCoreStage21CentralDogmaLogicTest.class.getClassLoader()
                    .getResource("assets/genecore/textures/gui/" + id + ".png") != null, "GUI texture " + id);
            for (String suffix : List.of("front", "front_active", "side", "top")) {
                check(GeneCoreStage21CentralDogmaLogicTest.class.getClassLoader()
                        .getResource("assets/genecore/textures/block/" + id + "_" + suffix + ".png") != null,
                        "block texture " + id + "_" + suffix);
            }
        }
        JsonObject combineRecipe = loadJson("data/genecore/recipe/dna_combination.json");
        eq("genecore:dna_combination", combineRecipe.get("type").getAsString(), "custom DNA combination recipe type");
    }
}

