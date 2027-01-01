package com.genecore.automation;

import com.genecore.machine.MachineStatus;

/**
 * Pure status resolver for the Automation Controller. Priority is deterministic and shared by
 * the runtime block entity and the offline logic tests.
 */
public final class AutomationStatusLogic {
    public static final int TRANSFER_NONE = 0;
    public static final int TRANSFER_ITEM = 1;
    public static final int TRANSFER_ENERGY = 2;

    private AutomationStatusLogic() {
    }

    /**
     * @param hasRoutingChip      required routing chip is installed
     * @param missingLink         a configured face has no adjacent item capability
     * @param movedThisTick       controller moved items or relayed FE this tick
     * @param anyMachineWorking   a linked machine is currently running
     * @param bufferFull          controller buffer has no remaining capacity
     * @param anyOutputBlocked    a linked machine reports OUTPUT_BLOCKED or buffer cannot push
     * @param anyNoEnergy         a linked machine reports NO_ENERGY or energy relay is empty
     * @param anyMissingMaterial  a linked machine lacks materials/valid recipe
     */
    public static int resolve(boolean hasRoutingChip, boolean missingLink, boolean movedThisTick,
            boolean anyMachineWorking, boolean bufferFull, boolean anyOutputBlocked,
            boolean anyNoEnergy, boolean anyMissingMaterial) {
        if (!hasRoutingChip || missingLink) {
            return MachineStatus.CONFIG_ERROR;
        }
        if (anyOutputBlocked || bufferFull) {
            return MachineStatus.OUTPUT_BLOCKED;
        }
        if (anyNoEnergy) {
            return MachineStatus.NO_ENERGY;
        }
        if (movedThisTick || anyMachineWorking) {
            return MachineStatus.WORKING;
        }
        if (anyMissingMaterial) {
            return MachineStatus.MISSING_MATERIAL;
        }
        return MachineStatus.IDLE;
    }

    /** Maps linked machine status codes into the controller's "missing material/recipe" bucket. */
    public static boolean isMissingMaterialStatus(int status) {
        return switch (status) {
            case MachineStatus.NO_RECIPE,
                 MachineStatus.INVALID_INPUT,
                 MachineStatus.NO_MATERIAL,
                 MachineStatus.SAMPLE_REQUIRED,
                 MachineStatus.EMPTY_GENES,
                 MachineStatus.NO_VECTOR,
                 MachineStatus.CONFLICT,
                 MachineStatus.INCOMPATIBLE,
                 MachineStatus.UNSUPPORTED_SAMPLE,
                 MachineStatus.UNKNOWN_GENE,
                 MachineStatus.UNSUPPORTED_GENE,
                 MachineStatus.DUPLICATE_GENE,
                 MachineStatus.GENE_NOT_PRESENT,
                 MachineStatus.SAMPLE_NOT_EDITED -> true;
            default -> false;
        };
    }

    public static boolean isOutputBlockedStatus(int status) {
        return status == MachineStatus.OUTPUT_BLOCKED;
    }

    public static boolean isNoEnergyStatus(int status) {
        return status == MachineStatus.NO_ENERGY;
    }

    public static boolean isWorkingStatus(int status) {
        return status == MachineStatus.WORKING;
    }

    /** Clamp helper used when simulating partial slot transfer. */
    public static int acceptedCount(int offered, int simulatedRemainder) {
        if (offered <= 0) {
            return 0;
        }
        int remainder = Math.max(0, Math.min(offered, simulatedRemainder));
        return offered - remainder;
    }
}
