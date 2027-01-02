package com.genecore.machine;

import com.genecore.energy.EnergyBalance;

/** Pure-Java test bridge for machine mechanic call-site helpers (no Minecraft level required). */
public final class Stage05MachineTestSupport {
    private Stage05MachineTestSupport() {
    }

    public static int scaledTime(String machineId, int baseTime) {
        return AbstractMachineBlockEntity.resolveScaledTime(machineId, baseTime, EnergyBalance.defaults());
    }

    public static int cycleEnergy(String machineId, int baseEnergy) {
        return AbstractMachineBlockEntity.resolveCycleEnergy(machineId, baseEnergy, EnergyBalance.defaults());
    }
}
