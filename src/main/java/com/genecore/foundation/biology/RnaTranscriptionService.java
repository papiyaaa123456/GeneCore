package com.genecore.foundation.biology;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import com.genecore.foundation.dna.DnaData;
import com.genecore.foundation.dna.DnaGeneEntry;
import com.genecore.foundation.dna.DnaService;
import com.genecore.foundation.gene.GeneRegistry;

/**
 * Stage 21 unified DNA -> RNA transcription and RNA validation. This is the only transcription
 * implementation used by machines and by animal internal expression.
 */
public final class RnaTranscriptionService {
    public enum Status {
        OK("ok"),
        EMPTY_DNA("empty_dna"),
        INVALID_DNA("invalid_dna"),
        UNKNOWN_GENE("unknown_gene"),
        NO_NATURAL_RNA("no_natural_rna"),
        CAPACITY_EXCEEDED("capacity_exceeded");

        private final String id;

        Status(String id) {
            this.id = id;
        }

        public String id() {
            return this.id;
        }

        public String messageKey() {
            return "message.genecore.rna.status." + this.id;
        }
    }

    public enum RnaStatus {
        OK("ok"),
        INVALID_DATA("invalid_data"),
        UNKNOWN_RNA_TYPE("unknown_rna_type"),
        SOURCE_MISMATCH("source_mismatch"),
        TARGET_MISMATCH("target_mismatch"),
        EXPIRED("expired"),
        INVALIDATED("invalidated"),
        UNKNOWN_PROTEIN("unknown_protein"),
        NOT_MATERIALIZABLE("not_materializable");

        private final String id;

        RnaStatus(String id) {
            this.id = id;
        }

        public String id() {
            return this.id;
        }

        public String messageKey() {
            return "message.genecore.rna.validation." + this.id;
        }
    }

    public record Result(Status status, List<RnaData> rna) {
        public Result {
            status = status == null ? Status.INVALID_DNA : status;
            rna = rna == null ? List.of() : List.copyOf(rna);
        }

        public static Result ok(List<RnaData> rna) {
            return new Result(Status.OK, rna);
        }

        public static Result fail(Status status) {
            return new Result(status, List.of());
        }

        public boolean ok() {
            return this.status == Status.OK;
        }
    }

    public record Validation(RnaStatus status, RnaType type, ProteinDefinition protein) {
        public Validation {
            status = status == null ? RnaStatus.INVALID_DATA : status;
        }

        public boolean ok() {
            return this.status == RnaStatus.OK && this.type != null && this.protein != null;
        }

        public static Validation fail(RnaStatus status) {
            return new Validation(status, null, null);
        }
    }

    public static final int DEFAULT_MAX_RNA = 64;

    private RnaTranscriptionService() {
    }

    public static Result transcribe(DnaData dna, long nowTick, int ttlTicks, int maxRna) {
        DnaService.Result base = DnaService.validate(dna);
        if (!base.ok()) {
            return switch (base.status()) {
                case EMPTY -> Result.fail(Status.EMPTY_DNA);
                case UNKNOWN_GENE -> Result.fail(Status.UNKNOWN_GENE);
                default -> Result.fail(Status.INVALID_DNA);
            };
        }
        int ttl = ttlTicks <= 0 ? RnaTypeRegistry.DEFAULT_TTL_TICKS : ttlTicks;
        int capacity = maxRna <= 0 ? DEFAULT_MAX_RNA : maxRna;
        int required = 0;
        for (DnaGeneEntry entry : dna.genes()) {
            int types = RnaTypeRegistry.forGene(entry.geneId()).size();
            required += types * entry.count();
            if (types == 0) {
                return Result.fail(Status.NO_NATURAL_RNA);
            }
            if (required > capacity) {
                return Result.fail(Status.CAPACITY_EXCEEDED);
            }
        }
        List<RnaData> result = new ArrayList<>(required);
        for (DnaGeneEntry entry : dna.genes()) {
            List<RnaType> types = RnaTypeRegistry.forGene(entry.geneId());
            for (int copy = 0; copy < entry.count(); copy++) {
                for (RnaType type : types) {
                    ProteinDefinition protein = ProteinRegistry.get(type.proteinId());
                    if (protein == null) {
                        continue;
                    }
                    String info = "dna_v" + dna.schemaVersion() + ";gene=" + entry.geneId()
                            + ";copy=" + (copy + 1) + ";source=" + dna.sourceKind();
                    result.add(RnaData.of(type, info, nowTick, ttl));
                }
            }
        }
        if (result.isEmpty()) {
            return Result.fail(Status.NO_NATURAL_RNA);
        }
        return Result.ok(result);
    }

    /**
     * Internal expression transcription: one copy of every natural RNA type belonging to each
     * active gene id. Used by the in-vivo expression pipeline (no RNA items are produced).
     */
    public static Result transcribeGenes(Collection<String> geneIds, long nowTick, int ttlTicks, int maxRna) {
        if (geneIds == null || geneIds.isEmpty()) {
            return Result.fail(Status.EMPTY_DNA);
        }
        List<DnaGeneEntry> entries = new ArrayList<>();
        for (String raw : geneIds) {
            String gene = GeneRegistry.normalize(raw);
            if (gene.isEmpty() || !GeneRegistry.exists(gene)) {
                return Result.fail(Status.UNKNOWN_GENE);
            }
            boolean present = false;
            for (DnaGeneEntry entry : entries) {
                if (entry.geneId().equals(gene)) {
                    present = true;
                    break;
                }
            }
            if (!present) {
                entries.add(new DnaGeneEntry(gene, 1));
            }
        }
        if (entries.isEmpty()) {
            return Result.fail(Status.EMPTY_DNA);
        }
        DnaData data = DnaData.of(null, entries, "expression", "", "");
        return transcribe(data, nowTick, ttlTicks, maxRna);
    }

    /** Validates that an RNA payload really belongs to its registered type, source gene and protein. */
    public static Validation validate(RnaData rna, long nowTick, boolean requireMaterializable) {
        if (rna == null) {
            return Validation.fail(RnaStatus.INVALID_DATA);
        }
        RnaType type = RnaTypeRegistry.get(rna.rnaTypeId());
        if (type == null) {
            return Validation.fail(RnaStatus.UNKNOWN_RNA_TYPE);
        }
        if (!rna.sourceGeneId().equals(type.sourceGeneId())) {
            return Validation.fail(RnaStatus.SOURCE_MISMATCH);
        }
        if (!rna.proteinId().equals(type.proteinId())) {
            return Validation.fail(RnaStatus.TARGET_MISMATCH);
        }
        ProteinDefinition protein = ProteinRegistry.get(type.proteinId());
        if (protein == null || !protein.sourceGene().equals(type.sourceGeneId())) {
            return Validation.fail(RnaStatus.UNKNOWN_PROTEIN);
        }
        if (!rna.valid()) {
            return new Validation(RnaStatus.INVALIDATED, type, protein);
        }
        if (rna.expired(nowTick)) {
            return new Validation(RnaStatus.EXPIRED, type, protein);
        }
        if (requireMaterializable && !ProteinRegistry.materializable(protein)) {
            return new Validation(RnaStatus.NOT_MATERIALIZABLE, type, protein);
        }
        return new Validation(RnaStatus.OK, type, protein);
    }

    public static List<RnaData> usableRna(Collection<RnaData> input, long nowTick) {
        if (input == null || input.isEmpty()) {
            return Collections.emptyList();
        }
        List<RnaData> result = new ArrayList<>();
        for (RnaData rna : input) {
            if (validate(rna, nowTick, false).ok()) {
                result.add(rna);
            }
        }
        return Collections.unmodifiableList(result);
    }
}
