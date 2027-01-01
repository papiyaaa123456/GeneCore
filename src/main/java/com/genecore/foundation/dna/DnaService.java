package com.genecore.foundation.dna;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.gene.Genome;

/**
 * Stage 21 pure-Java operations for the unified DNA collection.
 *
 * <p>All operations are immutable and transactional: a failed edit returns its error status and
 * never mutates or truncates the input. Copy limits and conflict checks are enforced as a whole -
 * if any added copy would exceed its limit the complete operation is rejected.</p>
 */
public final class DnaService {
    public enum Status {
        OK("ok"),
        EMPTY("empty"),
        MALFORMED("malformed"),
        UNKNOWN_GENE("unknown_gene"),
        EMPTY_GENE("empty_gene"),
        MAX_COPIES("max_copies"),
        CONFLICT("conflict"),
        INCOMPATIBLE_SPECIES("incompatible_species"),
        GENE_ABSENT("gene_absent"),
        INSUFFICIENT_COUNT("insufficient_count"),
        LAST_COPY("last_copy"),
        DUPLICATE_GENE("duplicate_gene"),
        SAME_GENE("same_gene"),
        NEEDS_REAGENT("needs_reagent"),
        REAGENT_NOT_SINGLE("reagent_not_single"),
        NEEDS_SELECTOR("needs_selector"),
        SELECTOR_NOT_SINGLE("selector_not_single"),
        COPY_TIER_TOO_LOW("copy_tier_too_low");

        private final String id;

        Status(String id) {
            this.id = id;
        }

        public String id() {
            return this.id;
        }

        public boolean ok() {
            return this == OK;
        }

        public String messageKey() {
            return "message.genecore.dna.status." + this.id;
        }
    }

    public record Result(Status status, DnaData data) {
        public Result {
            status = status == null ? Status.MALFORMED : status;
        }

        public static Result ok(DnaData data) {
            return new Result(Status.OK, data);
        }

        public static Result fail(Status status) {
            return new Result(status, null);
        }

        public boolean ok() {
            return this.status == Status.OK && this.data != null;
        }
    }

    public record Extraction(Status status, DnaData data, String sourceGeneId) {
        public Extraction {
            status = status == null ? Status.MALFORMED : status;
            sourceGeneId = sourceGeneId == null ? "" : sourceGeneId;
        }

        public static Extraction ok(DnaData data, String geneId) {
            return new Extraction(Status.OK, data, geneId);
        }

        public static Extraction fail(Status status) {
            return new Extraction(status, null, "");
        }

        public boolean ok() {
            return this.status == Status.OK && this.data != null;
        }
    }

    private DnaService() {
    }

    /** Structural + registry validation (known ids, positive counts, per-gene limit, conflicts). */
    public static Result validate(DnaData data) {
        if (data == null || data.isEmpty()) {
            return Result.fail(Status.EMPTY);
        }
        for (DnaGeneEntry entry : data.genes()) {
            GeneDefinition definition = GeneRegistry.get(entry.geneId());
            if (definition == null) {
                return Result.fail(Status.UNKNOWN_GENE);
            }
            if (entry.count() > DnaLimits.limitOf(entry.geneId())) {
                return Result.fail(Status.MAX_COPIES);
            }
        }
        if (findConflict(data.geneIds()) != null) {
            return Result.fail(Status.CONFLICT);
        }
        return Result.ok(data);
    }

    /** Builds a complete genome DNA payload from an animal's real genome. */
    public static Result fromGenome(String speciesId, Genome genome, String detail) {
        if (genome == null || genome.isEmpty()) {
            return Result.fail(Status.EMPTY);
        }
        List<DnaGeneEntry> entries = new ArrayList<>();
        for (GeneAllele allele : genome.alleles()) {
            if (allele != null && GeneRegistry.exists(allele.geneId())) {
                entries.add(new DnaGeneEntry(allele.geneId(), 1));
            }
        }
        if (entries.isEmpty()) {
            return Result.fail(Status.UNKNOWN_GENE);
        }
        DnaData data = DnaData.genome(entries, speciesId == null ? "" : speciesId, detail == null ? "" : detail);
        return validate(data);
    }

    /** Builds a single-gene DNA payload. */
    public static Result single(String geneId, String sourceKind, String speciesId, String detail) {
        if (!GeneRegistry.exists(geneId)) {
            return Result.fail(Status.UNKNOWN_GENE);
        }
        return validate(DnaData.single(geneId, sourceKind, speciesId, detail));
    }

    /**
     * Stage 21 random extraction: reads the animal's real genome and returns one randomly chosen
     * gene as a single-gene DNA payload. Repeated extraction is allowed and may return the same gene.
     */
    public static Extraction extractRandom(Genome genome, String speciesId, String individualDetail, Random random) {
        if (genome == null || genome.isEmpty()) {
            return Extraction.fail(Status.EMPTY);
        }
        List<String> candidates = new ArrayList<>();
        for (GeneAllele allele : genome.alleles()) {
            if (allele != null && GeneRegistry.exists(allele.geneId())) {
                candidates.add(allele.geneId());
            }
        }
        if (candidates.isEmpty()) {
            return Extraction.fail(Status.UNKNOWN_GENE);
        }
        Random rng = random == null ? new Random() : random;
        String chosen = candidates.get(rng.nextInt(candidates.size()));
        DnaData data = DnaData.single(chosen, "animal_extraction", speciesId == null ? "" : speciesId,
                individualDetail == null ? "" : individualDetail);
        Result checked = validate(data);
        if (!checked.ok()) {
            return Extraction.fail(checked.status());
        }
        return Extraction.ok(checked.data(), chosen);
    }

    /**
     * Simple DNA combination (crafting / basic device): merges two DNA payloads into a new payload.
     * Both source payloads stay untouched in the sense that DnaData is immutable; the caller
     * consumes the two input items. Conflicts, cross-species sources and copy-limit overflows reject
     * the whole merge without trimming anything.
     */
    public static Result combine(DnaData first, DnaData second) {
        Result a = validate(first);
        if (!a.ok()) {
            return a;
        }
        Result b = validate(second);
        if (!b.ok()) {
            return b;
        }
        String species = resolveSpecies(first, second);
        if (species == null) {
            return Result.fail(Status.INCOMPATIBLE_SPECIES);
        }
        Map<String, Integer> merged = new LinkedHashMap<>();
        for (DnaGeneEntry entry : first.genes()) {
            merged.merge(entry.geneId(), entry.count(), Integer::sum);
        }
        for (DnaGeneEntry entry : second.genes()) {
            merged.merge(entry.geneId(), entry.count(), Integer::sum);
        }
        List<DnaGeneEntry> entries = new ArrayList<>();
        for (Map.Entry<String, Integer> e : merged.entrySet()) {
            int limit = DnaLimits.limitOf(e.getKey());
            if (e.getValue() > limit) {
                return Result.fail(Status.MAX_COPIES);
            }
            if (!species.isEmpty() && !isSpeciesCompatible(e.getKey(), species)) {
                return Result.fail(Status.INCOMPATIBLE_SPECIES);
            }
            entries.add(new DnaGeneEntry(e.getKey(), e.getValue()));
        }
        String conflict = findConflict(new ArrayList<>(merged.keySet()));
        if (conflict != null) {
            return Result.fail(Status.CONFLICT);
        }
        DnaDataType type = first.isCompleteGenome() || second.isCompleteGenome()
                ? DnaDataType.COMPLETE_GENOME : DnaDataType.MULTI_GENE;
        DnaData data = new DnaData(first.schemaVersion(), type, entries, "combination", species,
                "merge:" + first.sourceKind() + "+" + second.sourceKind());
        return validate(data).ok() ? Result.ok(data) : Result.fail(Status.MALFORMED);
    }

    /** Adds {@code amount} copies of a gene. Caller consumes the matching DNA reagent on success. */
    public static Result addGene(DnaData data, String geneId, int amount) {
        String gene = GeneRegistry.normalize(geneId);
        if (gene.isEmpty()) {
            return Result.fail(Status.EMPTY_GENE);
        }
        if (amount <= 0) {
            return Result.fail(Status.EMPTY_GENE);
        }
        Result base = validate(data);
        if (!base.ok()) {
            return base;
        }
        if (!GeneRegistry.exists(gene)) {
            return Result.fail(Status.UNKNOWN_GENE);
        }
        if (data.hasSourceSpecies() && !isSpeciesCompatible(gene, data.sourceSpecies())) {
            return Result.fail(Status.INCOMPATIBLE_SPECIES);
        }
        for (String existing : data.geneIds()) {
            if (!existing.equals(gene) && conflicts(gene, existing)) {
                return Result.fail(Status.CONFLICT);
            }
        }
        int current = data.countOf(gene);
        int next = current + amount;
        if (next > DnaLimits.limitOf(gene)) {
            return Result.fail(Status.MAX_COPIES);
        }
        List<DnaGeneEntry> entries = new ArrayList<>(data.genes());
        if (current == 0) {
            entries.add(new DnaGeneEntry(gene, amount));
        } else {
            entries = replaceEntry(entries, gene, next);
        }
        return validate(rebuildEdited(data, entries));
    }

    /** Removes every copy of a gene. Does not consume any new DNA reagent. */
    public static Result removeGene(DnaData data, String geneId) {
        Result base = validate(data);
        if (!base.ok()) {
            return base;
        }
        String gene = GeneRegistry.normalize(geneId);
        if (!data.contains(gene)) {
            return Result.fail(Status.GENE_ABSENT);
        }
        List<DnaGeneEntry> entries = new ArrayList<>();
        for (DnaGeneEntry entry : data.genes()) {
            if (!entry.geneId().equals(gene)) {
                entries.add(entry);
            }
        }
        if (entries.isEmpty()) {
            return Result.fail(Status.EMPTY);
        }
        return validate(rebuildEdited(data, entries));
    }

    /** Removes {@code amount} copies of a gene but never removes its last copy. */
    public static Result decreaseGene(DnaData data, String geneId, int amount) {
        Result base = validate(data);
        if (!base.ok()) {
            return base;
        }
        String gene = GeneRegistry.normalize(geneId);
        if (amount <= 0) {
            return Result.fail(Status.INSUFFICIENT_COUNT);
        }
        int current = data.countOf(gene);
        if (current == 0) {
            return Result.fail(Status.GENE_ABSENT);
        }
        if (current - amount < 1) {
            return Result.fail(current == 1 && amount == 1 ? Status.LAST_COPY : Status.INSUFFICIENT_COUNT);
        }
        List<DnaGeneEntry> entries = replaceEntry(new ArrayList<>(data.genes()), gene, current - amount);
        return validate(rebuildEdited(data, entries));
    }

    /**
     * Replaces all copies of {@code oldGene} with one copy of {@code newGene}. Caller consumes the
     * new-gene DNA reagent on success; the selector/old-gene sample is not consumed.
     */
    public static Result replaceGene(DnaData data, String oldGeneId, String newGeneId) {
        Result base = validate(data);
        if (!base.ok()) {
            return base;
        }
        String oldGene = GeneRegistry.normalize(oldGeneId);
        String newGene = GeneRegistry.normalize(newGeneId);
        if (oldGene.isEmpty() || newGene.isEmpty()) {
            return Result.fail(Status.EMPTY_GENE);
        }
        if (oldGene.equals(newGene)) {
            return Result.fail(Status.SAME_GENE);
        }
        if (!GeneRegistry.exists(newGene)) {
            return Result.fail(Status.UNKNOWN_GENE);
        }
        if (!data.contains(oldGene)) {
            return Result.fail(Status.GENE_ABSENT);
        }
        List<DnaGeneEntry> remaining = new ArrayList<>();
        for (DnaGeneEntry entry : data.genes()) {
            if (!entry.geneId().equals(oldGene)) {
                remaining.add(entry);
            }
        }
        if (data.hasSourceSpecies() && !isSpeciesCompatible(newGene, data.sourceSpecies())) {
            return Result.fail(Status.INCOMPATIBLE_SPECIES);
        }
        for (DnaGeneEntry entry : remaining) {
            if (conflicts(newGene, entry.geneId())) {
                return Result.fail(Status.CONFLICT);
            }
        }
        int existing = 0;
        for (DnaGeneEntry entry : remaining) {
            if (entry.geneId().equals(newGene)) {
                existing = entry.count();
                break;
            }
        }
        int next = existing + 1;
        if (next > DnaLimits.limitOf(newGene)) {
            return Result.fail(Status.MAX_COPIES);
        }
        if (existing == 0) {
            remaining.add(new DnaGeneEntry(newGene, 1));
        } else {
            remaining = replaceEntry(remaining, newGene, next);
        }
        return validate(rebuildEdited(data, remaining));
    }

    /** Copies DNA according to replicator tier. Basic tier accepts single-gene DNA only. */
    public static Result copy(DnaData original, DnaCopyTier tier) {
        Result base = validate(original);
        if (!base.ok()) {
            return base;
        }
        DnaCopyTier actualTier = tier == null ? DnaCopyTier.BASIC_SINGLE_ONLY : tier;
        if (!actualTier.canCopy(original)) {
            return Result.fail(Status.COPY_TIER_TOO_LOW);
        }
        DnaData copy = new DnaData(original.schemaVersion(), original.type(), original.genes(),
                original.sourceKind(), original.sourceSpecies(), original.sourceDetail());
        if (!sameContent(original, copy) || !copy.equals(original)) {
            return Result.fail(Status.MALFORMED);
        }
        return Result.ok(copy);
    }

    /** True when both payloads carry identical type, schema, ids, counts and provenance. */
    public static boolean sameContent(DnaData first, DnaData second) {
        if (first == null || second == null) {
            return false;
        }
        return first.schemaVersion() == second.schemaVersion()
                && first.type() == second.type()
                && first.genes().equals(second.genes())
                && first.sourceKind().equals(second.sourceKind())
                && first.sourceSpecies().equals(second.sourceSpecies())
                && first.sourceDetail().equals(second.sourceDetail());
    }

    public static String conflictBetween(String firstGeneId, String secondGeneId) {
        String a = GeneRegistry.normalize(firstGeneId);
        String b = GeneRegistry.normalize(secondGeneId);
        if (a.equals(b)) {
            return null;
        }
        return conflicts(a, b) ? a : null;
    }

    private static boolean conflicts(String a, String b) {
        GeneDefinition first = GeneRegistry.get(a);
        GeneDefinition second = GeneRegistry.get(b);
        if (first == null || second == null) {
            return false;
        }
        if (first.conflictsWith(b) || second.conflictsWith(a)) {
            return true;
        }
        // Legacy GeneCompatibilityRules also declares the Stage 3 counterpart table; mirror the
        // symmetrical pairs that matter for DNA combination without importing legacy packages.
        return (a.equals("armor_plating") && b.equals("swift_reflex"))
                || (a.equals("swift_reflex") && b.equals("armor_plating"));
    }

    private static String findConflict(List<String> geneIds) {
        for (int i = 0; i < geneIds.size(); i++) {
            for (int j = i + 1; j < geneIds.size(); j++) {
                if (conflicts(geneIds.get(i), geneIds.get(j))) {
                    return geneIds.get(i);
                }
            }
        }
        return null;
    }

    private static boolean isSpeciesCompatible(String geneId, String speciesId) {
        GeneDefinition definition = GeneRegistry.get(geneId);
        return definition == null || definition.isCompatibleWith(speciesId);
    }

    /** Returns unified source species, "" when neither has one, or null when species conflict. */
    private static String resolveSpecies(DnaData first, DnaData second) {
        String a = first.sourceSpecies();
        String b = second.sourceSpecies();
        if (!a.isEmpty() && !b.isEmpty() && !a.equals(b)) {
            return null;
        }
        return !a.isEmpty() ? a : b;
    }

    private static DnaDataType editedType(DnaData original, List<DnaGeneEntry> entries) {
        if (original.isCompleteGenome()) {
            return DnaDataType.COMPLETE_GENOME;
        }
        if (entries.size() == 1 && entries.get(0).count() == 1) {
            return DnaDataType.SINGLE_GENE;
        }
        return DnaDataType.MULTI_GENE;
    }

    private static DnaData rebuildEdited(DnaData original, List<DnaGeneEntry> entries) {
        return new DnaData(original.schemaVersion(), editedType(original, entries), entries,
                original.sourceKind(), original.sourceSpecies(), original.sourceDetail());
    }

    private static List<DnaGeneEntry> replaceEntry(List<DnaGeneEntry> entries, String geneId, int count) {
        List<DnaGeneEntry> next = new ArrayList<>(entries.size());
        for (DnaGeneEntry entry : entries) {
            next.add(entry.geneId().equals(geneId) ? new DnaGeneEntry(geneId, count) : entry);
        }
        return next;
    }

    public static String displayName(DnaData data) {
        if (data == null || data.isEmpty()) {
            return "empty";
        }
        if (data.isSingleGene()) {
            return data.geneIds().get(0);
        }
        return data.type().id() + "(" + data.distinctGenes() + " genes/" + data.totalCopies() + " copies)";
    }

    public static String normalizeStatusKey(Status status) {
        return status == null ? "malformed" : status.id().toLowerCase(Locale.ROOT);
    }
}
