package com.genecore.machine;

import com.genecore.foundation.dna.DnaService;

/** Shared mapping from pure-Java DNA service statuses to machine GUI status codes. */
final class DnaMachineStatus {
    private DnaMachineStatus() {
    }

    static int mapStatus(DnaService.Status status) {
        return switch (status) {
            case UNKNOWN_GENE -> MachineStatus.UNKNOWN_GENE;
            case MAX_COPIES -> MachineStatus.GENE_LIMIT_REACHED;
            case CONFLICT -> MachineStatus.CONFLICT;
            case INCOMPATIBLE_SPECIES -> MachineStatus.INCOMPATIBLE;
            case GENE_ABSENT, INSUFFICIENT_COUNT -> MachineStatus.GENE_NOT_PRESENT;
            case LAST_COPY -> MachineStatus.LAST_COPY;
            case DUPLICATE_GENE -> MachineStatus.DUPLICATE_GENE;
            case SAME_GENE -> MachineStatus.SAME_GENE;
            case NEEDS_REAGENT -> MachineStatus.NEEDS_REAGENT;
            case REAGENT_NOT_SINGLE -> MachineStatus.REAGENT_NOT_SINGLE;
            case NEEDS_SELECTOR -> MachineStatus.SELECTOR_REQUIRED;
            case SELECTOR_NOT_SINGLE -> MachineStatus.SELECTOR_NOT_SINGLE;
            case COPY_TIER_TOO_LOW -> MachineStatus.COPY_TIER_TOO_LOW;
            case EMPTY -> MachineStatus.IDLE;
            default -> MachineStatus.INVALID_INPUT;
        };
    }
}
